package com.example.domain.parser

import android.net.Uri
import com.example.domain.model.ParsedScanContent
import com.google.mlkit.vision.barcode.common.Barcode
import java.net.URLDecoder
import java.util.Locale

object OfflineBarcodeParser {

    fun formatDisplayName(format: Int): String = when (format) {
        Barcode.FORMAT_QR_CODE -> "QR Code"
        Barcode.FORMAT_AZTEC -> "Aztec"
        Barcode.FORMAT_DATA_MATRIX -> "Data Matrix"
        Barcode.FORMAT_PDF417 -> "PDF417"
        Barcode.FORMAT_EAN_13 -> "EAN-13"
        Barcode.FORMAT_EAN_8 -> "EAN-8"
        Barcode.FORMAT_UPC_A -> "UPC-A"
        Barcode.FORMAT_UPC_E -> "UPC-E"
        Barcode.FORMAT_CODE_128 -> "Code 128"
        Barcode.FORMAT_CODE_39 -> "Code 39"
        Barcode.FORMAT_CODE_93 -> "Code 93"
        Barcode.FORMAT_ITF -> "ITF"
        Barcode.FORMAT_CODABAR -> "Codabar"
        else -> "Code"
    }

    fun is1DProductFormat(format: Int): Boolean = format in setOf(
        Barcode.FORMAT_EAN_13,
        Barcode.FORMAT_EAN_8,
        Barcode.FORMAT_UPC_A,
        Barcode.FORMAT_UPC_E,
        Barcode.FORMAT_CODE_128,
        Barcode.FORMAT_CODE_39,
        Barcode.FORMAT_CODE_93,
        Barcode.FORMAT_ITF,
        Barcode.FORMAT_CODABAR
    )

    fun parse(rawValue: String, format: Int = Barcode.FORMAT_QR_CODE): ParsedScanContent {
        val raw = rawValue.trim()
        if (raw.isEmpty()) return ParsedScanContent.PlainText("")

        val lower = raw.lowercase(Locale.ROOT)

        // 1. 2FA TOTP (otpauth://totp/...)
        if (lower.startsWith("otpauth://")) {
            parseTotp(raw)?.let { return it }
        }

        // 2. Wi-Fi
        if (lower.startsWith("wifi:")) {
            parseWifi(raw)?.let { return it }
        }

        // 4. vCard / MeCard
        if (raw.contains("BEGIN:VCARD", ignoreCase = true)) {
            return parseVCard(raw)
        }
        if (lower.startsWith("mecard:")) {
            return parseMeCard(raw)
        }

        // 5. Calendar VEVENT
        if (raw.contains("BEGIN:VEVENT", ignoreCase = true)) {
            return parseCalendar(raw)
        }

        // 6. WhatsApp & Telegram
        if (lower.startsWith("https://wa.me/") || lower.startsWith("http://wa.me/") ||
            lower.startsWith("https://api.whatsapp.com/") || lower.startsWith("whatsapp://")
        ) {
            return parseWhatsApp(raw)
        }
        if (lower.startsWith("https://t.me/") || lower.startsWith("http://t.me/") ||
            lower.startsWith("https://telegram.me/") || lower.startsWith("tg://")
        ) {
            return parseTelegram(raw)
        }

        // 7. Email
        if (lower.startsWith("mailto:") || lower.startsWith("matmsg:")) {
            return parseEmail(raw)
        }

        // 8. Phone
        if (lower.startsWith("tel:")) {
            val number = raw.substring(4).trim()
            return ParsedScanContent.Phone(raw = raw, number = number)
        }

        // 9. SMS
        if (lower.startsWith("smsto:") || lower.startsWith("sms:")) {
            return parseSms(raw)
        }

        // 10. Geo
        if (lower.startsWith("geo:")) {
            return parseGeo(raw)
        }

        // 11. Web URL
        if (lower.startsWith("http://") || lower.startsWith("https://") ||
            (lower.startsWith("www.") && !raw.contains(" "))
        ) {
            val normalized = if (lower.startsWith("www.")) "https://$raw" else raw
            val host = runCatching { Uri.parse(normalized).host.orEmpty() }.getOrDefault("")
            return ParsedScanContent.Url(
                raw = raw,
                url = normalized,
                title = host.ifBlank { normalized }
            )
        }

        // 12. 1D Product Barcodes
        if (is1DProductFormat(format)) {
            return ParsedScanContent.ProductBarcode(
                raw = raw,
                code = raw,
                formatLabel = formatDisplayName(format)
            )
        }

        return ParsedScanContent.PlainText(raw)
    }

