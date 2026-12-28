package me.mudkip.moememos.util

import me.mudkip.moememos.data.model.Account
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Builds the Authorization header a media player needs to stream [url] from the
 * Memos server. The header is attached only when the URL points at the same
 * origin as the account's host, mirroring the OkHttp interceptor logic, so
 * external links are requested anonymously.
 */
fun mediaAuthHeaders(account: Account?, url: String): Map<String, String> {
    val info = account?.getAccountInfo() ?: return emptyMap()
    val token = info.accessToken
    if (token.isBlank()) {
        return emptyMap()
    }
    val base = info.host.toHttpUrlOrNull() ?: return emptyMap()
    val target = url.toHttpUrlOrNull() ?: return emptyMap()
    if (target.scheme != base.scheme || target.host != base.host || target.port != base.port) {
        return emptyMap()
    }
    return mapOf("Authorization" to "Bearer $token")
}
