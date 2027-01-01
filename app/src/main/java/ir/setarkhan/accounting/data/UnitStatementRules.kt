package ir.setarkhan.accounting.data

/** Pure statement aggregation. All amounts are stored in rial; credits are not discarded. */
object UnitStatementRules {
    data class Entry(val dateMillis: Long, val description: String, val debitRial: Long = 0, val creditRial: Long = 0)
    data class Result(val debitTotalRial: Long, val creditTotalRial: Long, val balanceRial: Long, val entries: List<Entry>)

    fun build(entries: Iterable<Entry>): Result {
        val ordered = entries.toList().also { rows ->
            rows.forEach {
                require(it.description.isNotBlank()) { "شرح گردش نمی‌تواند خالی باشد." }
                require(it.debitRial >= 0 && it.creditRial >= 0) { "مبلغ گردش نمی‌تواند منفی باشد." }
                require(it.debitRial == 0L || it.creditRial == 0L) { "هر ردیف باید بدهکار یا بستانکار باشد." }
            }
        }.sortedWith(compareBy<Entry> { it.dateMillis }.thenBy { it.description })
        val debit = FinancialRules.checkedSum(ordered.map { it.debitRial })
        val credit = FinancialRules.checkedSum(ordered.map { it.creditRial })
        val balance = Math.subtractExact(debit, credit)
        return Result(debit, credit, balance, ordered)
    }

    fun status(balanceRial: Long): String = when {
        balanceRial > 0 -> "بدهکار"
        balanceRial < 0 -> "بستانکار"
        else -> "تسویه"
    }
}
