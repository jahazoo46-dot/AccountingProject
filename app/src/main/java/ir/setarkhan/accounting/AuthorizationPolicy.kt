package ir.setarkhan.accounting

/** Pure, deterministic role matrix shared by runtime authorization and JVM tests. */
internal object AuthorizationPolicy {
    private val permissions: Map<String, Set<String>> = mapOf(
        "INITIALIZE_COMPLEX" to setOf("MAIN_ADMIN"),
        "UPDATE_UNIT" to setOf("MAIN_ADMIN"),
        "ISSUE_MONTHLY_CHARGE" to setOf("MAIN_ADMIN"),
        "RECORD_PAYMENT" to setOf("MAIN_ADMIN", "FINANCE"),
        "RECORD_EXPENSE" to setOf("MAIN_ADMIN", "FINANCE"),
        "ISSUE_EXTRA_ASSESSMENT" to setOf("MAIN_ADMIN"),
        "MANAGE_CASH_BOOK" to setOf("MAIN_ADMIN"),
        "VOID_FINANCIAL_DOCUMENT" to setOf("MAIN_ADMIN"),
        "CHANGE_ACCESS" to setOf("MAIN_ADMIN"),
        "RESTORE_BACKUP" to setOf("MAIN_ADMIN"),
        "AUDIT_LOGIN" to setOf("MAIN_ADMIN", "FINANCE")
    )

    fun isAllowed(role: String, operation: String): Boolean =
        permissions[operation]?.contains(role) == true
}
