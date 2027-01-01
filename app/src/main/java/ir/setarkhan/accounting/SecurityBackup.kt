package ir.setarkhan.accounting

import android.content.Context
import android.net.Uri
import android.util.Base64
import ir.setarkhan.accounting.data.AppDb
import ir.setarkhan.accounting.data.DbProvider
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

internal enum class AppRole(val title: String) { MAIN_ADMIN("مدیر اصلی"), FINANCE("مدیر مالی") }

internal object LocalAuth {
    private const val PREF = "setarkhan_local_auth_v12"
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val KEY_ALIAS = "setarkhan.local-auth.wrap.v1"
    private fun prefs(c: Context) = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun isConfigured(c: Context) = prefs(c).contains("admin_secure") ||
        (prefs(c).contains("admin_hash") && prefs(c).contains("finance_hash"))

    fun setPin(c: Context, role: AppRole, pin: CharArray) {
        require(pin.size >= 6 && pin.all { it.isDigit() }) { "رمز باید حداقل ۶ رقم باشد." }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = derive(pin, salt)
        val clear = ByteArray(salt.size + hash.size)
        System.arraycopy(salt, 0, clear, 0, salt.size)
        System.arraycopy(hash, 0, clear, salt.size, hash.size)
        try {
            val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, wrappingKey())
            val encrypted = cipher.iv + cipher.doFinal(clear)
            prefs(c).edit().putString(secureKey(role), Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .remove(legacyPrefix(role) + "_salt").remove(legacyPrefix(role) + "_hash").apply()
        } finally { clear.fill(0); hash.fill(0); salt.fill(0) }
    }

    fun verify(c: Context, role: AppRole, pin: CharArray): Boolean {
        val p = prefs(c)
        val secure = p.getString(secureKey(role), null)
        if (secure != null) {
            val blob = Base64.decode(secure, Base64.NO_WRAP)
            require(blob.size > 12 + 16) { "اطلاعات امن رمز معتبر نیست." }
            val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(javax.crypto.Cipher.DECRYPT_MODE, wrappingKey(), javax.crypto.spec.GCMParameterSpec(128, blob.copyOfRange(0, 12)))
            val clear = cipher.doFinal(blob.copyOfRange(12, blob.size))
            try {
                require(clear.size == 48) { "ساختار اطلاعات رمز معتبر نیست." }
                val salt = clear.copyOfRange(0, 16)
                val expected = clear.copyOfRange(16, 48)
                val actual = derive(pin, salt)
                return try { java.security.MessageDigest.isEqual(expected, actual) }
                finally { salt.fill(0); expected.fill(0); actual.fill(0) }
            } finally { clear.fill(0) }
        }
        // One-time migration: verify legacy PBKDF2 material, then immediately wrap it with Keystore.
        val prefix = legacyPrefix(role)
        val saltText = p.getString("${prefix}_salt", null) ?: return false
        val hashText = p.getString("${prefix}_hash", null) ?: return false
        val expected = Base64.decode(hashText, Base64.NO_WRAP)
        val salt = Base64.decode(saltText, Base64.NO_WRAP)
        val actual = derive(pin, salt)
        val valid = java.security.MessageDigest.isEqual(expected, actual)
        expected.fill(0); actual.fill(0)
        if (valid) setPin(c, role, pin)
        salt.fill(0)
        return valid
    }

    private fun legacyPrefix(role: AppRole) = if (role == AppRole.MAIN_ADMIN) "admin" else "finance"
    private fun secureKey(role: AppRole) = legacyPrefix(role) + "_secure"
    private fun wrappingKey(): java.security.Key {
        val store = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? javax.crypto.SecretKey)?.let { return it }
        val generator = javax.crypto.KeyGenerator.getInstance("AES", "AndroidKeyStore")
        val spec = android.security.keystore.KeyGenParameterSpec.Builder(KEY_ALIAS,
            android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or android.security.keystore.KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).setRandomizedEncryptionRequired(true).build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun derive(pin: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin, salt, ITERATIONS, KEY_BITS)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }
}

internal object BackupManager {
    private const val DB_NAME = "setarkhan.db"
    private const val MAX_BACKUP_BYTES = BackupIntegrity.MAX_BACKUP_BYTES
    private const val INFO_NAME = "BACKUP_INFO.txt"

