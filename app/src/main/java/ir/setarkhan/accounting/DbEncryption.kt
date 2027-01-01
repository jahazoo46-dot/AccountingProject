package ir.setarkhan.accounting

import android.content.Context
import android.util.Base64
import net.zetetic.database.sqlcipher.SQLiteDatabase
import java.io.File
import java.io.FileOutputStream
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * SQLCipher key lifecycle and one-time plaintext -> encrypted Room database conversion.
 * The random database key is wrapped by a non-exportable Android Keystore AES key.
 */
internal object DbEncryption {
    private const val DB_NAME = "setarkhan.db"
    private const val PREFS = "setarkhan_database_crypto_v1"
    private const val WRAPPED_KEY = "wrapped_database_key"
    private const val KEY_ALIAS = "setarkhan.database.wrap.v1"
    private const val PLAINTEXT_ROLLBACK = "setarkhan.db.plaintext.rollback"
    private const val TEMP_ENCRYPTED = "setarkhan.db.encrypted.tmp"
    private const val TAG_BITS = 128

    @Synchronized
    fun prepareRoomPassphrase(context: Context): ByteArray {
        System.loadLibrary("sqlcipher")
        val key = loadOrCreateDatabaseKey(context)
        val passphrase = "x'" + key.joinToString("") { "%02x".format(it) } + "'"
        key.fill(0)
        val passphraseBytes = passphrase.toByteArray(Charsets.UTF_8)
        val file = context.getDatabasePath(DB_NAME)
        // Remove only abandoned staging files; never remove the live database or its WAL here.
        File(file.parentFile, TEMP_ENCRYPTED).delete()
        File(file.parentFile, "$TEMP_ENCRYPTED-wal").delete()
        File(file.parentFile, "$TEMP_ENCRYPTED-shm").delete()
        File(file.parentFile, "setarkhan.backup.plain.tmp").delete()
        File(file.parentFile, "setarkhan.backup.plain.tmp-wal").delete()
        File(file.parentFile, "setarkhan.backup.plain.tmp-shm").delete()
        File(file.parentFile, "setarkhan.restore.plain.tmp").delete()
        // Recover an interrupted atomic swap before Room has a chance to create a new empty DB.
        if (!file.exists()) {
            val plaintextRollback = File(file.parentFile, PLAINTEXT_ROLLBACK)
            val encryptedRollback = File(file.parentFile, "$DB_NAME.encrypted.previous")
            when {
                plaintextRollback.exists() -> check(plaintextRollback.renameTo(file)) { "بازگردانی نسخه قبلی پایگاه داده ناموفق بود." }
                encryptedRollback.exists() -> check(encryptedRollback.renameTo(file)) { "بازگردانی نسخه رمزنگاری‌شده قبلی ناموفق بود." }
            }
        }
        if (file.exists() && isPlaintextSqlite(file)) {
            migratePlaintextFile(context, file, passphraseBytes)
        } else if (file.exists()) {
            try {
                verifyEncryptedFile(file, passphraseBytes)
            } catch (failure: Throwable) {
                rollbackPlaintextMigration(context)
                val restored = context.getDatabasePath(DB_NAME)
                if (!restored.exists()) throw failure
                if (isPlaintextSqlite(restored)) migratePlaintextFile(context, restored, passphraseBytes)
                verifyEncryptedFile(restored, passphraseBytes)
            }
        }
        return passphraseBytes
    }

    @Synchronized
    fun commitPlaintextMigration(context: Context) {
        File(context.databasePathParent(), PLAINTEXT_ROLLBACK).delete()
        File(context.databasePathParent(), "$DB_NAME.encrypted.previous").delete()
    }

    @Synchronized
    fun rollbackPlaintextMigration(context: Context) {
        val target = context.getDatabasePath(DB_NAME)
        val backup = File(target.parentFile, PLAINTEXT_ROLLBACK)
        val encryptedPrevious = File(target.parentFile, "$DB_NAME.encrypted.previous")
        if (backup.exists()) {
            target.delete()
            backup.renameTo(target)
        } else if (encryptedPrevious.exists()) {
            target.delete()
            encryptedPrevious.renameTo(target)
        }
        File(target.parentFile, TEMP_ENCRYPTED).delete()
    }

