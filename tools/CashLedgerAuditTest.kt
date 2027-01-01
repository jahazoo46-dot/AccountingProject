import ir.setarkhan.accounting.data.CashLedgerAudit

fun main() {
    val valid = listOf(
        CashLedgerAudit.Movement(1, 1, "INCOME", 50_000),
        CashLedgerAudit.Movement(2, 1, "TRANSFER_OUT", 20_000, "T-1"),
        CashLedgerAudit.Movement(3, 2, "TRANSFER_IN", 20_000, "T-1"),
        CashLedgerAudit.Movement(4, 2, "EXPENSE", 5_000)
    )
    check(CashLedgerAudit.inspect(valid).isEmpty())
    check(CashLedgerAudit.balance(10_000, 1, valid) == 40_000L)
    check(CashLedgerAudit.balance(0, 2, valid) == 15_000L)

    val broken = listOf(
        CashLedgerAudit.Movement(5, 1, "TRANSFER_OUT", 12_000, "T-2"),
        CashLedgerAudit.Movement(6, 2, "TRANSFER_IN", 11_000, "T-2"),
        CashLedgerAudit.Movement(7, 1, "EXPENSE", 0)
    )
    val codes = CashLedgerAudit.inspect(broken).map { it.code }.toSet()
    check("UNBALANCED_TRANSFER" in codes)
    check("INVALID_AMOUNT" in codes)
    check(runCatching { CashLedgerAudit.balance(0, 1, broken) }.isFailure)

    // Voided records are excluded; transfer groups with a single active leg are flagged.
    check(CashLedgerAudit.inspect(listOf(
        CashLedgerAudit.Movement(8, 1, "TRANSFER_OUT", 100, "T-3", voided = true)
    )).isEmpty())
    println("PASS: CashLedgerAudit (balanced transfers, account balances, invalid amounts, voided movements)")
}
