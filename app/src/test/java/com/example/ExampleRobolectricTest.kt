package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.domain.generator.OfflineCodeGenerator
import com.example.domain.model.ParsedScanContent
import com.example.domain.parser.OfflineBarcodeParser
import com.example.domain.security.LinkFlagReason
import com.example.domain.security.LinkRiskLevel
import com.example.domain.security.LinkSafetyAnalyzer
import com.example.domain.totp.TotpEngine
import com.google.zxing.BarcodeFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExampleRobolectricTest {

    @Test
    fun `app name matches Naim QR`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Naim QR", context.getString(R.string.app_name))
    }

    @Test
    fun `parser extracts vCard contact details offline`() {
        val payload = "BEGIN:VCARD\nVERSION:3.0\nFN:Naim Hasan\nTEL:+8801711000000\nEMAIL:naim@example.com\nEND:VCARD"
        val parsed = OfflineBarcodeParser.parse(payload)
        assertTrue(parsed is ParsedScanContent.Contact)
        val contact = parsed as ParsedScanContent.Contact
        assertEquals("Naim Hasan", contact.name)
        assertEquals("+8801711000000", contact.phone)
        assertEquals("naim@example.com", contact.email)
    }

    @Test
    fun `parser handles escaped Wi-Fi credentials`() {
        val parsed = OfflineBarcodeParser.parse("WIFI:T:WPA;S:Home\\;Net;P:pass\\:123;;")
        assertTrue(parsed is ParsedScanContent.Wifi)
        val wifi = parsed as ParsedScanContent.Wifi
        assertEquals("Home;Net", wifi.ssid)
        assertEquals("pass:123", wifi.password)
        assertEquals("WPA", wifi.security)
    }

    @Test
    fun `link safety flags insecure http and strips tracking params`() {
        val report = LinkSafetyAnalyzer.analyze("http://bit.ly/deal?id=42&utm_source=fb&fbclid=xyz")
        assertEquals(LinkRiskLevel.CAUTION, report.riskLevel)
        assertTrue(report.reasons.contains(LinkFlagReason.INSECURE_HTTP))
        assertTrue(report.reasons.contains(LinkFlagReason.URL_SHORTENER))
        assertEquals(2, report.strippedTrackersCount)
        assertEquals("http://bit.ly/deal?id=42", report.cleanedUrl)
    }

    @Test
    fun `totp engine matches RFC 6238 SHA1 test vector`() {
        // RFC 6238 test secret ASCII "12345678901234567890" -> Base32 "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"
        val state = TotpEngine.compute(
            secretBase32 = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ",
            algorithm = "SHA1",
            digits = 8,
            periodSeconds = 30,
            nowMillis = 59_000L
        )
        assertNotNull(state)
        assertEquals("94287082", state?.code)
    }

    @Test
    fun `offline code generator creates scannable styled QR and Code128 bitmaps`() {
        val payload = "https://naimqr.local"
        val qr = OfflineCodeGenerator.generateBitmap(payload, BarcodeFormat.QR_CODE, 360, 360)
        assertTrue(qr.isSuccess)
        val bmp = qr.getOrNull()
        assertNotNull(bmp)

        val w = bmp!!.width
        val h = bmp.height
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        val source = com.google.zxing.RGBLuminanceSource(w, h, pixels)
        val decoded = com.google.zxing.MultiFormatReader().decode(
            com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(source))
        )
        assertEquals(payload, decoded.text)

        val c128 = OfflineCodeGenerator.generateBitmap("NAIM-2026", BarcodeFormat.CODE_128, 320, 120)
        assertTrue(c128.isSuccess)
        assertNotNull(c128.getOrNull())
    }
}
