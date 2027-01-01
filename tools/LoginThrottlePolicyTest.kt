fun main() {
    check(ir.setarkhan.accounting.LoginThrottlePolicy.remainingAttempts(1) == 4)
    check(ir.setarkhan.accounting.LoginThrottlePolicy.remainingAttempts(4) == 1)
    check(ir.setarkhan.accounting.LoginThrottlePolicy.remainingAttempts(5) == 0)
    check(ir.setarkhan.accounting.LoginThrottlePolicy.lockDurationMillis(1) == 30_000L)
    check(ir.setarkhan.accounting.LoginThrottlePolicy.lockDurationMillis(2) == 60_000L)
    check(ir.setarkhan.accounting.LoginThrottlePolicy.lockDurationMillis(3) == 120_000L)
    check(ir.setarkhan.accounting.LoginThrottlePolicy.lockDurationMillis(99) == 900_000L)
    println("LoginThrottlePolicyTest: OK")
}
