package ir.setarkhan.accounting.data

/** Pure financial rules: no Android or Room dependency; all amounts are stored in rial. */
object FinancialRules {
    data class DebtBalance(
        val debtType: String,
        val debtId: Long,
        val occurredAt: Long,
        val amountRial: Long,
        val alreadyAllocatedRial: Long
    )

    data class Allocation(val debtType: String, val debtId: Long, val amountRial: Long)
    data class PaymentResult(val allocations: List<Allocation>, val creditRial: Long)

    fun tomanToRial(toman: Long): Long {
        require(toman > 0) { "مبلغ باید بیشتر از صفر باشد." }
        return Math.multiplyExact(toman, 10L)
    }

    /** Converts a positive user-entered toman amount without allowing overflow. */
    fun tryTomanToRial(toman: Long, allowZero: Boolean = false): Long? {
        if (toman < 0L || (!allowZero && toman == 0L)) return null
        return try { Math.multiplyExact(toman, 10L) } catch (_: ArithmeticException) { null }
    }

    /** Divides every rial exactly; remainder rials go to the lowest unit IDs. */
    fun equalShares(totalRial: Long, unitIds: List<Long>): Map<Long, Long> {
        require(totalRial > 0) { "مبلغ کل باید بیشتر از صفر باشد." }
        require(unitIds.isNotEmpty()) { "فهرست واحدها خالی است." }
        require(unitIds.all { it > 0 } && unitIds.distinct().size == unitIds.size) { "شناسه واحدها نامعتبر یا تکراری است." }
        val ordered = unitIds.sorted()
        val base = totalRial / ordered.size
        val remainder = totalRial % ordered.size
        return ordered.mapIndexed { index, id -> id to (base + if (index.toLong() < remainder) 1L else 0L) }.toMap()
    }

    /** Custom amounts must cover exactly the requested units and sum to totalRial. */
    fun validateCustomShares(unitIds: List<Long>, amountsByUnit: Map<Long, Long>): Map<Long, Long> {
        require(unitIds.isNotEmpty() && unitIds.all { it > 0 } && unitIds.distinct().size == unitIds.size) { "شناسه واحدها نامعتبر است." }
        require(amountsByUnit.keys == unitIds.toSet()) { "باید برای تمام واحدها دقیقاً یک مبلغ تعیین شود." }
        require(amountsByUnit.values.all { it >= 0L }) { "مبلغ اختصاصی نمی‌تواند منفی باشد." }
        require(amountsByUnit.values.any { it > 0L }) { "جمع مبالغ باید بیشتر از صفر باشد." }
        Math.addExact(0L, amountsByUnit.values.fold(0L) { acc, value -> Math.addExact(acc, value) })
        return unitIds.associateWith { amountsByUnit.getValue(it) }
    }

    /** Checked aggregation prevents silent Long overflow in financial totals. */
    fun checkedSum(values: Iterable<Long>): Long {
        var total = 0L
        for (value in values) {
            require(value >= 0L) { "مبلغ منفی در جمع مالی مجاز نیست." }
            total = Math.addExact(total, value)
        }
        return total
    }

    /** Calculates a cash-account balance with checked arithmetic; movements are (type, rial). */
    fun cashBalance(openingRial: Long, movements: Iterable<Pair<String, Long>>): Long {
        require(openingRial >= 0L) { "مانده افتتاحیه منفی معتبر نیست." }
        var balance = openingRial
        for ((type, amount) in movements) {
            require(amount > 0L) { "مبلغ گردش باید مثبت باشد." }
            val delta = when (type) {
                "INCOME", "TRANSFER_IN" -> amount
                "EXPENSE", "TRANSFER_OUT" -> Math.negateExact(amount)
                else -> error("نوع گردش صندوق/بانک ناشناخته است.")
            }
            balance = Math.addExact(balance, delta)
        }
        return balance
    }

    /** Allocates a receipt to oldest outstanding debts; any remainder stays as unit credit. */
    fun allocateOldestFirst(receiptRial: Long, debts: List<DebtBalance>): PaymentResult {
        require(receiptRial > 0L) { "مبلغ دریافت باید بیشتر از صفر باشد." }
        require(debts.all { it.debtType.isNotBlank() && it.debtId > 0L && it.amountRial >= 0L && it.alreadyAllocatedRial in 0L..it.amountRial }) {
            "اطلاعات بدهی نامعتبر است."
        }
        val ordered = debts.sortedWith(compareBy<DebtBalance> { it.occurredAt }.thenBy { it.debtType }.thenBy { it.debtId })
        var remaining = receiptRial
        val result = mutableListOf<Allocation>()
        for (debt in ordered) {
            if (remaining == 0L) break
            val outstanding = (debt.amountRial - debt.alreadyAllocatedRial).coerceAtLeast(0L)
            val applied = minOf(remaining, outstanding)
            if (applied > 0L) {
                result += Allocation(debt.debtType, debt.debtId, applied)
                remaining -= applied
            }
        }
        return PaymentResult(result, remaining)
    }
}
