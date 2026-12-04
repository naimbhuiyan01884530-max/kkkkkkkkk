package com.example.domain.security

import android.net.Uri
import java.util.Locale

enum class LinkRiskLevel {
    SAFE,
    CAUTION,
    WARNING
}

enum class LinkFlagReason {
    INSECURE_HTTP,
    RAW_IP_HOST,
    PUNYCODE_IDN,
    URL_SHORTENER,
    SUSPICIOUS_TLD,
    AUTHORITY_AT_TRICK
}

data class LinkSafetyReport(
    val originalUrl: String,
    val cleanedUrl: String,
    val host: String,
    val riskLevel: LinkRiskLevel,
    val reasons: List<LinkFlagReason>,
    val strippedTrackersCount: Int
)

object LinkSafetyAnalyzer {

    private val shortenerDomains = setOf(
        "bit.ly", "tinyurl.com", "t.co", "cutt.ly", "rb.gy", "is.gd",
        "ow.ly", "shorturl.at", "rebrand.ly", "goo.gl", "buff.ly",
        "tiny.cc", "bl.ink", "s.id", "v.gd", "clck.ru"
    )

    private val highRiskTlds = setOf(
        "zip", "mov", "xyz", "top", "gq", "tk", "ml", "cf", "ga",
        "click", "loan", "work", "cam", "icu", "rest", "cfd"
    )

    private val trackingParams = setOf(
        "fbclid", "gclid", "dclid", "msclkid", "gbraid", "wbraid",
        "igshid", "igsh", "si", "ref", "ref_src", "mc_cid", "mc_eid",
        "yclid", "_hsenc", "_hsmi", "spm", "scm", "oly_anon_id",
        "oly_enc_id", "vero_id", "mkt_tok", "wickedid"
    )

    private val ipv4Regex = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

    fun analyze(rawUrl: String): LinkSafetyReport {
        val parsed = runCatching { Uri.parse(rawUrl) }.getOrNull()
        val scheme = parsed?.scheme?.lowercase(Locale.ROOT).orEmpty()
        val host = parsed?.host?.lowercase(Locale.ROOT).orEmpty()
        val authority = parsed?.encodedAuthority.orEmpty()

        val reasons = mutableListOf<LinkFlagReason>()

        if (scheme == "http") {
            reasons.add(LinkFlagReason.INSECURE_HTTP)
        }
        if (authority.contains("@")) {
            reasons.add(LinkFlagReason.AUTHORITY_AT_TRICK)
        }
        if (host.isNotBlank() && (ipv4Regex.matches(host) || host.contains(":"))) {
            reasons.add(LinkFlagReason.RAW_IP_HOST)
        }
        if (host.contains("xn--")) {
            reasons.add(LinkFlagReason.PUNYCODE_IDN)
        }
        if (host in shortenerDomains || shortenerDomains.any { host.endsWith(".$it") }) {
            reasons.add(LinkFlagReason.URL_SHORTENER)
        }
        val tld = host.substringAfterLast('.', "")
        if (tld in highRiskTlds) {
            reasons.add(LinkFlagReason.SUSPICIOUS_TLD)
        }

        val riskLevel = when {
            reasons.any {
                it == LinkFlagReason.RAW_IP_HOST ||
                    it == LinkFlagReason.PUNYCODE_IDN ||
                    it == LinkFlagReason.AUTHORITY_AT_TRICK
            } -> LinkRiskLevel.WARNING
            reasons.isNotEmpty() -> LinkRiskLevel.CAUTION
            else -> LinkRiskLevel.SAFE
        }

        val (cleanedUrl, strippedCount) = stripTrackingParameters(rawUrl, parsed)

        return LinkSafetyReport(
            originalUrl = rawUrl,
            cleanedUrl = cleanedUrl,
            host = host.ifBlank { rawUrl },
            riskLevel = riskLevel,
            reasons = reasons,
            strippedTrackersCount = strippedCount
        )
    }

    private fun stripTrackingParameters(rawUrl: String, uri: Uri?): Pair<String, Int> {
        if (uri == null || uri.query.isNullOrEmpty()) return rawUrl to 0
        val queryNames = runCatching { uri.queryParameterNames }.getOrNull() ?: return rawUrl to 0
        var removedCount = 0
        val keptParams = mutableListOf<Pair<String, String>>()

        for (name in queryNames) {
            val lower = name.lowercase(Locale.ROOT)
            val isTracker = lower.startsWith("utm_") || lower in trackingParams
            if (isTracker) {
                removedCount++
            } else {
                uri.getQueryParameters(name).forEach { value ->
                    keptParams.add(name to value)
                }
            }
        }

        if (removedCount == 0) return rawUrl to 0

        val builder = uri.buildUpon().clearQuery()
        keptParams.forEach { (k, v) ->
            builder.appendQueryParameter(k, v)
        }
        return builder.build().toString() to removedCount
    }
}