    /** Returns a consistent plaintext SQLite image for the password-encrypted portable backup. */
    @Synchronized
    fun exportPlaintextBackup(context: Context): ByteArray {
        System.loadLibrary("sqlcipher")
        val passphrase = currentPassphrase(context)
        val source = context.getDatabasePath(DB_NAME)
        check(source.exists()) { "پایگاه داده پیدا نشد." }
        val plain = File(source.parentFile, "setarkhan.backup.plain.tmp")
        plain.delete()
        try {
            val db = SQLiteDatabase.openOrCreateDatabase(source, passphrase, null, null, null)
            try {
                val version = readUserVersion(db)
                val path = sqlStringPath(plain)
                db.rawExecSQL("ATTACH DATABASE '$path' AS portable KEY '';" )
                db.rawExecSQL("SELECT sqlcipher_export('portable');")
                verifyTableCounts(db, "portable")
                db.rawExecSQL("PRAGMA portable.user_version=$version;")
                db.rawExecSQL("DETACH DATABASE portable;")
            } finally { db.close() }
            val bytes = plain.readBytes()
            require(BackupIntegrity.isSqlite(bytes)) { "نسخه قابل پشتیبان‌گیری پایگاه داده معتبر نیست." }
            return bytes
        } finally {
            plain.delete()
            File(plain.path + "-wal").delete()
            File(plain.path + "-shm").delete()
        }
    }

    /** Validates a decrypted backup and installs it encrypted under this device's Keystore key. */
    @Synchronized
    fun installPlaintextBackup(context: Context, bytes: ByteArray) {
        System.loadLibrary("sqlcipher")
        BackupIntegrity.validateDatabase(bytes)
        val passphrase = currentPassphrase(context)
        val target = context.getDatabasePath(DB_NAME)
        val plain = File(target.parentFile, "setarkhan.restore.plain.tmp")
        val encrypted = File(target.parentFile, TEMP_ENCRYPTED)
        val previous = File(target.parentFile, "$DB_NAME.encrypted.previous")
        plain.delete(); encrypted.delete()
        try {
            FileOutputStream(plain).use { it.write(bytes); it.fd.sync() }
            encryptPlaintextFile(plain, encrypted, passphrase)
            verifyEncryptedFile(encrypted, passphrase)
            replaceDatabaseAtomically(target, encrypted, previous)
        } finally {
            plain.delete(); encrypted.delete()
            // The previous encrypted DB is deliberately retained until Room opens successfully.
        }
    }

    private fun migratePlaintextFile(context: Context, target: File, passphrase: ByteArray) {
        val encrypted = File(target.parentFile, TEMP_ENCRYPTED)
        val rollback = File(target.parentFile, PLAINTEXT_ROLLBACK)
        encrypted.delete()
        check(!rollback.exists()) { "نسخه پشتیبان مهاجرت قبلی وجود دارد؛ بازیابی دستی لازم است." }
        try {
            encryptPlaintextFile(target, encrypted, passphrase)
            verifyEncryptedFile(encrypted, passphrase)
            if (!target.renameTo(rollback)) error("تهیه نسخه بازگشت از پایگاه داده قبلی ناموفق بود.")
            if (!encrypted.renameTo(target)) {
                rollback.renameTo(target)
                error("جایگزینی پایگاه داده رمزنگاری‌شده ناموفق بود.")
            }
        } catch (failure: Throwable) {
            encrypted.delete()
            if (!target.exists() && rollback.exists()) rollback.renameTo(target)
            throw failure
        }
    }

    private fun encryptPlaintextFile(source: File, destination: File, passphrase: ByteArray) {
        destination.delete()
        val plain = SQLiteDatabase.openOrCreateDatabase(source, "".toByteArray(Charsets.UTF_8), null, null, null)
        try {
            plain.rawQuery("PRAGMA wal_checkpoint(FULL)", emptyArray()).use { cursor ->
                check(cursor.moveToFirst() && cursor.getInt(0) == 0) { "پایگاه داده قدیمی در حال نوشتن است؛ مهاجرت امن انجام نشد." }
            }
            val version = readUserVersion(plain)
            val keyText = passphrase.toString(Charsets.UTF_8)
            val path = sqlStringPath(destination)
            plain.rawExecSQL("ATTACH DATABASE '$path' AS encrypted KEY \"$keyText\";")
            plain.rawExecSQL("SELECT sqlcipher_export('encrypted');")
            verifyTableCounts(plain, "encrypted")
            plain.rawExecSQL("PRAGMA encrypted.user_version=$version;")
            plain.rawExecSQL("DETACH DATABASE encrypted;")
        } finally { plain.close() }
        // The source may have been in WAL mode. Do not let its sidecars attach to the new cipher file.
        File(source.path + "-wal").delete()
        File(source.path + "-shm").delete()
        check(destination.exists() && destination.length() > 100) { "خروجی رمزنگاری پایگاه داده ایجاد نشد." }
    }

    private fun verifyEncryptedFile(file: File, passphrase: ByteArray) {
        val db = SQLiteDatabase.openOrCreateDatabase(file, passphrase, null, null, null)
        try {
            db.rawQuery("PRAGMA integrity_check", emptyArray()).use { cursor ->
                check(cursor.moveToFirst() && cursor.getString(0).equals("ok", ignoreCase = true)) {
                    "آزمون تمامیت پایگاه داده رمزنگاری‌شده ناموفق بود."
                }
            }
        } finally { db.close() }
    }

    private fun readUserVersion(db: SQLiteDatabase): Int =
        db.rawQuery("PRAGMA user_version", emptyArray()).use { cursor ->
            check(cursor.moveToFirst()); cursor.getInt(0)
        }

