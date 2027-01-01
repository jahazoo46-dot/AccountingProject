import ir.setarkhan.accounting.BackupIntegrity

fun main() {
    val db = ByteArray(128)
    "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII).copyInto(db)
    BackupIntegrity.validateDatabase(db)
    val digest = BackupIntegrity.sha256(db)
    BackupIntegrity.validateDigest(db, digest)
    check(runCatching { BackupIntegrity.validateDigest(db, "0".repeat(64)) }.isFailure)
    check(runCatching { BackupIntegrity.validateDatabase(ByteArray(128)) }.isFailure)
    check(runCatching { BackupIntegrity.validateDatabase(ByteArray(100)) }.isFailure)
    println("PASS: backup integrity (SQLite header, size bounds, SHA-256 match and tamper rejection)")
}
