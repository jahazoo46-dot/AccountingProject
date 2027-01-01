package ir.setarkhan.accounting

import android.content.Context

/** Result of a local PIN authentication attempt. */
internal sealed class LoginAttempt {
    data object Success : LoginAttempt()
    data class Invalid(val remaining: Int) : LoginAttempt()
    data class Locked(val remainingMillis: Long) : LoginAttempt()
}

/** Local, per-role throttling. No PIN or PIN-derived value is written to the audit log. */
internal object LoginSecurity {
    const val DEFAULT_IDLE_LOCK_SECONDS = 120
    const val MIN_IDLE_LOCK_SECONDS = 30
    const val MAX_IDLE_LOCK_SECONDS = 600
    private const val PREFS = "setarkhan_login_security_v1"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun key(role: AppRole, suffix: String) = "${role.name.lowercase()}_$suffix"

    fun idleLockSeconds(context: Context): Int = prefs(context).getInt("idle_lock_seconds", DEFAULT_IDLE_LOCK_SECONDS)
        .coerceIn(MIN_IDLE_LOCK_SECONDS, MAX_IDLE_LOCK_SECONDS)

    fun setIdleLockSeconds(context: Context, seconds: Int) {
        require(seconds in MIN_IDLE_LOCK_SECONDS..MAX_IDLE_LOCK_SECONDS)
        prefs(context).edit().putInt("idle_lock_seconds", seconds).apply()
    }

    fun authenticate(context: Context, role: AppRole, pin: CharArray, now: Long = System.currentTimeMillis()): LoginAttempt {
        val p = prefs(context)
        val until = p.getLong(key(role, "locked_until"), 0L)
        if (until > now) return LoginAttempt.Locked(until - now)
        if (LocalAuth.verify(context, role, pin)) {
            p.edit().remove(key(role, "attempts")).remove(key(role, "locked_until")).remove(key(role, "lock_level")).apply()
            return LoginAttempt.Success
        }
        val attempts = p.getInt(key(role, "attempts"), 0) + 1
        if (attempts < LoginThrottlePolicy.MAX_ATTEMPTS) {
            p.edit().putInt(key(role, "attempts"), attempts).apply()
            return LoginAttempt.Invalid(LoginThrottlePolicy.remainingAttempts(attempts))
        }
        val level = (p.getInt(key(role, "lock_level"), 0) + 1).coerceAtMost(10)
        val duration = LoginThrottlePolicy.lockDurationMillis(level)
        p.edit().putInt(key(role, "attempts"), 0)
            .putInt(key(role, "lock_level"), level)
            .putLong(key(role, "locked_until"), now + duration).apply()
        return LoginAttempt.Locked(duration)
    }
}
