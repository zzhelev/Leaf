// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.updates

import dev.app.leaf.AppConstants
import dev.app.leaf.common.OS
import dev.app.leaf.common.currentOs
import dev.app.leaf.common.printError
import dev.app.leaf.common.printLog
import dev.app.leaf.domain.services.AppSettingsService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "AppUpdater"

/** How often a download reports its progress: about every half percent. */
private const val PROGRESS_STEPS = 200

/** Where updating Leaf to [update] stands (docs/fork/auto-update.md, step 4). */
sealed interface UpdateProgress {
    val update: Update

    /** The release's manifest is being checked. */
    data class Checking(override val update: Update) : UpdateProgress

    /** The release checks out, and Leaf can install its file of [size] bytes. Nothing is downloaded yet. */
    data class Offered(override val update: Update, val size: Long) : UpdateProgress

    data class Downloading(override val update: Update, val downloaded: Long, val size: Long) : UpdateProgress

    /** The file is checked and made ready to install, as macOS's copy of Leaf.app out of the DMG. */
    data class Preparing(override val update: Update) : UpdateProgress

    /**
     * Installs when Leaf restarts, or, with [atQuit], when Leaf quits. With [installsNow], it installs at once instead,
     * after the user's password, and Leaf then restarts: the Linux `.deb`.
     */
    data class Ready(
        override val update: Update,
        val atQuit: Boolean = false,
        val installsNow: Boolean = false,
        /** Windows asks for permission at the install ([InstallWay.AtRestartAfterPermission]). */
        val asksPermission: Boolean = false,
    ) : UpdateProgress

    /** Installing while Leaf runs, the password prompt included. */
    data class Installing(override val update: Update) : UpdateProgress

    /** Installed while Leaf runs: Leaf runs the new version once it restarts. */
    data class Installed(override val update: Update) : UpdateProgress

    /** Downloaded and checked, but Leaf can't install it here: the user runs [command] in a terminal. */
    data class ByCommand(override val update: Update, val command: String) : UpdateProgress

    /** Leaf can't update itself to this release. [reason] says why, for the user, who installs it from its page. */
    data class ByHand(override val update: Update, val reason: String) : UpdateProgress

    /** The release, or its file, didn't check out, so nothing is installed. [reason] says why, for the user. */
    data class Refused(override val update: Update, val reason: String) : UpdateProgress

    /**
     * The network or this computer failed. [reason] says why, for the user, and [details], when known, what a bug
     * report needs; trying again starts the same step: the check, the download, or [whileInstalling] the install.
     */
    data class Failed(
        override val update: Update,
        val reason: String,
        val whileDownloading: Boolean,
        val details: String? = null,
        val whileInstalling: Boolean = false,
    ) : UpdateProgress
}

/**
 * Updates Leaf from its releases, one step at a time, each started by the user (fork-only, docs/fork/auto-update.md,
 * step 4): [offer] checks a release, [download] downloads and prepares its file, and the update installs when Leaf
 * restarts ([restartNow]) or quits ([installAtQuit]), through [installAtExit], which the app's exit calls. With
 * "Download updates in the background", a release that is found is downloaded too, but still installs only then.
 *
 * One for the whole app: every tab's dialog and bottom bar show [progress].
 */
