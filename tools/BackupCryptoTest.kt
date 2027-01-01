fun main() {
    val plain = "Setarkhan backup test payload".toByteArray()
    val password = "SecurePass2026".toCharArray()
    val encrypted = ir.setarkhan.accounting.BackupCrypto.encryptForTest(plain, password)
    check(ir.setarkhan.accounting.BackupCrypto.isEncrypted(encrypted))
    check(ir.setarkhan.accounting.BackupCrypto.decrypt(encrypted, password).contentEquals(plain))
    check(runCatching { ir.setarkhan.accounting.BackupCrypto.decrypt(encrypted, "WrongPass2026".toCharArray()) }.isFailure)
    val tampered = encrypted.copyOf().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }
    check(runCatching { ir.setarkhan.accounting.BackupCrypto.decrypt(tampered, password) }.isFailure)
    val unknown = encrypted.copyOf().also { it[4] = 99 }
    check(runCatching { ir.setarkhan.accounting.BackupCrypto.decrypt(unknown, password) }.isFailure)
    check(!ir.setarkhan.accounting.BackupCrypto.isEncrypted(byteArrayOf(0x50,0x4b,0x03,0x04)))
    check(runCatching { ir.setarkhan.accounting.BackupCrypto.encrypt(plain, "short".toCharArray()) }.isFailure)
    println("PASS: AES-256-GCM round-trip, wrong password, tamper, unknown version, legacy ZIP detection and weak password rejection")
}
