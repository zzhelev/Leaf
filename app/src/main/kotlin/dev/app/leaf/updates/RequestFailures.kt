// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.updates

import dev.app.leaf.data.network.HTTP_IDLE_TIMEOUT_SECONDS
import dev.app.leaf.runtimeDescription
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.Url
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.channels.UnresolvedAddressException
import java.util.Locale

private const val CHECK_CONNECTION = "Check your connection, then try again."

/** Ktor's messages end with the request's URL and its timeouts: `[url=https://…, request_timeout=unknown ms]`. */
private val KTOR_REQUEST_DETAILS = Regex("""\s*\[url=[^\]]*]""")

private val URL_IN_TEXT = Regex("""https?://[^\s,;\]\[)("'<>]+""")

/**
 * Why a request to [host] failed, for the user (fork-only): a sentence for an address that can't be found and for
 * timeouts, else the exception's message without the URLs in it. Ktor puts the whole URL in its messages, and a
 * release file's is GitHub's signed download link, over a thousand characters long. The log keeps the exception.
 */
internal fun requestFailureReason(host: String, e: Throwable): String = when {
    // Also what happens offline. The exception has no message.
    e is UnresolvedAddressException || e is UnknownHostException -> "Couldn't find the address of $host."
    e is ConnectTimeoutException || e is SocketTimeoutException && e.isConnectTimeout() ->
        "Couldn't connect to $host. $CHECK_CONNECTION"

    e is SocketTimeoutException -> "$host stopped answering for $HTTP_IDLE_TIMEOUT_SECONDS seconds. $CHECK_CONNECTION"
    e is HttpRequestTimeoutException -> "$host took too long to answer. $CHECK_CONNECTION"
    else -> "Couldn't reach $host: ${readableMessage(e)}."
}

/**
 * OkHttp, which requests through a proxy go on, reports a connection that timed out as the JDK's socket does: "Connect
 * timed out". Ktor's own messages start with "Socket timeout" and name the URL, which may have "connect" in it.
 */
private fun SocketTimeoutException.isConnectTimeout() = message.orEmpty().startsWith("connect", ignoreCase = true)

/** [e]'s message without Ktor's request details, and with any other URL in it cut to its host. */
internal fun readableMessage(e: Throwable): String {
    val message = e.message?.takeIf { it.isNotBlank() } ?: return e::class.simpleName ?: e::class.java.name

    return message
        .replace(KTOR_REQUEST_DETAILS, "")
        .replace(URL_IN_TEXT) { hostOf(it.value) }
        .trim()
        .trimEnd('.')
}

private fun hostOf(url: String): String = try {
    Url(url).host.takeIf { it.isNotEmpty() } ?: url.substringBefore('?')
} catch (e: Exception) {
    url.substringBefore('?')
}

/** A URL's query and fragment: GitHub's download links carry a signature there, which no bug report needs. */
private val URL_QUERY = Regex("""(https?://[^\s?#,;\]\[)("'<>]+)[?#][^\s,;\]\[)("'<>]*""")

/** How many of an exception's causes the details list. */
private const val MAX_CAUSES = 3

/**
 * What a bug report needs about a failed request (fork-only), for the update dialog's Show details: what Leaf runs
 * on, what it was [doing], what else is known ([more]), and [e] with its causes, each URL without its query.
 */
internal fun requestFailureDetails(doing: String, e: Throwable? = null, more: List<String> = emptyList()): String = buildList {
    add(runtimeDescription())
    add(withoutQueries(doing))
    addAll(more.map(::withoutQueries))

    var cause = e
    var depth = 0

    while (cause != null && depth <= MAX_CAUSES) {
        val line = withoutQueries("${cause::class.java.name}: ${cause.message.orEmpty()}").trimEnd(' ', ':')
        add(if (depth == 0) line else "Caused by: $line")
        cause = cause.cause?.takeIf { it !== cause }
        depth++
    }
}.joinToString("\n")

internal fun withoutQueries(text: String): String = text.replace(URL_QUERY) { it.groupValues[1] }

/** "Stopped after 15.0 s, at 41.2 of 183.3 MB": how far a download got, and how long it took. */
internal fun downloadStoppedAt(elapsedNanos: Long, written: Long, size: Long): String =
    "Stopped after %.1f s, at %.1f of %.1f MB".format(Locale.ROOT, elapsedNanos / 1e9, written / 1e6, size / 1e6)
