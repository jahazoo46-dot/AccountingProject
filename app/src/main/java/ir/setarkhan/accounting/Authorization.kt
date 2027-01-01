package ir.setarkhan.accounting

import androidx.room.withTransaction

/** Central authorization gate for financial/domain write operations. */
internal enum class ProtectedOperation {
    INITIALIZE_COMPLEX, UPDATE_UNIT, ISSUE_MONTHLY_CHARGE, RECORD_PAYMENT,
    RECORD_EXPENSE, ISSUE_EXTRA_ASSESSMENT, MANAGE_CASH_BOOK,
    VOID_FINANCIAL_DOCUMENT, CHANGE_ACCESS, RESTORE_BACKUP, AUDIT_LOGIN
}

internal object AuthorizationService {
    fun requireAllowed(role: AppRole, operation: ProtectedOperation) {
        check(AuthorizationPolicy.isAllowed(role.name, operation.name)) {
            "این نقش مجوز انجام عملیات درخواستی را ندارد."
        }
    }

    suspend fun <T> execute(
        role: AppRole,
        operation: ProtectedOperation,
        action: suspend () -> T
    ): T {
        requireAllowed(role, operation)
        return action()
    }
}


/** Single application-layer gateway for role-checked database mutations.
 * UI code should route protected writes through this gateway rather than
 * invoking AuthorizationService directly. DAO encapsulation remains a future step.
 */
