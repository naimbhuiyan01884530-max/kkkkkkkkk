package com.example.domain.totp

import java.nio.ByteBuffer
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.pow

data class TotpState(
    val code: String,
    val remainingSeconds: Int,
    val periodSeconds: Int,
    val progress: Float
)

object TotpEngine {

    fun compute(
        secretBase32: String,
        algorithm: String = "SHA1",
        digits: Int = 6,
        periodSeconds: Int = 30,
        nowMillis: Long = System.currentTimeMillis()
    ): TotpState? {
        val keyBytes = decodeBase32(secretBase32) ?: return null
        if (keyBytes.isEmpty()) return null

        val safePeriod = periodSeconds.coerceIn(10, 120)
        val safeDigits = digits.coerceIn(6, 8)
        val totalSeconds = nowMillis / 1000L
        val counter = totalSeconds / safePeriod
        val elapsedInWindow = (totalSeconds % safePeriod).toInt()
        val remaining = safePeriod - elapsedInWindow
        val progress = remaining.toFloat() / safePeriod.toFloat()

        val hmacAlgorithm = when (algorithm.uppercase(Locale.ROOT)) {
            "SHA256" -> "HmacSHA256"
            "SHA512" -> "HmacSHA512"
            else -> "HmacSHA1"
        }

        val data = ByteBuffer.allocate(8).putLong(counter).array()
        val mac = Mac.getInstance(hmacAlgorithm)
        mac.init(SecretKeySpec(keyBytes, hmacAlgorithm))
        val hash = mac.doFinal(data)

        val offset = hash[hash.size - 1].toInt() and 0x0F
        val binary = ((hash[offset].toInt() and 0x7F) shl 24) or
            ((hash[offset + 1].toInt() and 0xFF) shl 16) or
            ((hash[offset + 2].toInt() and 0xFF) shl 8) or
            (hash[offset + 3].toInt() and 0xFF)

        val modulo = 10.0.pow(safeDigits).toInt()
        val otp = (binary % modulo).toString().padStart(safeDigits, '0')

        return TotpState(
            code = otp,
            remainingSeconds = remaining,
            periodSeconds = safePeriod,
            progress = progress
        )
    }

    internal fun decodeBase32(input: String): ByteArray? {
        val cleaned = input.uppercase(Locale.ROOT)
            .replace("=", "")
            .replace(" ", "")
            .replace("-", "")
            .trim()
        if (cleaned.isEmpty()) return null

        val output = ArrayList<Byte>((cleaned.length * 5) / 8)
        var buffer = 0
        var bitsLeft = 0

        for (ch in cleaned) {
            val value = when (ch) {
                in 'A'..'Z' -> ch.code - 'A'.code
                in '2'..'7' -> ch.code - '2'.code + 26
                else -> return null
            }
            buffer = (buffer shl 5) or value
            bitsLeft += 5
            if (bitsLeft >= 8) {
                output.add(((buffer shr (bitsLeft - 8)) and 0xFF).toByte())
                bitsLeft -= 8
            }
        }
        return output.toByteArray()
    }
}