    private fun parseTotp(raw: String): ParsedScanContent.Totp? {
        return runCatching {
            val uri = Uri.parse(raw)
            if (!uri.scheme.equals("otpauth", ignoreCase = true)) return null
            if (!uri.host.equals("totp", ignoreCase = true)) return null
            val secret = uri.getQueryParameter("secret")?.trim().orEmpty()
            if (secret.isBlank()) return null

            val rawLabel = uri.path?.removePrefix("/")?.let {
                runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
            }.orEmpty()

            val labelParts = rawLabel.split(":", limit = 2)
            val labelIssuer = if (labelParts.size == 2) labelParts[0].trim() else ""
            val account = if (labelParts.size == 2) labelParts[1].trim() else rawLabel.trim()
            val paramIssuer = uri.getQueryParameter("issuer")?.trim().orEmpty()
            val issuer = paramIssuer.ifBlank { labelIssuer }

            val algorithm = uri.getQueryParameter("algorithm")?.uppercase(Locale.ROOT) ?: "SHA1"
            val digits = uri.getQueryParameter("digits")?.toIntOrNull()?.coerceIn(6, 8) ?: 6
            val period = uri.getQueryParameter("period")?.toIntOrNull()?.coerceIn(10, 120) ?: 30

            ParsedScanContent.Totp(
                raw = raw,
                issuer = issuer,
                account = account,
                secret = secret,
                algorithm = algorithm,
                digits = digits,
                period = period
            )
        }.getOrNull()
    }

    private fun parseWifi(raw: String): ParsedScanContent.Wifi? {
        val body = raw.substring(5)
        val fields = splitEscapedSemicolons(body)
        var ssid = ""
        var password = ""
        var security = "WPA"
        var hidden = false

        for (field in fields) {
            if (field.isBlank()) continue
            val colonIdx = field.indexOf(':')
            if (colonIdx <= 0) continue
            val key = field.substring(0, colonIdx).uppercase(Locale.ROOT)
            val value = unescapeWifiValue(field.substring(colonIdx + 1))
            when (key) {
                "S" -> ssid = value
                "P" -> password = value
                "T" -> security = value.ifBlank { "None" }
                "H" -> hidden = value.equals("true", ignoreCase = true)
            }
        }
        if (ssid.isBlank() && password.isBlank()) return null
        return ParsedScanContent.Wifi(
            raw = raw,
            ssid = ssid,
            password = password,
            security = security,
            isHidden = hidden
        )
    }

    private fun splitEscapedSemicolons(input: String): List<String> {
        val parts = mutableListOf<String>()
        val current = StringBuilder()
        var escaped = false
        for (ch in input) {
            if (escaped) {
                current.append('\\').append(ch)
                escaped = false
            } else if (ch == '\\') {
                escaped = true
            } else if (ch == ';') {
                parts.add(current.toString())
                current.clear()
            } else {
                current.append(ch)
            }
        }
        if (current.isNotEmpty()) parts.add(current.toString())
        return parts
    }

