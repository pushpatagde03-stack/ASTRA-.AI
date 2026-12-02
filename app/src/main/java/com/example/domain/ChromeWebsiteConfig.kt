package com.example.domain

data class ChromeWebsiteConfig(
    val siteTitle: String = DEFAULT_SITE_TITLE,
    val siteDescription: String = DEFAULT_SITE_DESCRIPTION,
    val siteUrl: String = "",
    val googleSiteVerification: String = "",
    val apkDownloadUrl: String = ""
) {
    val normalizedSiteUrl: String
        get() = normalizeBaseUrl(siteUrl)

    val verificationToken: String
        get() = extractVerificationToken(googleSiteVerification)

    val normalizedApkUrl: String
        get() = normalizeApkUrl(apkDownloadUrl)

    val displayHost: String
        get() = extractDisplayHost(normalizedSiteUrl)

    companion object {
        const val DEFAULT_SITE_TITLE = "Astra AI by Samyak Ashwin Shende"
        const val DEFAULT_SITE_DESCRIPTION =
            "Astra AI by Samyak Ashwin Shende — AI assistant with live chat, camera Scan & Answer, voice Speech-to-Text, fast image studio, Android APK, and installable Chrome Web App."

        private val metaContentRegex = Regex(
            """content\s*=\s*["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )

        fun extractVerificationToken(rawInput: String): String {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) return ""
            val extracted = if (trimmed.contains("<meta", ignoreCase = true) ||
                trimmed.contains("content=", ignoreCase = true)
            ) {
                metaContentRegex.find(trimmed)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            } else {
                trimmed
            }
            return extracted
                .filter { ch ->
                    ch.isLetterOrDigit() || ch == '-' || ch == '_' || ch == '.'
                }
                .take(128)
        }

        fun normalizeBaseUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) return ""
            val withScheme = when {
                trimmed.startsWith("https://", ignoreCase = true) ->
                    "https://" + trimmed.substring(8)
                trimmed.startsWith("http://", ignoreCase = true) ->
                    "http://" + trimmed.substring(7)
                trimmed.contains("://") -> return ""
                else -> "https://$trimmed"
            }
            val cleaned = withScheme
                .substringBefore('#')
                .substringBefore('?')
                .trimEnd('/')
                .let { url ->
                    if (url.endsWith("/index.html", ignoreCase = true)) {
                        url.dropLast("/index.html".length)
                    } else {
                        url
                    }
                }
                .trimEnd('/')

            val hostPart = cleaned.substringAfter("://").substringBefore('/')
            if (hostPart.isBlank() || !hostPart.contains('.') || hostPart.any { it.isWhitespace() }) {
                return ""
            }
            return cleaned
        }

        fun normalizeApkUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) return ""
            val withScheme = when {
                trimmed.startsWith("https://", ignoreCase = true) ->
                    "https://" + trimmed.substring(8)
                trimmed.startsWith("http://", ignoreCase = true) ->
                    "http://" + trimmed.substring(7)
                trimmed.contains("://") -> return ""
                else -> "https://$trimmed"
            }
            val hostPart = withScheme.substringAfter("://").substringBefore('/')
            if (hostPart.isBlank() || !hostPart.contains('.') || withScheme.any { it.isWhitespace() }) {
                return ""
            }
            return withScheme
        }

        fun extractDisplayHost(normalizedUrl: String): String {
            if (normalizedUrl.isBlank()) return "your-site.netlify.app"
            return normalizedUrl.substringAfter("://").ifBlank { "your-site.netlify.app" }
        }
    }
}
