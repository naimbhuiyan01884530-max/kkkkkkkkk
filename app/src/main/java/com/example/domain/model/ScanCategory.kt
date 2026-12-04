package com.example.domain.model

enum class ScanCategory {
    URL,
    WIFI,
    CONTACT,
    PHONE,
    SMS,
    EMAIL,
    GEO,
    CALENDAR,
    WHATSAPP,
    TELEGRAM,
    TOTP,
    PRODUCT,
    TEXT
}

sealed interface ParsedScanContent {
    val category: ScanCategory
    val title: String
    val raw: String

    data class Url(
        override val raw: String,
        val url: String,
        override val title: String
    ) : ParsedScanContent {
        override val category = ScanCategory.URL
    }

    data class Wifi(
        override val raw: String,
        val ssid: String,
        val password: String,
        val security: String,
        val isHidden: Boolean
    ) : ParsedScanContent {
        override val category = ScanCategory.WIFI
        override val title: String = ssid.ifBlank { "Wi-Fi" }
    }

    data class Contact(
        override val raw: String,
        val name: String,
        val phone: String,
        val email: String,
        val organization: String,
        val address: String
    ) : ParsedScanContent {
        override val category = ScanCategory.CONTACT
        override val title: String = name.ifBlank { phone.ifBlank { email.ifBlank { "Contact" } } }
    }

    data class Phone(
        override val raw: String,
        val number: String
    ) : ParsedScanContent {
        override val category = ScanCategory.PHONE
        override val title: String = number
    }

    data class Sms(
        override val raw: String,
        val number: String,
        val message: String
    ) : ParsedScanContent {
        override val category = ScanCategory.SMS
        override val title: String = number.ifBlank { "SMS" }
    }

    data class Email(
        override val raw: String,
        val address: String,
        val subject: String,
        val body: String
    ) : ParsedScanContent {
        override val category = ScanCategory.EMAIL
        override val title: String = address.ifBlank { "Email" }
    }

    data class Geo(
        override val raw: String,
        val latitude: String,
        val longitude: String,
        val label: String
    ) : ParsedScanContent {
        override val category = ScanCategory.GEO
        override val title: String = label.ifBlank { "$latitude, $longitude" }
    }

    data class CalendarEvent(
        override val raw: String,
        val summary: String,
        val location: String,
        val start: String,
        val end: String
    ) : ParsedScanContent {
        override val category = ScanCategory.CALENDAR
        override val title: String = summary.ifBlank { "Event" }
    }

    data class WhatsApp(
        override val raw: String,
        val target: String,
        val url: String
    ) : ParsedScanContent {
        override val category = ScanCategory.WHATSAPP
        override val title: String = target.ifBlank { "WhatsApp" }
    }

    data class Telegram(
        override val raw: String,
        val handle: String,
        val url: String
    ) : ParsedScanContent {
        override val category = ScanCategory.TELEGRAM
        override val title: String = handle.ifBlank { "Telegram" }
    }

    data class Totp(
        override val raw: String,
        val issuer: String,
        val account: String,
        val secret: String,
        val algorithm: String,
        val digits: Int,
        val period: Int
    ) : ParsedScanContent {
        override val category = ScanCategory.TOTP
        override val title: String = when {
            issuer.isNotBlank() && account.isNotBlank() -> "$issuer ($account)"
            issuer.isNotBlank() -> issuer
            account.isNotBlank() -> account
            else -> "2FA Authenticator"
        }
    }

    data class ProductBarcode(
        override val raw: String,
        val code: String,
        val formatLabel: String
    ) : ParsedScanContent {
        override val category = ScanCategory.PRODUCT
        override val title: String = code
    }

    data class PlainText(
        override val raw: String
    ) : ParsedScanContent {
        override val category = ScanCategory.TEXT
        override val title: String = raw.lineSequence().firstOrNull()?.take(64) ?: raw
    }
}