@Singleton
class AppUpdater(
    private val releases: UpdateReleases,
    private val installer: UpdateInstaller,
    private val latest: Flow<Update?>,
    private val downloadsInBackground: Flow<Boolean>,
    private val currentVersion: String,
    private val scope: CoroutineScope,
) {
    @Inject
    constructor(
        releaseUpdates: ReleaseUpdates,
        macUpdates: MacUpdates,
        linuxUpdates: LinuxUpdates,
        windowsUpdates: WindowsUpdates,
        updatesRepository: UpdatesRepository,
        settings: AppSettingsService,
    ) : this(
        releases = releaseUpdates,
        installer = installerFor(currentOs, macUpdates, linuxUpdates, windowsUpdates),
        latest = updatesRepository.update,
        downloadsInBackground = settings.downloadUpdatesInBackground,
        currentVersion = AppConstants.APP_VERSION,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    )

    /** Null until a release is offered. */
    val progress: StateFlow<UpdateProgress?>
        field = MutableStateFlow<UpdateProgress?>(null)

    /** What the last run's install came to, until dismissed. */
    val outcome: StateFlow<InstallOutcome?>
        field = MutableStateFlow<InstallOutcome?>(null)

    /** A restart the user asked for, which the app turns into a quit (that may ask about unsaved work first). */
    val restartRequests: SharedFlow<Unit>
        field = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    private val lock = Any()

    // Each step that runs has a number, so that a step that was cancelled or replaced changes nothing
    private var step = 0
    private var work: Job? = null
    private var verified: ReleaseVerification.Verified? = null
    private var prepared: PreparedInstall? = null

    @Volatile
    private var isRestartRequested = false

    /** Completes the last run's install and keeps its outcome, then follows the latest release for the setting. */
    fun start() {
        TestUpdates.current?.let {
            printLog(TAG, "A test build: it updates from ${it.address}, and trusts only the key ${it.key.publicKey}")
        }

        try {
            installer.finishAtStart(currentVersion)
            outcome.value = installer.takeOutcome()
        } catch (e: Exception) {
            printError(TAG, "Couldn't finish the last install: $e")
        }

        scope.launch {
            combine(latest, downloadsInBackground) { update, inBackground -> update to inBackground }
                .collect { (update, inBackground) ->
                    if (update != null && inBackground) {
                        offer(update, download = true)
                    }
                }
        }
    }

    /**
     * Checks [update]'s release, unless that is under way or done for it or a newer one. A newer release starts over.
     * With [download], an offered release is downloaded too.
     */
    fun offer(update: Update, download: Boolean = false) = synchronized(lock) {
        val current = progress.value
        // An install under way or done goes on to its restart, and one that failed keeps its download for Try again
        val keepsCurrent = current is UpdateProgress.Installing || current is UpdateProgress.Installed ||
            current != null && current.update.appCode >= update.appCode &&
            (current !is UpdateProgress.Failed || current.whileInstalling)

        if (keepsCurrent) {
            if (download && current is UpdateProgress.Offered) {
                startDownload(current)
            }

            return@synchronized
        }

        startOver(update, download)
    }

    /** Downloads and prepares the offered release. */
    fun download() = synchronized(lock) {
        val current = progress.value as? UpdateProgress.Offered ?: return@synchronized
        startDownload(current)
    }

    /** Stops a download, which goes back to being offered. */
    fun cancelDownload() = synchronized(lock) {
        val current = progress.value as? UpdateProgress.Downloading ?: return@synchronized

        step++
        work?.cancel()
        progress.value = UpdateProgress.Offered(current.update, current.size)
    }

    /** Runs the step that failed again: the check, the download, or the install. */
    fun tryAgain() = synchronized(lock) {
        val current = progress.value as? UpdateProgress.Failed ?: return@synchronized

        if (current.whileInstalling && prepared != null) {
            startInstallNow(current.update)
        } else {
            startOver(current.update, download = current.whileDownloading)
        }
    }

    /** The prepared update installs when Leaf quits, without starting it again. */
    fun installAtQuit() = synchronized(lock) {
        val current = progress.value as? UpdateProgress.Ready ?: return@synchronized
        if (current.installsNow) return@synchronized

        progress.value = current.copy(atQuit = true)
    }

    /**
     * Asks the app to quit, and to install the prepared update then and start the new Leaf. An update that installs
     * while Leaf runs installs first, and asks only once it's installed.
     */
    fun restartNow() = synchronized(lock) {
        when (val current = progress.value) {
            is UpdateProgress.Ready -> if (current.installsNow) startInstallNow(current.update) else requestRestart()
            is UpdateProgress.Installed -> requestRestart()
            else -> Unit
        }
    }

    /** The quit that [restartNow] asked for didn't happen, as the user stayed. */
    fun restartCancelled() {
        isRestartRequested = false
    }

    /**
     * Called as Leaf exits: starts the install of a prepared update when the user asked for it, at a restart or a
     * quit. Returns whether it did.
     */
    fun installAtExit(): Boolean = synchronized(lock) {
        val current = progress.value
        val prepared = prepared ?: return@synchronized false
        val reopen = isRestartRequested
        val starts = when (current) {
            // Installed already, so only a restart starts anything: Leaf again
            is UpdateProgress.Installed -> reopen
            // One that installs now is never asked to restart or to wait for the quit before it's installed
            is UpdateProgress.Ready -> reopen || current.atQuit
            else -> false
        }

        if (!starts || current == null) return@synchronized false

        try {
            installer.startInstall(prepared, from = currentVersion, to = current.update.appVersion, reopen = reopen)
            true
        } catch (e: Exception) {
            printError(TAG, "Couldn't start installing Leaf ${current.update.appVersion}: $e")
            false
        }
    }

    fun dismissOutcome() {
        outcome.value = null
    }

    private fun startOver(update: Update, download: Boolean) {
        val number = ++step
        work?.cancel()
        verified = null
        prepared?.let(installer::discard)
        prepared = null
        progress.value = UpdateProgress.Checking(update)

        work = scope.launch {
            val next = check(update)

            synchronized(lock) {
                if (step != number) return@launch

                progress.value = next

                if (download && next is UpdateProgress.Offered) {
                    startDownload(next)
                }
            }
        }
    }

    private suspend fun check(update: Update): UpdateProgress =
        when (val verification = releases.verify(update)) {
            is ReleaseVerification.Verified -> {
                val why = installer.whyByHand()

                if (why != null) {
                    UpdateProgress.ByHand(update, why)
                } else {
                    synchronized(lock) { verified = verification }
                    UpdateProgress.Offered(update, verification.file.size)
                }
            }

            is ReleaseVerification.ByHand -> UpdateProgress.ByHand(update, byHandReason(verification.reason, update))
            is ReleaseVerification.Refused -> UpdateProgress.Refused(update, verification.reason)
            is ReleaseVerification.Failed ->
                UpdateProgress.Failed(update, verification.reason, whileDownloading = false, verification.details)
        }

    // Holds the lock
    private fun startDownload(offered: UpdateProgress.Offered) {
        val verification = verified ?: return
        val update = offered.update
        val number = ++step

        progress.value = UpdateProgress.Downloading(update, 0, offered.size)

        work = scope.launch {
            var reported = 0L
            val download = releases.download(verification) { downloaded, total ->
                if (isProgressStep(downloaded, reported, total)) {
                    reported = downloaded
                    moveOn(number, UpdateProgress.Downloading(update, downloaded, total))
                }
            }

            val file = when (download) {
                is UpdateDownload.Ready -> download.file
                is UpdateDownload.Refused -> {
                    moveOn(number, UpdateProgress.Refused(update, download.reason))
                    return@launch
                }

                is UpdateDownload.Failed -> {
                    moveOn(number, UpdateProgress.Failed(update, download.reason, whileDownloading = true, download.details))
                    return@launch
                }
            }

            if (!moveOn(number, UpdateProgress.Preparing(update))) return@launch

            val next = when (val preparation = installer.prepare(file, update.appVersion)) {
                is InstallPreparation.Ready -> {
                    synchronized(lock) {
                        if (step == number) {
                            prepared = preparation.prepared
                        } else {
                            installer.discard(preparation.prepared)
                        }
                    }
                    printLog(TAG, "Leaf ${update.appVersion} is ready to install")
                    readyFor(update, preparation.prepared)
                }

                is InstallPreparation.Refused -> UpdateProgress.Refused(update, preparation.reason)
                is InstallPreparation.Failed -> UpdateProgress.Failed(update, preparation.reason, whileDownloading = true)
            }

            moveOn(number, next)
        }
    }

    private fun readyFor(update: Update, prepared: PreparedInstall): UpdateProgress = when (val way = installer.wayOf(prepared)) {
        InstallWay.AtRestart -> UpdateProgress.Ready(update)
        InstallWay.AtRestartAfterPermission -> UpdateProgress.Ready(update, asksPermission = true)
        InstallWay.Now -> UpdateProgress.Ready(update, installsNow = true)
        is InstallWay.ByCommand -> UpdateProgress.ByCommand(update, way.command)
    }

    // Holds the lock
    private fun requestRestart() {
        isRestartRequested = true
        restartRequests.tryEmit(Unit)
    }

    // Holds the lock: installs the prepared update while Leaf runs, then asks for the restart
    private fun startInstallNow(update: Update) {
        val prepared = prepared ?: return
        val number = ++step

        progress.value = UpdateProgress.Installing(update)

        work = scope.launch {
            val next = when (val install = installer.installNow(prepared, update.appVersion)) {
                InstallNow.Installed -> UpdateProgress.Installed(update)
                InstallNow.Dismissed -> UpdateProgress.Ready(update, installsNow = true)
                is InstallNow.ByCommand -> UpdateProgress.ByCommand(update, install.command)
                is InstallNow.Failed ->
                    UpdateProgress.Failed(update, install.reason, whileDownloading = false, install.details, whileInstalling = true)
            }

            synchronized(lock) {
                if (step != number) return@launch

                // The restart is asked for first, so that whoever sees it installed sees the request too
                if (next is UpdateProgress.Installed) {
                    printLog(TAG, "Leaf ${update.appVersion} is installed")
                    requestRestart()
                }

                progress.value = next
            }
        }
    }

    /** Sets [next] while step [number] is still the one that runs. */
    private fun moveOn(number: Int, next: UpdateProgress): Boolean = synchronized(lock) {
        if (step != number) return@synchronized false

        progress.value = next
        true
    }
}

