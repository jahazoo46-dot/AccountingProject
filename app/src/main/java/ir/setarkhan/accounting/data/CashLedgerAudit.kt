package ir.setarkhan.accounting.data

/** Pure checks for the two-account cash/bank ledger. Amounts are rial and IDs are persisted IDs. */
object CashLedgerAudit {
    data class Movement(
        val id: Long,
        val accountId: Long,
        val type: String,
        val amountRial: Long,
        val transferGroupId: String? = null,
        val voided: Boolean = false
    )

    data class Finding(val code: String, val movementIds: List<Long>, val message: String)

    /** Validates structural integrity without silently repairing accounting records. */
    fun inspect(movements: List<Movement>): List<Finding> {
        val findings = mutableListOf<Finding>()
        movements.filterNot { it.voided }.forEach { m ->
            if (m.id <= 0L || m.accountId <= 0L) findings += Finding("INVALID_ID", listOf(m.id), "شناسه گردش یا حساب نامعتبر است.")
            if (m.amountRial <= 0L) findings += Finding("INVALID_AMOUNT", listOf(m.id), "مبلغ گردش باید مثبت باشد.")
            if (m.type !in setOf("INCOME", "EXPENSE", "TRANSFER_IN", "TRANSFER_OUT"))
                findings += Finding("UNKNOWN_TYPE", listOf(m.id), "نوع گردش ناشناخته است.")
            if (m.type.startsWith("TRANSFER_") && m.transferGroupId.isNullOrBlank())
                findings += Finding("TRANSFER_WITHOUT_GROUP", listOf(m.id), "گردش انتقال باید شناسه گروه انتقال داشته باشد.")
            if (!m.type.startsWith("TRANSFER_") && m.transferGroupId != null)
                findings += Finding("NON_TRANSFER_WITH_GROUP", listOf(m.id), "گردش غیرانتقالی نباید شناسه گروه انتقال داشته باشد.")
        }
        movements.filterNot { it.voided }.filter { it.type.startsWith("TRANSFER_") }
            .groupBy { it.transferGroupId }
            .forEach { (group, rows) ->
                val outs = rows.filter { it.type == "TRANSFER_OUT" }
                val ins = rows.filter { it.type == "TRANSFER_IN" }
                val valid = group != null && outs.size == 1 && ins.size == 1 &&
                    outs.single().amountRial == ins.single().amountRial &&
                    outs.single().accountId != ins.single().accountId
                if (!valid) findings += Finding("UNBALANCED_TRANSFER", rows.map { it.id }.sorted(),
                    "انتقال باید دقیقاً یک خروج و یک ورود هم‌مبلغ بین دو حساب متفاوت داشته باشد.")
            }
        return findings.distinctBy { it.code to it.movementIds }
    }

    /** Calculates an account balance from non-voided movements with overflow checks. */
    fun balance(openingBalanceRial: Long, accountId: Long, movements: List<Movement>): Long {
        require(accountId > 0L && openingBalanceRial >= 0L)
        val relevant = movements.filter { it.accountId == accountId && !it.voided }
        // Inspect the complete ledger so both legs of every transfer are validated together.
        val issues = inspect(movements)
        require(issues.isEmpty()) { "گردش‌های حساب دارای اشکال هستند: ${issues.joinToString { it.code }}" }
        return FinancialRules.cashBalance(openingBalanceRial, relevant.map { it.type to it.amountRial })
    }
}
