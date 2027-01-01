package ir.setarkhan.accounting

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Versioned authenticated backup envelope. No plaintext fallback is performed. */
internal object BackupCrypto {
    private val MAGIC = byteArrayOf(0x53, 0x54, 0x4B, 0x48) // STKH
    private const val VERSION: Byte = 1
    private const val ITERATIONS = 600_000
    private const val SALT_SIZE = 16
    private const val NONCE_SIZE = 12
    private const val TAG_BITS = 128
    private const val HEADER_SIZE = 4 + 1 + 4 + SALT_SIZE + NONCE_SIZE
    private const val MIN_PASSWORD = 12

    fun encrypt(plain: ByteArray, password: CharArray): ByteArray =
        encryptWithIterations(plain, password, ITERATIONS)

    /** Test seam: production encryption always uses ITERATIONS (600,000). */
    internal fun encryptForTest(plain: ByteArray, password: CharArray): ByteArray =
        encryptWithIterations(plain, password, 100_000)

    private fun encryptWithIterations(plain: ByteArray, password: CharArray, iterations: Int): ByteArray {
        require(iterations in 100_000..1_000_000)
        require(password.size >= MIN_PASSWORD) { "گذرواژه پشتیبان باید حداقل ۱۲ نویسه باشد." }
        require(password.any(Char::isLetter) && password.any(Char::isDigit)) { "گذرواژه باید ترکیبی از حروف و اعداد باشد." }
        val salt = ByteArray(SALT_SIZE).also(SecureRandom()::nextBytes)
        val nonce = ByteArray(NONCE_SIZE).also(SecureRandom()::nextBytes)
        val header = ByteBuffer.allocate(HEADER_SIZE).put(MAGIC).put(VERSION).putInt(iterations).put(salt).put(nonce).array()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(password, salt, iterations), GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(header)
        return header + cipher.doFinal(plain)
    }

    fun decrypt(envelope: ByteArray, password: CharArray): ByteArray {
        require(isEncrypted(envelope)) { "این فایل پشتیبان قدیمی و بدون رمزنگاری است؛ بازیابی آن نیازمند مسیر تأییدشده جداگانه است." }
        require(envelope.size > HEADER_SIZE + 16) { "فایل رمزنگاری‌شده ناقص است." }
        val buffer = ByteBuffer.wrap(envelope)
        val magic = ByteArray(4); buffer.get(magic)
        val version = buffer.get()
        require(version == VERSION) { "نسخه قالب پشتیبان ناشناخته است." }
        val iterations = buffer.int
        require(iterations in 100_000..1_000_000) { "پارامتر مشتق‌سازی کلید نامعتبر است." }
        val salt = ByteArray(SALT_SIZE); buffer.get(salt)
        val nonce = ByteArray(NONCE_SIZE); buffer.get(nonce)
        val header = envelope.copyOfRange(0, HEADER_SIZE)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(password, salt, iterations), GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(header)
        return try { cipher.doFinal(envelope, HEADER_SIZE, envelope.size - HEADER_SIZE) }
        catch (_: AEADBadTagException) { throw IllegalArgumentException("گذرواژه اشتباه است یا فایل پشتیبان دستکاری شده است.") }
    }

    fun isEncrypted(bytes: ByteArray): Boolean = bytes.size >= HEADER_SIZE && bytes.copyOfRange(0, 4).contentEquals(MAGIC)

    private fun key(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        return try { SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES") }
        finally { spec.clearPassword() }
    }
}