    /** Compare every user-table row count before accepting an exported database image. */
    private fun verifyTableCounts(db: SQLiteDatabase, destinationSchema: String) {
        val tables = mutableListOf<String>()
        db.rawQuery("SELECT name FROM main.sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'", emptyArray()).use { cursor ->
            while (cursor.moveToNext()) tables += cursor.getString(0)
        }
        for (table in tables) {
            val quoted = table.replace("\"", "\"\"")
            val sourceCount = db.rawQuery("SELECT COUNT(*) FROM main.\"$quoted\"", emptyArray()).use { c ->
                check(c.moveToFirst()); c.getLong(0)
            }
            val copiedCount = db.rawQuery("SELECT COUNT(*) FROM $destinationSchema.\"$quoted\"", emptyArray()).use { c ->
                check(c.moveToFirst()); c.getLong(0)
            }
            check(sourceCount == copiedCount) { "تعداد رکوردهای جدول $table پس از رمزنگاری/پشتیبان‌گیری تغییر کرده است." }
        }
    }

    private fun isPlaintextSqlite(file: File): Boolean = runCatching {
        file.inputStream().use { input ->
            val header = ByteArray(16)
            var offset = 0
            while (offset < header.size) {
                val count = input.read(header, offset, header.size - offset)
                if (count < 0) return@runCatching false
                offset += count
            }
            String(header, Charsets.US_ASCII) == "SQLite format 3\u0000"
        }
    }.getOrDefault(false)

    private fun replaceDatabaseAtomically(target: File, staged: File, previous: File) {
        val wal = File(target.parentFile, "$DB_NAME-wal")
        val shm = File(target.parentFile, "$DB_NAME-shm")
        check(!previous.exists()) { "نسخه بازگشت قبلی هنوز تعیین تکلیف نشده است؛ ابتدا بازیابی امنیتی را کامل کنید." }
        check(!wal.exists() || wal.delete()) { "پاک‌سازی WAL ناموفق بود." }
        check(!shm.exists() || shm.delete()) { "پاک‌سازی SHM ناموفق بود." }
        if (target.exists()) check(target.renameTo(previous)) { "تهیه نسخه بازگشت ناموفق بود." }
        if (!staged.renameTo(target)) {
            if (previous.exists()) previous.renameTo(target)
            error("نصب پایگاه داده جدید ناموفق بود؛ نسخه قبلی حفظ شد.")
        }
        // Keep previous until the next Room open has completed successfully.
    }

    private fun currentPassphrase(context: Context): ByteArray {
        val raw = unwrapDatabaseKey(context)
        return try { ("x'" + raw.joinToString("") { "%02x".format(it) } + "'").toByteArray(Charsets.UTF_8) }
        finally { raw.fill(0) }
    }

    private fun loadOrCreateDatabaseKey(context: Context): ByteArray {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString(WRAPPED_KEY, null)
        if (stored != null) return unwrapDatabaseKey(context)
        val raw = ByteArray(32).also(SecureRandom()::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, wrappingKey())
        val blob = cipher.iv + cipher.doFinal(raw)
        check(prefs.edit().putString(WRAPPED_KEY, Base64.encodeToString(blob, Base64.NO_WRAP)).commit()) {
            "ذخیره امن کلید پایگاه داده ناموفق بود."
        }
        return raw
    }

    private fun unwrapDatabaseKey(context: Context): ByteArray {
        val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(WRAPPED_KEY, null)
            ?: error("کلید پایگاه داده رمزنگاری‌شده موجود نیست؛ از بازیابی پشتیبان استفاده کنید.")
        val blob = Base64.decode(stored, Base64.NO_WRAP)
        require(blob.size > 12 + 16) { "ساختار کلید پایگاه داده معتبر نیست." }
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existingKey = store.getKey(KEY_ALIAS, null) as? SecretKey
            ?: error("کلید امن دستگاه در دسترس نیست؛ برای جلوگیری از از دست رفتن اطلاعات، پایگاه داده بازنویسی نشد. از پشتیبان رمزدار بازیابی کنید.")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, existingKey, GCMParameterSpec(TAG_BITS, blob.copyOfRange(0, 12)))
        return cipher.doFinal(blob.copyOfRange(12, blob.size)).also {
            require(it.size == 32) { "طول کلید پایگاه داده معتبر نیست." }
        }
    }

    private fun wrappingKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance("AES", "AndroidKeyStore")
        generator.init(android.security.keystore.KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or android.security.keystore.KeyProperties.PURPOSE_DECRYPT
        ).setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).setRandomizedEncryptionRequired(true).build())
        return generator.generateKey()
    }

    private fun sqlStringPath(file: File): String = file.absolutePath.replace("'", "''")
    private fun Context.databasePathParent(): File = getDatabasePath(DB_NAME).parentFile!!
}