/** Whether a download at [downloaded] bytes shows it: about every half percent, and at the end, not every buffer. */
internal fun isProgressStep(downloaded: Long, reported: Long, total: Long): Boolean =
    downloaded == total || downloaded - reported >= total / PROGRESS_STEPS

/** Why a release that checked out can't update this Leaf, for the user. */
internal fun byHandReason(reason: ByHandReason, update: Update): String = when (reason) {
    ByHandReason.NOT_FOR_THIS_LEAF -> "This copy of Leaf wasn't installed from a release, so it can't update itself."
    ByHandReason.NO_TRUSTED_KEYS -> "This Leaf trusts no signing key, so it can't check an update."
    ByHandReason.NO_MANIFEST -> "Leaf ${update.appVersion} isn't signed, so Leaf can't check it."
    ByHandReason.NEWER_FORMAT -> "Leaf ${update.appVersion} is signed in a way that this Leaf can't read."
    ByHandReason.NO_FILE_FOR_THIS_LEAF -> "Leaf ${update.appVersion} has no update for this system."
}

private fun installerFor(
    os: OS,
    macUpdates: MacUpdates,
    linuxUpdates: LinuxUpdates,
    windowsUpdates: WindowsUpdates,
): UpdateInstaller = when (os) {
    OS.MAC -> MacInstaller(macUpdates, bundle = {
        macBundleOf(System.getProperty("jpackage.app-path"), System.getProperty("java.home"))
    })

    OS.WINDOWS -> WindowsInstaller(
        windowsUpdates,
        kind = windowsInstallKindOf(releaseFileKindOf(runningLeaf())),
        folder = { windowsFolderOf(System.getProperty("jpackage.app-path")) },
    )

    else -> {
        val leaf = runningLeaf()

        // Only the .deb's launcher sets jpackage's properties on Linux
        if (leaf.jpackageVersion != null) {
            LinuxDebInstaller(
                linuxUpdates,
                launcher = { leaf.launcher?.let(::File) },
                architecture = debArchitectureOf(releaseFileKindOf(leaf)),
                currentVersion = AppConstants.APP_VERSION,
            )
        } else {
            LinuxJarInstaller(linuxUpdates, jar = { linuxJarOf(leaf.codeSource) })
        }
    }
}