internal class AuthorizedRepository(
    private val db: ir.setarkhan.accounting.data.AppDb,
    private val role: AppRole
) {
    suspend fun <T> write(operation: ProtectedOperation, action: suspend () -> T): T =
        AuthorizationService.execute(role, operation, action)

    suspend fun recordUnitStatementExport(unitId: Long, unitCode: String, format: String, balanceRial: Long) =
        db.auditLogs().add(ir.setarkhan.accounting.data.AuditLog(
            entityType = "UNIT_STATEMENT", entityId = unitId, action = "EXPORT",
            reason = "تهیه صورت‌حساب واحد", actor = if (role == AppRole.MAIN_ADMIN) "مدیر اصلی" else "مدیر مالی",
            occurredAt = System.currentTimeMillis(), details = "واحد=$unitCode؛ قالب=$format؛ مانده ریالی=$balanceRial"
        ))

    /** Repository-owned unit mutation; UI receives no DAO write handle. */
    suspend fun updateUnit(unitId: Long, owner: String, resident: String, phone: String) =
        write(ProtectedOperation.UPDATE_UNIT) {
            val current = db.units().get(unitId) ?: error("واحد پیدا نشد.")
            db.units().update(current.copy(owner = owner.trim(), resident = resident.trim(), phone = phone.trim()))
        }

    /** Atomic monthly assessment creation with duplicate-month protection. */
    suspend fun issueMonthlyCharges(month: String, amountRial: Long, unitIds: List<Long>) =
        write(ProtectedOperation.ISSUE_MONTHLY_CHARGE) {
            require(month.matches(Regex("\\d{4}-\\d{2}"))) { "ماه نامعتبر است." }
            require(amountRial > 0L && unitIds.size == 192 && unitIds.distinct().size == 192) { "مبلغ یا فهرست واحدها معتبر نیست." }
            db.withTransaction {
                check(db.charges().countMonth(month) == 0) { "برای این ماه قبلاً شارژ صادر شده است." }
                db.charges().addAll(unitIds.map { ir.setarkhan.accounting.data.Charge(unitId=it, month=month, amountRial=amountRial, createdAt=System.currentTimeMillis()) })
            }
        }

    /** Payment, oldest-first debt allocation, and cash movement commit atomically. */
    suspend fun recordPayment(unitId: Long, amountRial: Long, method: String, actor: String, accountId: Long, unitCode: String): Long =
        write(ProtectedOperation.RECORD_PAYMENT) {
            require(amountRial > 0L && accountId in setOf(1L, 2L)) { "مبلغ یا حساب دریافت معتبر نیست." }
            db.withTransaction {
                val paymentId = db.payments().add(ir.setarkhan.accounting.data.Payment(unitId=unitId, amountRial=amountRial, paidAt=System.currentTimeMillis(), method=method, note="", enteredBy=actor.trim()))
                val debts = mutableListOf<ir.setarkhan.accounting.data.FinancialRules.DebtBalance>()
                db.charges().forUnit(unitId).forEach { charge ->
                    debts += ir.setarkhan.accounting.data.FinancialRules.DebtBalance("CHARGE", charge.id, charge.createdAt, charge.amountRial, db.paymentAllocations().allocated("CHARGE", charge.id))
                }
                db.extraAssessments().allocationsForUnit(unitId).forEach { extra ->
                    debts += ir.setarkhan.accounting.data.FinancialRules.DebtBalance("EXTRA", extra.id, extra.assessmentDate, extra.amountRial, db.paymentAllocations().allocated("EXTRA", extra.id))
                }
                val allocation = ir.setarkhan.accounting.data.FinancialRules.allocateOldestFirst(amountRial, debts)
                if (allocation.allocations.isNotEmpty()) db.paymentAllocations().addAll(allocation.allocations.map { ir.setarkhan.accounting.data.PaymentAllocation(paymentId=paymentId, debtType=it.debtType, debtId=it.debtId, amountRial=it.amountRial) })
                db.cashTransactions().add(ir.setarkhan.accounting.data.CashTransaction(accountId=accountId, type="INCOME", amountRial=amountRial, occurredAt=System.currentTimeMillis(), category="دریافت از واحد", note="$unitCode - $method", enteredBy=actor, linkedPaymentId=paymentId))
                allocation.creditRial
            }
        }

    /** All cash/expense rows are committed together. */
    suspend fun recordExpense(amountRial: Long, accountId: Long, category: String, note: String, actor: String) =
        write(ProtectedOperation.RECORD_EXPENSE) {
            require(amountRial > 0L && accountId in setOf(1L, 2L) && note.isNotBlank()) { "اطلاعات هزینه معتبر نیست." }
            db.withTransaction {
                val expenseId = db.expenses().add(ir.setarkhan.accounting.data.Expense(amountRial=amountRial, paidAt=System.currentTimeMillis(), category=category, note=note.trim(), enteredBy=actor.trim()))
                val txId = db.cashTransactions().add(ir.setarkhan.accounting.data.CashTransaction(accountId=accountId, type="EXPENSE", amountRial=amountRial, occurredAt=System.currentTimeMillis(), category=category, note=note.trim(), enteredBy=actor.trim(), linkedExpenseId=expenseId))
                val expense = db.expenses().get(expenseId) ?: error("ثبت هزینه ناموفق بود.")
                db.expenses().update(expense.copy(cashTransactionId=txId))
            }
        }

    /** Opening balances are immutable after the first movement in either account. */
    suspend fun setOpeningBalances(cashRial: Long, bankRial: Long) =
        write(ProtectedOperation.MANAGE_CASH_BOOK) {
            require(cashRial >= 0L && bankRial >= 0L) { "مانده افتتاحیه نمی‌تواند منفی باشد." }
            db.withTransaction {
                check(db.cashTransactions().countForAccount(1L) == 0 && db.cashTransactions().countForAccount(2L) == 0) {
                    "مانده افتتاحیه فقط پیش از اولین گردش قابل ثبت است."
                }
                val cash = db.cashAccounts().get(1L) ?: error("حساب صندوق پیدا نشد.")
                val bank = db.cashAccounts().get(2L) ?: error("حساب بانکی پیدا نشد.")
                db.cashAccounts().update(cash.copy(openingBalanceRial = cashRial))
                db.cashAccounts().update(bank.copy(openingBalanceRial = bankRial))
            }
        }

    /** Transfer pair is validated and persisted atomically, including a fresh balance check. */
    suspend fun transferBetweenAccounts(fromAccountId: Long, toAccountId: Long, amountRial: Long, note: String, actor: String): String =
        write(ProtectedOperation.MANAGE_CASH_BOOK) {
            require(fromAccountId in setOf(1L, 2L) && toAccountId in setOf(1L, 2L) && fromAccountId != toAccountId) { "حساب مبدأ و مقصد معتبر نیست." }
            require(amountRial > 0L && actor.isNotBlank()) { "مبلغ یا ثبت‌کننده معتبر نیست." }
            db.withTransaction {
                val account = db.cashAccounts().get(fromAccountId) ?: error("حساب مبدأ پیدا نشد.")
                val activeMovements = db.cashTransactions().forAccount(fromAccountId).filter { it.voidedAt == null }
                val available = ir.setarkhan.accounting.data.FinancialRules.cashBalance(
                    account.openingBalanceRial, activeMovements.map { it.type to it.amountRial }
                )
                check(available >= amountRial) { "موجودی حساب مبدأ کافی نیست." }
                val group = java.util.UUID.randomUUID().toString()
                val now = System.currentTimeMillis()
                val description = note.trim().ifBlank { "انتقال بین حساب‌ها" }
                db.cashTransactions().add(ir.setarkhan.accounting.data.CashTransaction(accountId=fromAccountId, type="TRANSFER_OUT", amountRial=amountRial, occurredAt=now, category="انتقال وجه", note=description, enteredBy=actor.trim(), transferGroupId=group))
                db.cashTransactions().add(ir.setarkhan.accounting.data.CashTransaction(accountId=toAccountId, type="TRANSFER_IN", amountRial=amountRial, occurredAt=now, category="انتقال وجه", note=description, enteredBy=actor.trim(), transferGroupId=group))
                group
            }
        }

    /** Soft-void a payment and its linked active cash movements atomically. */
    suspend fun voidPayment(paymentId: Long, reason: String, actor: String) =
        write(ProtectedOperation.VOID_FINANCIAL_DOCUMENT) {
            require(reason.isNotBlank() && actor.isNotBlank()) { "دلیل ابطال و نام ثبت‌کننده الزامی است." }
            db.withTransaction {
                val payment = db.payments().get(paymentId) ?: error("دریافت پیدا نشد.")
                check(payment.voidedAt == null) { "این دریافت قبلاً باطل شده است." }
                val now = System.currentTimeMillis()
                db.payments().update(payment.copy(voidedAt=now, voidReason=reason.trim(), voidedBy=actor.trim()))
                db.cashTransactions().activeForPayment(paymentId).forEach { tx ->
                    db.cashTransactions().update(tx.copy(voidedAt=now, voidReason=reason.trim(), voidedBy=actor.trim()))
                }
                db.auditLogs().add(ir.setarkhan.accounting.data.AuditLog(entityType="PAYMENT", entityId=paymentId, action="VOID", reason=reason.trim(), actor=actor.trim(), occurredAt=now, details="مبلغ ریالی=${payment.amountRial}"))
            }
        }

    /** Soft-void an expense and its linked cash movement atomically. */
    suspend fun voidExpense(expenseId: Long, reason: String, actor: String) =
        write(ProtectedOperation.VOID_FINANCIAL_DOCUMENT) {
            require(reason.isNotBlank() && actor.isNotBlank()) { "دلیل ابطال و نام ثبت‌کننده الزامی است." }
            db.withTransaction {
                val expense = db.expenses().get(expenseId) ?: error("هزینه پیدا نشد.")
                check(expense.voidedAt == null) { "این هزینه قبلاً باطل شده است." }
                val txId = expense.cashTransactionId ?: error("گردش مالی متناظر با هزینه پیدا نشد.")
                val tx = db.cashTransactions().get(txId) ?: error("گردش مالی متناظر با هزینه پیدا نشد.")
                check(tx.voidedAt == null) { "گردش مالی این هزینه قبلاً باطل شده است." }
                val now = System.currentTimeMillis()
                db.expenses().update(expense.copy(voidedAt=now, voidReason=reason.trim(), voidedBy=actor.trim()))
                db.cashTransactions().update(tx.copy(voidedAt=now, voidReason=reason.trim(), voidedBy=actor.trim()))
                db.auditLogs().add(ir.setarkhan.accounting.data.AuditLog(entityType="EXPENSE", entityId=expenseId, action="VOID", reason=reason.trim(), actor=actor.trim(), occurredAt=now, details="مبلغ ریالی=${expense.amountRial}; گردش=${txId}"))
            }
        }

    /** Both sides of a transfer are voided together; partial reversal is forbidden. */
    suspend fun voidTransfer(transferGroupId: String, reason: String, actor: String) =
        write(ProtectedOperation.VOID_FINANCIAL_DOCUMENT) {
            require(transferGroupId.isNotBlank() && reason.isNotBlank() && actor.isNotBlank()) { "اطلاعات ابطال انتقال کامل نیست." }
            db.withTransaction {
                val rows = db.cashTransactions().activeTransferGroup(transferGroupId)
                check(rows.size == 2 && rows.map { it.type }.toSet() == setOf("TRANSFER_IN", "TRANSFER_OUT")) {
                    "جفت انتقال کامل و فعال پیدا نشد؛ برای جلوگیری از مغایرت، ابطال انجام نشد."
                }
                check(rows[0].amountRial == rows[1].amountRial) { "مبالغ دو سوی انتقال برابر نیستند." }
                val now = System.currentTimeMillis()
                rows.forEach { tx ->
                    db.cashTransactions().update(tx.copy(voidedAt=now, voidReason=reason.trim(), voidedBy=actor.trim()))
                    db.auditLogs().add(ir.setarkhan.accounting.data.AuditLog(entityType="CASH_TRANSACTION", entityId=tx.id, action="VOID_TRANSFER", reason=reason.trim(), actor=actor.trim(), occurredAt=now, details="گروه انتقال=${transferGroupId}"))
                }
            }
        }

    suspend fun logSuccessfulLogin(roleTitle: String) =
        write(ProtectedOperation.AUDIT_LOGIN) {
            db.auditLogs().add(ir.setarkhan.accounting.data.AuditLog(entityType="AUTH", entityId=if (role == AppRole.MAIN_ADMIN) 1L else 2L, action="LOGIN", reason="ورود موفق", actor=roleTitle, occurredAt=System.currentTimeMillis(), details="ورود محلی به برنامه"))
        }

    /** Records authentication outcomes only; never stores PINs or PIN-derived material. */
    suspend fun logAuthenticationFailure(roleTitle: String, locked: Boolean, remainingAttempts: Int) =
        write(ProtectedOperation.AUDIT_LOGIN) {
            db.auditLogs().add(ir.setarkhan.accounting.data.AuditLog(
                entityType="AUTH", entityId=if (role == AppRole.MAIN_ADMIN) 1L else 2L,
                action=if (locked) "LOGIN_LOCKED" else "LOGIN_FAILED",
                reason=if (locked) "قفل موقت پس از ورود ناموفق" else "رمز ورود نامعتبر",
                actor=roleTitle, occurredAt=System.currentTimeMillis(),
                details=if (locked) "نقش پس از رسیدن به حد تلاش‌ها مسدود شد" else "فرصت باقی‌مانده: $remainingAttempts"
            ))
        }

    suspend fun logAccessChange(targetRole: String, actor: String) =
        write(ProtectedOperation.CHANGE_ACCESS) {
            db.auditLogs().add(ir.setarkhan.accounting.data.AuditLog(entityType="AUTH", entityId=0L, action="PIN_CHANGED", reason="تغییر رمز", actor=actor, occurredAt=System.currentTimeMillis(), details="تغییر رمز نقش ${targetRole}"))
        }

    /** A single assessment and its 192 allocations are atomic. */
    suspend fun issueExtraAssessment(title: String, method: String, totalRial: Long, note: String, actor: String, allocations: List<Pair<Long, Long>>) =
        write(ProtectedOperation.ISSUE_EXTRA_ASSESSMENT) {
            require(title.isNotBlank() && totalRial > 0L && allocations.size == 192 && allocations.map { it.first }.distinct().size == 192) { "اطلاعات فوق‌العاده معتبر نیست." }
            require(allocations.all { it.second >= 0L } && allocations.fold(0L) { acc, item -> Math.addExact(acc, item.second) } == totalRial) { "جمع تخصیص‌ها با مبلغ کل برابر نیست." }
            db.withTransaction {
                val id = db.extraAssessments().add(ir.setarkhan.accounting.data.ExtraAssessment(title=title.trim(), method=method, totalRial=totalRial, createdAt=System.currentTimeMillis(), note=note.trim(), enteredBy=actor.trim()))
                db.extraAllocations().addAll(allocations.map { ir.setarkhan.accounting.data.ExtraAllocation(assessmentId=id, unitId=it.first, amountRial=it.second) })
            }
        }
}

