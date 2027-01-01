package ir.setarkhan.accounting

import java.security.MessageDigest

/** Pure backup-file checks shared by the Android backup flow and JVM smoke tests. */
internal object BackupIntegrity {
    const val MAX_BACKUP_BYTES = 256L * 1024L * 1024L

    fun isSqlite(bytes: ByteArray): Boolean =
        bytes.size >= 16 && String(bytes.copyOfRange(0, 16), Charsets.US_ASCII) == "SQLite format 3\u0000"

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun validateDatabase(bytes: ByteArray) {
        require(bytes.size.toLong() in 101L..MAX_BACKUP_BYTES) { "اندازه پایگاه داده معتبر نیست." }
        require(isSqlite(bytes)) { "ساختار پایگاه داده معتبر نیست." }
    }

    fun validateDigest(bytes: ByteArray, expected: String) {
        require(expected.matches(Regex("[0-9a-fA-F]{64}"))) { "قالب هش پشتیبان معتبر نیست." }
        require(MessageDigest.isEqual(expected.lowercase().toByteArray(), sha256(bytes).toByteArray())) {
            "هش فایل پشتیبان معتبر نیست."
        }
    }
}