    fun export(context: Context, db: AppDb, uri: Uri, password: CharArray) {
        // Flush committed WAL pages before copying the main database file.
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { cursor ->
            if (cursor.moveToFirst()) {
                // A busy checkpoint can leave committed pages in WAL; refuse an unsafe copy.
                val busy = cursor.getInt(0)
                require(busy == 0) { "پایگاه داده در حال استفاده است؛ کمی بعد دوباره پشتیبان بگیرید." }
            }
        }
        // Export a consistent plaintext SQLite image from SQLCipher; the portable backup
        // is then protected by the user-selected AES-GCM backup password.
        val bytes = DbEncryption.exportPlaintextBackup(context)
        BackupIntegrity.validateDatabase(bytes)
        val digest = BackupIntegrity.sha256(bytes)
        val payload = ByteArrayOutputStream().also { buffer ->
            ZipOutputStream(buffer).use { zip ->
                zip.putNextEntry(ZipEntry(DB_NAME)); zip.write(bytes); zip.closeEntry()
                zip.putNextEntry(ZipEntry("SHA256.txt")); zip.write(digest.toByteArray(Charsets.US_ASCII)); zip.closeEntry()
                zip.putNextEntry(ZipEntry(INFO_NAME))
                zip.write("پشتیبان پایگاه داده مجتمع مسکونی ستارخان\nفرمت: ZIP + SHA-256 + AES-256-GCM\nحداکثر اندازه پایگاه داده: 256 MiB".toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }.toByteArray()
        val encrypted = BackupCrypto.encrypt(payload, password)
        context.contentResolver.openOutputStream(uri)?.use { it.write(encrypted); it.flush() }
            ?: error("امکان نوشتن فایل وجود ندارد.")
    }

    fun restore(context: Context, db: AppDb, uri: Uri, password: CharArray) {
        val encrypted = context.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream(); val buffer = ByteArray(8192); var total = 0L
            while (true) { val n = input.read(buffer); if (n < 0) break; total += n
                require(total <= MAX_BACKUP_BYTES + 2L * 1024 * 1024) { "اندازه فایل پشتیبان بیش از حد مجاز است." }
                out.write(buffer, 0, n)
            }; out.toByteArray()
        } ?: error("فایل انتخاب‌شده قابل خواندن نیست.")
        val payload = BackupCrypto.decrypt(encrypted, password)
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(payload.inputStream()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (!entry.isDirectory && (entry.name == DB_NAME || entry.name == "SHA256.txt")) {
                        require(!entries.containsKey(entry.name)) { "فایل پشتیبان دارای ورودی تکراری است." }
                        val out = ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        var total = 0L
                        while (true) {
                            val count = zip.read(buffer)
                            if (count < 0) break
                            total += count
                            require(total <= if (entry.name == DB_NAME) MAX_BACKUP_BYTES else 128L) { "اندازه یکی از اجزای پشتیبان غیرمجاز است." }
                            out.write(buffer, 0, count)
                        }
                        entries[entry.name] = out.toByteArray()
                    }
                    zip.closeEntry()
                }
        }

        val bytes = entries[DB_NAME] ?: error("فایل پایگاه داده داخل پشتیبان وجود ندارد.")
        BackupIntegrity.validateDatabase(bytes)
        val expected = entries["SHA256.txt"]?.toString(Charsets.US_ASCII)?.trim()
            ?: error("فایل کنترل سلامت وجود ندارد.")
        BackupIntegrity.validateDigest(bytes, expected)

        // SQLCipher encrypts the validated plaintext backup under this device's Keystore key
        // before the live database file is replaced. A previous encrypted copy is retained
        // until Room opens successfully on the next database access.
        DbProvider.close()
        DbEncryption.installPlaintextBackup(context, bytes)
    }


    /** Restore only the historical ZIP format after the UI has obtained explicit admin approval. */
    fun restoreLegacy(context: Context, db: AppDb, uri: Uri, explicitlyApproved: Boolean) {
        require(explicitlyApproved) { "بازیابی پشتیبان قدیمی بدون تأیید صریح مدیر اصلی مجاز نیست." }
        val raw = context.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream(); val buffer = ByteArray(8192); var total = 0L
            while (true) {
                val n = input.read(buffer); if (n < 0) break
                total += n
                require(total <= MAX_BACKUP_BYTES + 2L * 1024 * 1024) { "اندازه فایل پشتیبان بیش از حد مجاز است." }
                out.write(buffer, 0, n)
            }
            out.toByteArray()
        } ?: error("فایل انتخاب‌شده قابل خواندن نیست.")
        require(!BackupCrypto.isEncrypted(raw)) { "این فایل پشتیبان رمزنگاری‌شده است؛ از مسیر بازیابی عادی استفاده کنید." }
        require(raw.size >= 4 && raw[0] == 0x50.toByte() && raw[1] == 0x4b.toByte()) { "قالب فایل ZIP قدیمی معتبر نیست." }
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(raw.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory) {
                    require(entry.name == DB_NAME || entry.name == "SHA256.txt" || entry.name == INFO_NAME) { "پشتیبان قدیمی شامل فایل ناشناخته است." }
                    if (entry.name == INFO_NAME) { zip.closeEntry(); continue }
                    require(!entries.containsKey(entry.name)) { "فایل پشتیبان دارای ورودی تکراری است." }
                    val out = ByteArrayOutputStream(); val buffer = ByteArray(8192); var total = 0L
                    while (true) {
                        val count = zip.read(buffer); if (count < 0) break
                        total += count
                        require(total <= if (entry.name == DB_NAME) MAX_BACKUP_BYTES else 128L) { "اندازه یکی از اجزای پشتیبان غیرمجاز است." }
                        out.write(buffer, 0, count)
                    }
                    entries[entry.name] = out.toByteArray()
                }
                zip.closeEntry()
            }
        }
        val bytes = entries[DB_NAME] ?: error("فایل پایگاه داده داخل پشتیبان قدیمی وجود ندارد.")
        BackupIntegrity.validateDatabase(bytes)
        val expected = entries["SHA256.txt"]?.toString(Charsets.US_ASCII)?.trim()
            ?: error("فایل کنترل سلامت در پشتیبان قدیمی وجود ندارد.")
        BackupIntegrity.validateDigest(bytes, expected)
        DbProvider.close()
        DbEncryption.installPlaintextBackup(context, bytes)
    }

    fun isLegacyZip(context: Context, uri: Uri): Boolean {
        val header = context.contentResolver.openInputStream(uri)?.use { input -> ByteArray(4).also { bytes ->
            var offset = 0
            while (offset < bytes.size) { val n = input.read(bytes, offset, bytes.size - offset); if (n < 0) break; offset += n }
        } } ?: return false
        return header.size >= 2 && header[0] == 0x50.toByte() && header[1] == 0x4b.toByte()
    }


}
