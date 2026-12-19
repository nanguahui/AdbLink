package dev.adbp.console.data

import android.util.Base64
import java.security.MessageDigest

/**
 * ADB 公钥校验。
 *
 * 桌面 adb 生成的 adbkey.pub 是：`<base64> <注释，例如 user@host>`。
 * base64 解码后是 ADB 自己的 RSAPublicKey 结构：比 X.509 简单，2048 位固定 524 字节，
 * 头 4 字节为小端 0x40。
 */
object KeyUtil {
    private const val ADB_RSA_KEY_BYTES = 524
    private val ADB_KEY_HEADER = byteArrayOf(0x40, 0x00, 0x00, 0x00)

    fun parse(raw: String): Result<TrustedKey> {
        val text = raw.replace("\r", "").trim()
        if (text.isEmpty()) return Result.failure(IllegalArgumentException("内容是空的"))

        val line = text.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
            ?: return Result.failure(IllegalArgumentException("没找到公钥行"))

        val parts = line.split(Regex("\\s+"), limit = 2)
        val b64 = parts.firstOrNull().orEmpty()
        if (b64.isEmpty()) return Result.failure(IllegalArgumentException("公钥格式不对"))

        val blob = try {
            Base64.decode(b64, Base64.DEFAULT)
        } catch (_: Exception) {
            return Result.failure(IllegalArgumentException("base64 解码失败，请粘贴 adbkey.pub 整行内容"))
        }

        if (blob.size != ADB_RSA_KEY_BYTES) {
            return Result.failure(
                IllegalArgumentException(
                    "公钥长度是 ${blob.size} 字节，ADB 需要 2048 位 RSA 公钥（524 字节）。" +
                        "请确认粘贴的是电脑上的 adbkey.pub，不是 .android/adbkey 或别的文件"
                )
            )
        }
        for (i in ADB_KEY_HEADER.indices) {
            if (blob[i] != ADB_KEY_HEADER[i]) {
                return Result.failure(IllegalArgumentException("公钥头不对，不是 ADB 格式的公钥"))
            }
        }

        val fp = fingerprint(blob)
        val comment = parts.getOrNull(1)?.trim().orEmpty().ifEmpty { "adbkey" }
        val canonical = "$b64 $comment"
        return Result.success(TrustedKey(fp = fp, key = canonical, name = comment))
    }

    /** 与 AdbDebuggingManager.getFingerprints() 相同：MD5(解码后的公钥) 大写冒号分隔。 */
    fun fingerprint(decoded: ByteArray): String {
        val digest = MessageDigest.getInstance("MD5").digest(decoded)
        return digest.joinToString(":") { "%02X".format(it) }
    }

    fun fingerprintOfBase64(b64: String): String? {
        return try {
            fingerprint(Base64.decode(b64, Base64.DEFAULT))
        } catch (_: Exception) {
            null
        }
    }

    /** 从状态里的完整公钥行取 MD5 指纹（与系统 AdbDebuggingManager 的方法一致）。 */
    fun fingerprintOfKeyLine(key: String): String? {
        val b64 = key.trim().split(Regex("\\s+")).firstOrNull() ?: return null
        return fingerprintOfBase64(b64)
    }
}
