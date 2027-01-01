package ir.setarkhan.accounting

/** Read-only facade for presentation screens. It deliberately exposes query results,
 * never Room DAO instances, so screens cannot mutate persistent records.
 */
internal class AccountingReadRepository(private val db: ir.setarkhan.accounting.data.AppDb) {
    fun observeUnits() = db.units().rows()
    suspend fun countChargesForMonth(month: String) = db.charges().countMonth(month)
    suspend fun cashAccount(accountId: Long) = db.cashAccounts().get(accountId)
    suspend fun cashMovementBalance(accountId: Long) = db.cashTransactions().movementBalance(accountId)
    suspend fun chargesForUnit(unitId: Long) = db.charges().forUnit(unitId)
    suspend fun paymentsForUnit(unitId: Long) = db.payments().forUnit(unitId)
    suspend fun auditLogsForAuthentication() = db.auditLogs().all().filter { it.entityType == "AUTH" }.take(50)
    suspend fun allPayments() = db.payments().all()
    suspend fun allExpenses() = db.expenses().all()
    suspend fun allCashTransactions() = db.cashTransactions().all()
    suspend fun allAuditLogs() = db.auditLogs().all()
    suspend fun allCharges() = db.charges().all()
    suspend fun allExtraAssessments() = db.extraAssessments().all()
    suspend fun allPaymentAllocations() = db.paymentAllocations().all()
    suspend fun allCashAccounts() = db.cashAccounts().all()
    suspend fun allUnits() = db.units().all()
    suspend fun extraAllocationsForUnit(unitId: Long) = db.extraAssessments().allocationsForUnit(unitId)
}

