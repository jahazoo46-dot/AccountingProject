package ir.setarkhan.accounting

/** Pure lockout rules, kept separate for deterministic JVM testing. */
internal object LoginThrottlePolicy {
    const val MAX_ATTEMPTS = 5
    const val BASE_LOCK_MS = 30_000L
    const val MAX_LOCK_MS = 15 * 60_000L

    fun remainingAttempts(failedAttempts: Int): Int = (MAX_ATTEMPTS - failedAttempts).coerceAtLeast(0)

    fun lockDurationMillis(lockLevel: Int): Long {
        require(lockLevel >= 1)
        val shift = (lockLevel - 1).coerceAtMost(30)
        return (BASE_LOCK_MS * (1L shl shift)).coerceAtMost(MAX_LOCK_MS)
    }
}
