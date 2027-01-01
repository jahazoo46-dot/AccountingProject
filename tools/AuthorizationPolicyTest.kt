import ir.setarkhan.accounting.AuthorizationPolicy

fun main() {
    val adminOnly = listOf(
        "INITIALIZE_COMPLEX", "UPDATE_UNIT", "ISSUE_MONTHLY_CHARGE",
        "ISSUE_EXTRA_ASSESSMENT", "MANAGE_CASH_BOOK", "VOID_FINANCIAL_DOCUMENT",
        "CHANGE_ACCESS", "RESTORE_BACKUP"
    )
    val shared = listOf("RECORD_PAYMENT", "RECORD_EXPENSE", "AUDIT_LOGIN")

    for (operation in adminOnly) {
        check(AuthorizationPolicy.isAllowed("MAIN_ADMIN", operation)) { "Admin denied: $operation" }
        check(!AuthorizationPolicy.isAllowed("FINANCE", operation)) { "Finance unexpectedly allowed: $operation" }
    }
    for (operation in shared) {
        check(AuthorizationPolicy.isAllowed("MAIN_ADMIN", operation)) { "Admin denied: $operation" }
        check(AuthorizationPolicy.isAllowed("FINANCE", operation)) { "Finance denied: $operation" }
    }
    check(!AuthorizationPolicy.isAllowed("UNKNOWN_ROLE", "RECORD_PAYMENT"))
    check(!AuthorizationPolicy.isAllowed("FINANCE", "UNKNOWN_OPERATION"))
    check(!AuthorizationPolicy.isAllowed("", ""))
    println("PASS: authorization role matrix (8 admin-only, 3 shared, unknown role/operation denied)")
}
