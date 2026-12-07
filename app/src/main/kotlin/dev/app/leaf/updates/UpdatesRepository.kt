package dev.app.leaf.updates

import dev.app.leaf.AppConstants
import dev.app.leaf.common.printError
import dev.app.leaf.common.printLog
import dev.app.leaf.data.network.ProxiedHttpClients
import dev.app.leaf.data.network.ProxySettings
import dev.app.leaf.data.network.UnusableProxyException
import dev.app.leaf.domain.network.ProxyChoice
import dev.app.leaf.domain.network.UnusableProxyReason
import io.ktor.client.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource

private val updateJson = Json {
    this.ignoreUnknownKeys = true
}

private const val TAG = "UpdatesRepository"

/** How often Leaf checks for a new release, after the check when it starts (fork-only, 2026-12-04). */
internal val UPDATE_CHECK_INTERVAL = 4.hours

/** When a check failed, as when Leaf starts before the network is up, the next one comes sooner (fork-only). */
internal val FAILED_UPDATE_CHECK_RETRY = 30.minutes

@Singleton
class UpdatesRepository(
    private val httpClient: HttpClient,
    private val versionCheckUrl: String,
    private val currentVersionCode: Int,
    private val checkInterval: Duration,
    scope: CoroutineScope,
    // The proxy for the check (fork-only): the user's git config and the environment, read for each check
    private val proxyFor: suspend (url: String) -> ProxyChoice = { ProxyChoice.Direct },
    private val proxiedClients: ProxiedHttpClients = ProxiedHttpClients(),
    private val retryInterval: Duration = checkInterval,
    // The system's clock, which counts the time that the computer sleeps (fork-only, see waitFor)
    private val wallClock: () -> Long = System::currentTimeMillis,
    private val clockLookInterval: Duration = 1.minutes,
) {
    @Inject
    constructor(httpClient: HttpClient, proxySettings: ProxySettings, proxiedClients: ProxiedHttpClients) : this(
        httpClient = httpClient,
        // A test build's server (D9)
        versionCheckUrl = TestUpdates.current?.latestJsonUrl ?: AppConstants.VERSION_CHECK_URL,
        currentVersionCode = AppConstants.APP_VERSION_CODE,
        checkInterval = UPDATE_CHECK_INTERVAL,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        proxyFor = proxySettings::forRequestWithoutRepository,
        proxiedClients = proxiedClients,
        retryInterval = FAILED_UPDATE_CHECK_RETRY,
    )

    private val foundByHand = MutableSharedFlow<Update>(replay = 1)

    /**
     * The latest release when it is newer than this build. One check for the whole app, which every tab shows: it
     * starts when the first tab looks at it, as Leaf starts, and repeats every [checkInterval], or [retryInterval]
     * after a check that failed. An update that [checkNow] finds shows here too. A failed check is logged and keeps
     * the last answer.
     */
    val update: StateFlow<Update?> = merge(
        flow {
            while (true) {
                val check = check()

                if (check is UpdateCheck.Available) {
                    emit(check.update)
                }

                waitFor(if (check is UpdateCheck.Failed) minOf(retryInterval, checkInterval) else checkInterval)
            }
        },
        foundByHand,
    ).stateIn(scope, SharingStarted.Lazily, null)

    /** Checks right away, for the user who asked. A newer release also becomes [update]. */
    suspend fun checkNow(): UpdateCheck {
        val check = check()

        if (check is UpdateCheck.Available) {
            foundByHand.emit(check.update)
        }

        return check
    }

    /**
     * Waits until [interval] has passed on the system's clock or while Leaf ran, whichever comes first. A delay alone
     * may not count the time that the computer sleeps, so a Mac that slept through the night would check hours after
     * it woke up. The system's clock counts that time, but can be set back, which the time that Leaf ran makes up for.
     */
    private suspend fun waitFor(interval: Duration) {
        val ran = TimeSource.Monotonic.markNow()
        val startedAt = wallClock()

        while (true) {
            val left = minOf(interval - ran.elapsedNow(), interval - (wallClock() - startedAt).milliseconds)

            if (left <= Duration.ZERO) {
                return
            }

            delay(minOf(left, clockLookInterval))
        }
    }

    private suspend fun check(): UpdateCheck {
        val latestRelease = try {
            fetchLatestRelease()
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            printError(TAG, "Checking for updates failed: $e" + e.cause?.let { ", caused by $it" }.orEmpty())

            return UpdateCheck.Failed(failureReason(e), requestFailureDetails("Checking $versionCheckUrl", e))
        }

        return if (latestRelease != null && latestRelease.appCode > currentVersionCode) {
            UpdateCheck.Available(latestRelease)
        } else {
            UpdateCheck.UpToDate
        }
    }

    private suspend fun fetchLatestRelease(): Update? {
        printLog(TAG, "Checking for new updates in $versionCheckUrl")

        val client = proxiedClients.clientFor(proxyFor(versionCheckUrl), sslVerify = true) ?: httpClient
        val response = client.get(versionCheckUrl)

        if (!response.status.isSuccess()) {
            throw UnexpectedAnswerException("$versionCheckUrl answered ${response.status}")
        }

        return try {
            updateJson.decodeFromString<Update?>(response.bodyAsText())
        } catch (e: SerializationException) {
            throw UnexpectedAnswerException("$versionCheckUrl didn't answer with a release", e)
        }
    }

    private fun failureReason(e: Exception): String {
        val host = Url(versionCheckUrl).host

        return when (e) {
            is UnexpectedAnswerException -> e.reason
            is UnusableProxyException -> unusableProxyReason(e.proxy)
            else -> requestFailureReason(host, e)
        }
    }
}

/** Why the check couldn't go through [proxy] (fork-only). */
private fun unusableProxyReason(proxy: ProxyChoice.Unusable): String {
    val why = when (proxy.reason) {
        UnusableProxyReason.HTTPS_PROXY -> "Leaf talks to proxies over plain HTTP only"
        UnusableProxyReason.SOCKS_CREDENTIALS -> "Leaf can't send a user name and password to a SOCKS proxy"
        UnusableProxyReason.UNKNOWN_KIND -> "Leaf uses HTTP and SOCKS5 proxies only"
        UnusableProxyReason.UNREADABLE -> return "${proxy.source} doesn't name a proxy that Leaf can read"
    }

    return "Couldn't use the proxy ${proxy.proxy} that ${proxy.source} names: $why"
}

/** The server answered, but not with a release. */
private class UnexpectedAnswerException(val reason: String, cause: Throwable? = null) : Exception(reason, cause)