    private fun unescapeWifiValue(value: String): String {
        val sb = StringBuilder()
        var escaped = false
        for (ch in value) {
            if (escaped) {
                sb.append(ch)
                escaped = false
            } else if (ch == '\\') {
                escaped = true
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun parseVCard(raw: String): ParsedScanContent.Contact {
        var name = ""
        var phone = ""
        var email = ""
        var org = ""
        var address = ""

        raw.lineSequence().forEach { line ->
            val colon = line.indexOf(':')
            if (colon <= 0) return@forEach
            val key = line.substring(0, colon).uppercase(Locale.ROOT).substringBefore(';')
            val value = line.substring(colon + 1).trim()
            when (key) {
                "FN" -> if (name.isBlank()) name = value
                "N" -> if (name.isBlank()) {
                    name = value.split(';').filter { it.isNotBlank() }.reversed().joinToString(" ")
                }
                "TEL" -> if (phone.isBlank()) phone = value
                "EMAIL" -> if (email.isBlank()) email = value
                "ORG" -> if (org.isBlank()) org = value.replace(";", " ")
                "ADR" -> if (address.isBlank()) {
                    address = value.split(';').filter { it.isNotBlank() }.joinToString(", ")
                }
            }
        }

        return ParsedScanContent.Contact(
            raw = raw,
            name = name,
            phone = phone,
            email = email,
            organization = org,
            address = address
        )
    }

    private fun parseMeCard(raw: String): ParsedScanContent.Contact {
        val body = raw.substring(7)
        val fields = splitEscapedSemicolons(body)
        var name = ""
        var phone = ""
        var email = ""
        var org = ""
        var address = ""

        for (field in fields) {
            val colon = field.indexOf(':')
            if (colon <= 0) continue
            val key = field.substring(0, colon).uppercase(Locale.ROOT)
            val value = unescapeWifiValue(field.substring(colon + 1))
            when (key) {
                "N" -> name = value.replace(",", " ").trim()
                "TEL" -> if (phone.isBlank()) phone = value
                "EMAIL" -> if (email.isBlank()) email = value
                "ORG" -> org = value
                "ADR" -> address = value.replace(",", ", ").trim()
            }
        }

        return ParsedScanContent.Contact(
            raw = raw,
            name = name,
            phone = phone,
            email = email,
            organization = org,
            address = address
        )
    }

    private fun parseCalendar(raw: String): ParsedScanContent.CalendarEvent {
        var summary = ""
        var location = ""
        var start = ""
        var end = ""
        raw.lineSequence().forEach { line ->
            val colon = line.indexOf(':')
            if (colon <= 0) return@forEach
            val key = line.substring(0, colon).uppercase(Locale.ROOT).substringBefore(';')
            val value = line.substring(colon + 1).trim()
            when (key) {
                "SUMMARY" -> summary = value
                "LOCATION" -> location = value
                "DTSTART" -> start = value
                "DTEND" -> end = value
            }
        }
        return ParsedScanContent.CalendarEvent(raw, summary, location, start, end)
    }

    private fun parseWhatsApp(raw: String): ParsedScanContent.WhatsApp {
        val uri = runCatching { Uri.parse(raw) }.getOrNull()
        val target = uri?.getQueryParameter("phone")
            ?: uri?.pathSegments?.firstOrNull()
            ?: ""
        return ParsedScanContent.WhatsApp(raw = raw, target = target, url = raw)
    }

    private fun parseTelegram(raw: String): ParsedScanContent.Telegram {
        val uri = runCatching { Uri.parse(raw) }.getOrNull()
        val handle = uri?.getQueryParameter("domain")
            ?: uri?.pathSegments?.firstOrNull()?.let { "@$it" }
            ?: ""
        return ParsedScanContent.Telegram(raw = raw, handle = handle, url = raw)
    }

    private fun parseEmail(raw: String): ParsedScanContent.Email {
        if (raw.lowercase(Locale.ROOT).startsWith("matmsg:")) {
            val fields = splitEscapedSemicolons(raw.substring(7))
            var to = ""
            var sub = ""
            var body = ""
            for (f in fields) {
                val c = f.indexOf(':')
                if (c <= 0) continue
                when (f.substring(0, c).uppercase(Locale.ROOT)) {
                    "TO" -> to = unescapeWifiValue(f.substring(c + 1))
                    "SUB" -> sub = unescapeWifiValue(f.substring(c + 1))
                    "BODY" -> body = unescapeWifiValue(f.substring(c + 1))
                }
            }
            return ParsedScanContent.Email(raw, to, sub, body)
        }
        val uri = runCatching { Uri.parse(raw) }.getOrNull()
        val address = raw.substringAfter("mailto:", "").substringBefore('?')
        val subject = uri?.getQueryParameter("subject").orEmpty()
        val body = uri?.getQueryParameter("body").orEmpty()
        return ParsedScanContent.Email(raw, address, subject, body)
    }

    private fun parseSms(raw: String): ParsedScanContent.Sms {
        val body = raw.substringAfter(':')
        val parts = body.split(':', limit = 2)
        val number = parts.getOrElse(0) { "" }.substringBefore('?')
        val msg = parts.getOrElse(1) { "" }
        return ParsedScanContent.Sms(raw, number, msg)
    }

    private fun parseGeo(raw: String): ParsedScanContent.Geo {
        val body = raw.substring(4)
        val coords = body.substringBefore('?').split(',')
        val lat = coords.getOrElse(0) { "" }.trim()
        val lon = coords.getOrElse(1) { "" }.trim()
        val query = body.substringAfter("q=", "")
        val label = runCatching { URLDecoder.decode(query, "UTF-8") }.getOrDefault(query)
        return ParsedScanContent.Geo(raw, lat, lon, label)
    }
}
