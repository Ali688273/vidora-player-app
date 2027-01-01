package com.vidora.player

import android.net.Uri

object VideoUrlValidator {

    fun isValid(
        value: String
    ): Boolean {

        val url =
            value.trim()

        if (
            url.isEmpty() ||
            url.any { it.isWhitespace() }
        ) {
            return false
        }

        // Patterns.WEB_URL rejects valid direct links (IP hosts, ports,
        // userinfo, some query strings); scheme + host is the real test.
        val uri = try {
            Uri.parse(url)
        } catch (_: Exception) {
            return false
        }

        val scheme = uri.scheme?.lowercase()

        if (scheme != "http" && scheme != "https") {
            return false
        }

        return !uri.host.isNullOrBlank()
    }
}
