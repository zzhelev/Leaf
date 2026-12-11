# CLAUDE.md

Fork of an open-source git client (Kotlin, Compose Desktop, JGit; the `upstream` remote has its address) that adds
first-class git worktree support for AI-agent workflows. The fork plan and working rules are in `docs/fork/PLAN.md`.
Read them before starting any work item. Findings about JGit and worktrees are in `docs/fork/architecture-notes.md`.

This file and everything under `docs/fork/` are fork-only. Leaf sends no pull requests upstream; it merges upstream's
changes in (see `docs/fork/PLAN.md`).

## Name

The fork ships as **Leaf**, and its code, build and storage use Leaf's own names.
- **Leaf:** `AppConstants.APP_NAME` and the user-facing strings. Also `projectName` in `app/build.gradle.kts`, which
  produces `Leaf.app`, `Leaf-*.dmg` and `Leaf-linux-*.jar`. Also the macOS bundle ID `io.github.zzhelev.leaf` and
  `leaf.iss`, which has its own AppId. Also `README.md` and `DEVELOPMENT.md`.
- **Code and build:** the Kotlin package `dev.app.leaf` (also the Gradle `group`, so Compose's `Res` package is
  `dev.app.leaf.app.generated.resources`), the root Gradle project `Leaf`, the Rust crate `leaf-rs` (which builds
  `leaf-askpass`) and `LeafException`.
- **Links:** the Welcome page's "Source code" and "Report a bug", the bottom bar's Releases link, `VERSION_CHECK_URL`
  (Leaf's `latest.json` on the `main` branch) and the publishing target in `.github/workflows/release.yml` all
  point at `zzhelev/Leaf`. The release workflow still names upstream's self-hosted runners.
- **Own storage:** every storage name comes from the fork-only `AppStorage` (`common/.../common/storage/`), so Leaf
  never reads or writes the original app's data. On macOS, a packaged Leaf uses:
  - the `java.util.prefs` node `LeafConfig` (tabs, recent repos, pane widths);
  - `~/Library/Application Support/leaf/` (the settings file `user_prefs.json`, the user's styles in `styles/`, and
    `tmp/`);
  - `~/Library/Logs/io.github.zzhelev.leaf/leaf.log`;
  - the per-repository file `<git dir>/leaf` (sign-off, per worktree) and `<common git dir>/leaf` (side panel folder
    state, the worktrees' base branch, and where new worktrees go, shared by the worktrees). They are the same file in
    a repository's main worktree;
  - the per-worktree file `<git dir>/LEAF_COMMIT_DRAFT`, the commit field's draft, and during a rebase
    `<git dir>/rebase-merge/leaf-amend-message-<commit>`, its message for an edit stop (see The plain draft);
  - the per-worktree folder `<git dir>/leaf-discarded/`, what discards threw away, for two weeks (see Undo of a
    discard).

  Dev runs use `LeafDevConfig`, `leaf-dev` and `io.github.zzhelev.leaf-dev` instead (see Build gotchas).
- **Neither the original project nor its author is named in the repository** (since 2026-11-06). The README's License
  section says, in one dated sentence, that Leaf is a modified version of an open-source git client, and which files
  keep its license. That is what section 5a of the GPL v3 asks for: a dated notice of the changes, not the original's
  name. The original added no attribution terms under section 7(b), and its files have no copyright notices to keep.
  The app's About text doesn't name it either (2026-10-09). Everything else says "upstream" (its code and tags, the
  `upstream` remote) or "the original app" (an installed copy), and an issue is "upstream issue 186". `AppStorageTest`
  checks that every storage name has "leaf" in it, rather than looking for the original's name. Swept from the
  repository on 2026-10-20, and from the README and that test on 2026-11-06; the check is under Branches and remotes.
  Old commit messages keep both names, as `main` is published.

## Branches and remotes

- `origin` = Leaf (`zzhelev/Leaf`), `upstream` = the original project (`git remote -v` has the URL).
- `main` is Leaf's integration branch. It tracks `origin/main`, which is the default branch on GitHub. Work items
  branch off `main`. Until 2026-10-05 it was called `fork/main`, and the local `main` mirrored upstream.
- The 2.0 rewrite lives on `upstream/main` (tags `2.0.0-beta01..03`). The other upstream branches are stale. There is
  no local mirror branch: sync by fetching `upstream` and merging `upstream/main` into `main`. `main` is published, so
  never rebase it.
- **Syncing and the package rename:** git follows the rename to `dev/app/leaf` for most files, but not all:
  - A file upstream adds next to existing files comes up as a "file location" conflict, already at the Leaf path.
  - A file upstream adds in a new folder lands under upstream's own package folder (under `com/`) without any
    conflict.
  - A file the fork rewrote comes up as modify/delete, and upstream's change has to be ported by hand.

  After resolving, new files need `dev.app.leaf` packages, and the names of the project and its author must be in no
  path and no file. The check reads both names from the remote, so that the repository doesn't have to spell them:

  ```bash
  url=$(git remote get-url upstream)
  owner=$(basename "$(dirname "$url")" | sed 's/.*://' | tr '[:upper:]' '[:lower:]')
  repo=$(basename "$url" .git | tr '[:upper:]' '[:lower:]')
  git ls-files "*${owner}*" "*${repo}*"          # must print nothing: no folder or file under upstream's names
  git grep -I -i -l -e "$owner" -e "$repo"       # must print nothing: no file has either name
  ```

  Also read what git merged without a conflict in files the fork changed: on 2026-10-16 it merged upstream's fix of
  the Actions list into Leaf's, which gave two actions a second dismiss (see Dialogs). The syncs of 2026-10-07 and
  2026-10-16 are described in `docs/fork/CHANGELOG.md`.
- **Commit identity:** `Zhelyazko Zhelev <zzhelev@gmail.com>`, set in the repo's own `.git/config`. Never commit under
  another identity.
- **Pushing:** `git push origin main`, from a terminal or from Leaf. Since 2026-10-10 the repo's `.git/config` sets
  `core.sshCommand` to `ssh -i /Users/zhelyazko.zhelev/.ssh/id_rsa_zhelyazko -o IdentitiesOnly=yes`, the key on
  zzhelev's GitHub account. Linked worktrees share it. Without it, ssh offers the agent's keys in order, and the first
  one GitHub knows belongs to another account (zhelezen), which can't push. Over HTTPS, the `gh` login (zzhelev, with
  the `workflow` scope that changes to `.github/workflows/` need) works too:

  ```bash
  git -c credential.helper= -c 'credential.helper=!gh auth git-credential' push https://github.com/zzhelev/Leaf.git main
  ```
- **Tags:** Leaf's tags are `leaf-X.Y.Z`. `origin` fetches only `leaf-*` tags. Upstream's tags come from `upstream`
  into `refs/upstream-tags/*` (list them with `git for-each-ref refs/upstream-tags`), so `git push --tags` never sends
  them.

## Releases

- **`/leaf-release [patch | minor | major | X.Y.Z]`** (fork-only, 2026-12-04, `.claude/skills/leaf-release/`) does a
  release from `origin/main`, in a worktree of its own: it checks CI, bumps the version, writes the notes, asks the
  user once for both commit messages and the notes, pushes `main` and the tag, waits for the Release Build, publishes
  the draft once it has every file and the signed manifest, and announces it in `latest.json`. Only the user starts it
  (`disable-model-invocation`). `LeafReleaseSkillScriptsTest` (`release-manifest`) runs its scripts with a stand-in
  for gh. `.gitignore` lets `.claude/skills/` in, as a global gitignore may hide `.claude`.
- **Version:** `projectVersion` and `projectVersionSimplified` in `app/build.gradle.kts`, plus `APP_VERSION` and
  `APP_VERSION_CODE` in `AppConstants.kt`. The code goes up by one per release. The macOS packager needs the first
  number to be 1 or more.
- **The Release Build:** a tag `leaf-X.Y.Z`, which must equal `projectVersion`, starts it. It builds a macOS DMG (Apple
  Silicon, signed ad hoc), a Windows installer and portable ZIP, Linux jars (x86_64 and aarch64), Debian packages
  (amd64 and arm64), and a `.sha256` file for each, attests them (`actions/attest`), and makes a draft release.
  - **Signing** (`docs/fork/auto-update.md`), one of two ways, and Leaf updates itself from either: the user approves
    the `sign` job (the run's "Review deployments", environment `release-signing`), which signs `leaf-update.json`
    with the `LEAF_RELEASE_KEY` secret, and the `attach` job attaches both to the draft. Or the user rejects it and
    runs `release-manifest/sign-release.sh X.Y.Z` on a computer whose key Leaf trusts: it checks the draft's files
    against GitHub's attestations, asks for the key's passphrase and attaches the manifest and its signature.
  - **The keys** (`trusted-release-keys`): `github` (the secret, since 1.11.0), `mac` (the user's Mac,
    `~/.ssh/leaf-release`, which `sign-release.sh` takes by default) and `backup` (kept offline), the last two since
    2026-12-07. A copy of Leaf trusts only its own list, so a release that the Mac signs is signed by `github` too until
    most copies have a release with `mac` in it.
  - **Leaf's side** (`app/.../updates/`): `ReleaseUpdates` checks a release's manifest and downloads its file,
    `MacUpdates` installs a DMG once Leaf has quit, and `AppUpdater` runs them for the update dialog
    (`CheckForUpdatesDialog`) and the bottom bar. `LinuxUpdates` (2026-12-07) installs the Linux jar, renamed over the
    running one once Leaf has quit and started with the same java and options, and the `.deb`, with
    `pkexec apt-get install` while Leaf runs, then a restart; where nothing can ask for the password, the dialog shows
    the `sudo apt install` command to copy. `WindowsUpdates` (2026-12-07) installs the Windows installer and the
    portable ZIP once Leaf has quit, with a Windows PowerShell helper (`resources/updates/install-windows.ps1`): the
    installer runs silently after Windows' administrator prompt, then the helper starts Leaf as the user; the portable
    folder is swapped for the unpacked ZIP. Its tests pass on GitHub's Windows runner (the "Windows updates" workflow),
    and it hasn't run on a real Windows PC yet. A test build
    (`-PleafTestUpdates=<address> -PleafTestReleaseKey=<.pub>`, refused on GitHub Actions) updates from a local server
    and trusts that key alone (`TestUpdates`, D9). Details: `docs/fork/auto-update.md`, sections 12 to 18.
- **`latest.json` on `main`** (`appVersion`, `appCode` = the new `APP_VERSION_CODE`, `downloadUrl` = the release page)
  announces a published release. `UpdatesRepository.update` reads it once for the whole app when Leaf starts, then
  every 4 hours, counting the time that the computer sleeps, and 30 minutes after a check that failed (since
  2026-12-04; every 5 minutes before, which 1.11.4 and older still do). It compares `appCode` only; "Check for updates"
  (the Actions list, the Welcome page, Settings › Updates, macOS's Help menu) reads it at once (`checkNow`). Installed
  copies then show "Update X.Y.Z available" in the bottom bar.
- **Test run without releasing:** Actions → Release Build → Run workflow. It only builds, and keeps the files as
  workflow artifacts for a week.
- `leaf-0.1.0` was published by hand before the workflow existed. It's macOS only, and the app still reported
  2.0-beta03.

## Toolchain (verified on macOS 26.6 arm64, 2026-10-02)

- **JDK 25.** The JVM toolchain is pinned to 25 in `buildSrc` and `app`. `buildSrc` has no toolchain auto-download, so
  Gradle fails with "Cannot find a Java installation ... languageVersion=25" unless `JAVA_HOME` points at a JDK 25.
  On this machine, IntelliJ IDEA's bundled runtime works:
  `export JAVA_HOME="$HOME/Applications/IntelliJ IDEA.app/Contents/jbr/Contents/Home"` (JBR 25.0.4.1).
  The fork's DEVELOPMENT.md says JDK 25; upstream's still says "JDK 17 or higher".
- **Packaging needs a full JDK 25 with jmods.** IntelliJ's bundled JBR has no `jlink` or `jpackage`, so it builds and
  runs the app but can't package it. Tried on 2026-10-05:
  - JBR SDK 25 (`jbrsdk-25.0.4.1-osx-aarch64-*.tar.gz` from the JetBrainsRuntime GitHub releases): works. It has
    jmods and no Homebrew links, and upstream CI uses the JetBrains distribution too. On this machine it is at
    `~/Library/Java/JavaVirtualMachines/jbrsdk-25.0.4.1/Contents/Home`.
  - Homebrew `openjdk@25`: rejected by Compose's `checkRuntime`. Its native libraries link to `/opt/homebrew`
    (harfbuzz, freetype and others), and a packaged app crashes on launch without them (compose-multiplatform#3107).
  - Temurin 25: ships no jmods, so `jlink` can't build an image containing `jdk.jlink`, which
    `includeAllModules = true` asks for.
- **Git LFS.** The 27 fonts in `app/src/main/composeResources/font/` are LFS-tracked. Without `git-lfs` they are
  131-byte pointer files, and every build (dev runs too) ships broken fonts. Install `git-lfs`, then run `git lfs pull`.
  `git lfs ls-files` marks downloaded files with `*` and pointer-only files with `-`.
- Gradle 9.3.1, via the wrapper.
- **Rust 1.99.0.** `rs/rust-toolchain.toml` pins it, with the `minimal` profile (no docs, clippy or rustfmt), and
  rustup installs it automatically the first time cargo runs in `rs/`. `cargo` must be on `PATH` (`~/.cargo/bin`).
  It was `nightly` until 2026-10-15, though nothing needed a nightly feature. Edition 2024 needs 1.85 or newer, so
  this machine's default stable (1.75) can't build it. `rs/Cargo.lock` is tracked, so every build gets the same
  dependencies (since 2026-10-15, none: `leaf-askpass` uses the standard library only).
- git 2.54 (Apple Git) is at `/usr/bin/git`. The app runs it through `GitCli` (see Git operations).

## Commands (verified)

Run everything from the repo root, with `JAVA_HOME` set as above.

```bash
./gradlew build                          # full build + tests; ~5 min (a cold Rust build adds ~2 s)
./gradlew test                           # all tests (:app, :common, :data, :domain, :textmate)
./gradlew :data:test                     # ~25 s when the build is warm
./gradlew :app:run                       # launch the app
./gradlew :app:run --args="/path/to/repo"  # launch and open a repo/dir in a new tab (App.getDirToOpen)
```

Packaging, verified on 2026-10-05 for arm64 only, with a JBR SDK 25 as `JAVA_HOME` (see Toolchain):

```bash
./gradlew :app:createDistributable  # .app in app/build/compose/binaries/main/app/
./gradlew :app:packageDmg           # .dmg in app/build/compose/binaries/main/dmg/
./gradlew :app:installMacApp        # builds Leaf.app and installs it into /Applications
```

- `installMacApp` (macOS only) builds `Leaf.app` and replaces `/Applications/Leaf.app`; `-PinstallDir=<dir>` installs
  elsewhere.
  - If Leaf is running from there, it waits up to 5 s, then stops. It only counts processes whose command line starts
    with the app's executable.
  - It removes the old copy before copying with `ditto`. `ditto` merges into an existing bundle, and jar names change
    between builds, so leftover jars would break the code signature.
  - Then it unregisters the LaunchServices records of Leaf copies that no longer exist (found with
    `lsregister -dump Bundle`), and registers the installed copy again. macOS registers every copy it sees, such as
    the temporary one in `packageDmg`'s `dmg-workdir`. With such records left over, the Dock showed the generic "exec"
    icon for the running app (2026-10-08). If it happens anyway, run `killall Dock` and reopen Leaf. Failures here
    only warn.
- `gradle.properties` sets `compose.desktop.mac.sign=false`, so jpackage signs ad hoc, with the hardened runtime and
  the JIT and library-validation entitlements the JVM needs. That build runs on the machine that built it. Sharing it
  needs a Developer ID and notarization: set `SIGNING_IDENTITY` and the `NOTARIZATION_*` env vars, and pass
  `-Pcompose.desktop.mac.sign=true`.
- The app is `Leaf.app` with bundle ID `io.github.zzhelev.leaf`, so it installs alongside the original app. It has its
  own storage (see Name), so it doesn't touch the original app's tabs, settings or logs.
- The packaged skiko jar still contains `libskiko-macos-x64.dylib`, because skiko's macos-arm64 runtime jar ships both
  architectures. Only the extracted arm64 library is loaded.
- The app starts with `--enable-native-access=ALL-UNNAMED` (`compose.desktop.application.jvmArgs`), and the Linux fat
  jar's manifest sets `Enable-Native-Access: ALL-UNNAMED`. Without them, JDK 25 warns when skiko, Compose's renderer,
  loads its native library, and a later JDK will refuse. Leaf has no native library of its own since 2026-10-15, and
  no JNA.
- **Settings are JSON, not protobuf.** DataStore Preferences' own file format goes through its bundled protobuf,
  which calls `sun.misc.Unsafe`, and JDK 25 warns about it. DataStore 1.2.1 and 1.3.0-alpha11 both do. So
  `DatastoreModule` stores the settings with the fork-only `JsonPreferencesSerializer`.
  `ProtobufPreferencesMigration` moves an old `user_prefs.preferences_pb` over once, then renames it to
  `.migrated`; the warning shows only on that launch. `RemovedSettingsMigration` runs after it and deletes the keys
  of removed settings (`REMOVED_SETTINGS`).
- **Linux `.deb`:** `./gradlew :app:packageDeb` builds it on Linux only, and needs `fakeroot` and `dpkg-deb`. It
  installs Leaf to `/opt/leaf` with an entry in the applications menu.
  - The release workflow builds it natively on Ubuntu 22.04 for each CPU: jpackage can't cross-build, the package
    depends on the build system's library package names, and `leaf-askpass` needs its glibc or newer. So it
    installs on Debian 12, Ubuntu 22.04 and newer.
  - jpackage lists only the libraries it finds installed as dependencies. skiko's arm64 library needs `libEGL.so.1`,
    so the workflow installs `libegl1` before packaging and checks that the arm64 package depends on it.
  - `packageDeb` repacks jpackage's `.deb` with `dpkg-deb`. The menu entry `leaf-Leaf.desktop` becomes a file in
    `/usr/share/applications`, and the install scripts lose their `xdg-desktop-menu` calls. Those need
    `/etc/xdg/menus`, which only desktop environments provide, so the package failed to install on WSL or a minimal
    system.
  - The repack also drops the hash Compose adds to each jar name (keeping 8 characters where two would clash) and
    rewrites `Leaf.cfg`. jpackage's Linux launcher reads its launch data from a pipe with one `read()` (JDK-8380085,
    fixed in JDK 27), and segfaults when that data doesn't fit a throttled 8 KB pipe, which Linux hands out once a user
    has about 1,024 pipes open. The build fails if the classpath passes 7 KB. Drop this once JBR has the fix.

Packaging config lives in `app/build.gradle.kts` (`compose.desktop.nativeDistributions`). Do not touch it without
asking.

### Build gotchas

- **The Gradle daemon's memory (fork-only, 2026-10-26):** `gradle.properties` sets
  `org.gradle.jvmargs=-Xmx2g -XX:MaxMetaspaceSize=1g`. KSP runs inside the daemon and leaves classes behind on each
  build, so Gradle's defaults (512 MB of heap, 384 MB of Metaspace) ran out after a few builds: `:domain:kspKotlin`
  failed with `OutOfMemoryError: Metaspace`, or the build hung. A daemon that runs out stops itself after its build.
- **Rust tasks (fork-only, `app/build.gradle.kts`, group `rust`):**
  - `cargoBuild` runs `cargo build --release` in `rs/` (`cross build --target=…` with `-PuseCross=true` on Linux), and
    `copyRustBuild` copies `leaf-askpass` into the app's resources. `processResources` depends on it, so every app
    build, run or package does, and so does `:data:test`, whose tests run `leaf-askpass`. `rustTasks` runs both.
  - They declare their inputs (the `.rs` files, `Cargo.toml`, `Cargo.lock` and `rust-toolchain.toml`, plus the release
    and target options) and their outputs, so Gradle skips them while those don't change. A cargo failure fails the
    build. `:domain` builds without cargo.
  - Until 2026-10-15, cargo ran in `rustTasks`'s configuration block whenever the task was in the graph, three times
    per build, and a failure only printed `Code is N`.
  - Leftovers of the Rust file watcher in older checkouts, both gitignored, go by themselves: `:domain`'s
    `removeRustBindings` deletes `domain/src/main/kotlin/dev/app/leaf/autogenerated/` (uniffi's bindings, which no
    longer compile) before compiling, and `copyRustBuild` deletes `libleaf_rs.*` from the app's resources.
- Generated, gitignored outputs:
  - `app/src/main/resources/leaf-askpass` (`.exe` on Windows), which `copyRustBuild` copies there
  - `rs/target/`
- **Dev runs have their own storage.** `AppStorage` counts a run as packaged in two cases:
  - the `jpackage.app-version` system property is set, which only jpackage's launcher does (the macOS and Windows apps
    and the Linux `.deb`);
  - `AppStorage` was loaded from a jar whose manifest has `Leaf-Packaged: true`. Only the Linux fat jar
    (`fatJarLinux`) does, since `java -jar` sets no jpackage property.

  Anything else is a dev run. So `./gradlew :app:run` and IDE runs, which load module jars or class folders, use the
  prefs node `LeafDevConfig`, `~/Library/Application Support/leaf-dev/` and
  `~/Library/Logs/io.github.zzhelev.leaf-dev/leaf.log`. They can't touch the installed `/Applications/Leaf.app` or
  an installed copy of the original app on this machine.
  - Prefs nodes live in `~/Library/Preferences/com.apple.java.util.prefs.plist` on macOS. They cannot be redirected:
    `FileSystemPreferencesFactory` is unavailable on macOS, and `-Duser.home` does not affect them.
  - Passing `-Duser.home` to `:app:run` through an init script did not take effect; the Compose plugin sets the run
    task's JVM args.

## Module map

- `app`: Compose Desktop UI and entry point (`main.kt`, `App.kt`).
  - Also holds the view models (`viewmodels/`, `repositoryopen/RepositoryOpenViewModel.kt`), Dagger components and
    modules (`di/`), dialogs, theme, keybindings, terminal launchers, LFS glue and the update checker.
  - Its build script builds `leaf-askpass` with cargo, and holds the packaging config.
- `common`: tiny shared utilities: the `@TabScope` annotation, logging (`printLog`/`printError(TAG, ...)`), OS
  detection, `combine` overloads up to 30 flows (`flows/FlowExtensions.kt`), and Closeable helpers. Also the fork-only
  `storage/AppStorage.kt` with every storage name (see Name).
- `domain`: use cases, git-action interfaces, models, the error types (`Either`, `AppError`), repository interfaces
  (tab/app state, settings), `UseCaseExecutor`, `TabCoroutineScope`, `ShellManager` and credentials.
  - Not pure: it depends on JGit and Compose, and many interfaces still leak JGit types.
- `data`: JGit implementations of the git actions (`data/git/**`), the JGit instance cache (`data/git/JGit.kt`), the
  file watcher (`data/git/FileChangesWatcher.kt`), in-memory tab repositories, DataStore-backed settings, and
  JGit→domain mappers.
  - The fork-only `network/HttpClients.kt` builds the Ktor clients for LFS and the update check. They check TLS
    certificates against the JVM's trust store. An LFS request skips the check only when `http.sslVerify` is false
    for its URL (`Config.isSslVerify`, through JGit's `HttpConfig`), as git-lfs does. A request through a proxy goes
    on OkHttp (`ProxiedHttpClients`), the others on CIO (see Leaf's own requests through a proxy, under Remote
    operations).
  - A request has no time limit as a whole, and stops after 30 s without a byte (`HTTP_IDLE_TIMEOUT_SECONDS`). CIO
    stops any request 15 s after it starts, body included, unless the client has Ktor's `HttpTimeout` plugin: until
    2026-12-04 no update download of the 183 MB DMG finished on a slower connection (`docs/fork/auto-update.md`, 15).
- `ui`: empty placeholder module (only `build.gradle.kts`).
- `textmate` (fork-only, 2026-10-23): the engine that colours code (see Syntax highlighting), a copy of
  kotlin-textmate's (MIT, a Kotlin port of vscode-textmate) in its own package `dev.textmate`, on Joni and jcodings.
  Only `data`'s `TextMateHighlighter` uses it. `textmate/README.md` says what Leaf changed in the copy, each a commit of
  its own, which differences from VS Code remain, and how to take a later fix from kotlin-textmate.
- `release-manifest` (fork-only, 2026-11-22, `docs/fork/auto-update.md`): what Leaf knows about a release it can
  update from: the manifest of its files' hashes (`ReleaseManifest`), the keys that may sign it (`TRUSTED_RELEASE_KEYS`,
  read from the resource file `trusted-release-keys`, and `REQUIRED_SIGNATURES`), and the check of their SSHSIG
  signatures with the JDK's Ed25519 (`verifySshSignature`, `checkReleaseSignatures`). kotlinx.serialization only.
  Next to it, three POSIX shell scripts: `sign-manifest.sh` writes and signs the manifest, with the shell's tools and
  ssh-keygen only, and checks the signature against the same keys file; `attach-manifest.sh` attaches it through `gh`;
  `sign-release.sh` signs on a computer with both. `SignManifestScriptTest` and `SignReleaseScriptTest` run them, the
  second through a stand-in for `gh`.
- `rs`: the binary `leaf-askpass` (`rs/leaf-askpass.rs`, standard library only), the askpass program, credential
  helper and LFS filter of the git commands Leaf runs (see Remote operations). It ships in the app's jar, and
  `AskpassHelper` extracts it to `<app data>/tmp/askpass-<hash>/` the first time it's needed.
  - No library: the file watcher, the cdylib's last export, moved to the JDK's `WatchService` on 2026-10-15 (see
    Refresh), and uniffi, its bindings and JNA went with it.
  - No SSH: OpenSSH's programs do all of it, run by git, by the built-in LFS client and by `SshProgramSigner` (see
    Remote operations, and Commit and tag signing). libssh-rs, with its vendored libssh and OpenSSL, was removed on
    2026-10-09 (stage 5 of `docs/fork/remote-operations.md`).
- `buildSrc`: convention plugin `buildsrc.convention.kotlin-jvm`. It sets toolchain 25, `-Xexplicit-backing-fields`,
  `-Xcontext-parameters` and the JUnit platform.

## Git operations

**Flow for one operation.** UI lambda → `RepositoryOpenViewModel` method → `XUseCase` → `IXGitAction` (domain) →
`XGitAction` (data) → JGit.

**Adding an operation:**
1. Interface `domain/.../interfaces/IXGitAction.kt`, with a single
   `suspend operator fun invoke(repositoryPath: String, ...): Either<T, GitError>`.
2. Implementation `data/.../git/<area>/XGitAction.kt`: `@Inject constructor(private val jgit: JGit)`, body
   `jgit.provide(repositoryPath) { git -> ... }`.
3. Binding in `app/.../di/modules/TabScopeGitActionsModule.kt` (`@Binds @TabScope`).
4. Use case `domain/.../usecases/XUseCase.kt`.

**`JGit.provide`** (`data/git/JGit.kt`):
- The class is a `@Singleton` cache from path to `Git`. `JGit.open` opens repositories with Leaf's own JGit `FS`:
  `WindowsFs` on Windows (hooks through Git Bash), and the fork-only `PosixFs` on macOS and Linux (see Login shell
  environment). `provide` and `provideOptional` share the cache, so both go through `open`.
- **HEAD reflog of a linked worktree (fork-only `LinkedWorktreeLogs`):** JGit 7.7 writes it into the main worktree's
  `logs/HEAD` (`docs/fork/architecture-notes.md` §6), because `RefDirectory.logFor` resolves HEAD against the common
  git dir's `logs`. For a git dir with a `commondir` file, `JGit.open` gives both file systems a `LinkedWorktreeLogs`,
  and their `resolve` answers `(<common git dir>, "logs")` with `<git dir>/logs`, which is where JGit already reads
  HEAD's log. Branch logs (`logs/refs/`) stay shared. Another `FS` needs the same. Drop it once a JGit release fixes
  `logFor` (eclipse-jgit/jgit#306): `LinkedWorktreeLogsTest` fails if JGit stops taking that folder from `FS.resolve`.
  - Such a file system belongs to its repository. Another worktree opened with a tab's `repository.fs`, as
    `RenameBranchGitAction.moveHead` does, would log its HEAD in the tab's reflog. `moveHead` writes no reflog entry.
- **The files that `includeIf` names, under JGit's config (fork-only `IncludedConfigRepository`,
  `config/IncludedConfig.kt`):** JGit's parser expands only `[include]`, so what a file that `includeIf` names sets (a
  work identity for `~/work/`, signing, `core.hooksPath`, `core.autocrlf`, …) never reached JGit (upstream issue 186).
  `JGit.open` opens an `IncludedConfigRepository`, whose config is the repository's own file on a layer of what only
  git reads, on the user's config. JGit's own commits (pull's merge and rebase, merge, cherry-pick, revert and rebase
  when git can't run them), its reflog entries, its stashes and its other settings then
  see what git sees.
  - `GitIncludedConfig` runs `git --git-dir=<git dir> config --list -z --show-origin --show-scope` and keeps the
    entries of the files reached through `includeIf` (`includedConfig`). git lists an included file's entries right
    after the include, so the next entry from the file that the path names (`~/` in git's HOME, a relative path next
    to the including file, both as git prints them, without resolving links) starts them. A key that the user's or the system's
    config sets again after such a file also gets those later values, as git takes the last one.
  - `provide`, `provideOptional` and `provideOnce` read it again (one at a time, `includedConfigLock`) when a file
    that it depends on changed (JGit's `FileSnapshot`): every file git read, every include's target even when missing,
    the repository's HEAD (`onbranch:`), its config and `config.worktree`, and the user's `~/.gitconfig` and XDG
    config. Otherwise they only check those files.
  - JGit's `FileRepository` puts its config on the user's config in its constructor, and reads it there, before a
    subclass is set up: `getConfig()` returns JGit's own until the subclass's exists. After that, JGit uses its
    private config only to load it and to convert the ref storage, which Leaf never does; the object database keeps
    it for pack settings.
  - Saving the repository's config writes only the repository's own entries. Without a usable git, the layer is
    empty, and a repository that no `includeIf` applies to reads as before.
  - A key that the repository's own config sets stays the repository's in JGit, even where that file has an
    `includeIf` after it, which git reads later. JGit reads no `author.*` and `committer.*`, so its merges and reverts
    take `user.*` for both.
  - Repositories that Leaf opens elsewhere (`SubmoduleWalk`, `RenameBranchGitAction.moveHead`,
    `OpenRepositoryGitAction`'s checks) are plain JGit repositories.
  - Between the repository's own file and that layer, an in-memory layer holds what Leaf decides for JGit:
    `refreshIncludedConfig` turns JGit's built-in LFS filters on there unless git-lfs is set up (`useBuiltinLfs`, see
    One LFS store under Remote operations).
  - Both run git, and a caller cancelled meanwhile gets its cancellation: `refreshIncludedConfig` rethrows it, and
    logs only real failures. Until 2026-11-06 it logged "StandaloneCoroutine was cancelled" as an error, and `provide`
    went on to run the caller's block (`CancelledRefreshTest`).
  - Tests: `IncludedConfigTest` checks the entries against git's own list, `IncludedConfigRepositoryTest` JGit's
    merge, revert, cherry-pick, rebase and pull, a snapshot stash, a signed merge, a hook and the
    reflog against git.
- **Hooks are where git finds them (fork-only `GitHooksDirectory`):** `PosixFs` and `WindowsFs` override `findHook`,
  which runs `git --git-dir=<git dir> rev-parse --path-format=absolute --git-path hooks` in the working tree (the git
  dir when bare). That's git's answer: `core.hooksPath` from a file that `includeIf` names (upstream issue 186), `~/`
  expanded, a relative path from the working tree's root, and the common git dir's `hooks` in a linked worktree. JGit
  took `core.hooksPath` from its own config, as a plain path. A hook that is missing, or not executable where the file
  system can tell, is skipped (`hookIn`), as JGit and git skip it. Without a usable git, JGit's own `findHook` looks.
  - git runs once per hook that JGit looks for, three times per commit (pre-commit, commit-msg, post-commit), about
    13 ms each. `JGit` gets the lookup injected and gives it to `PosixFs`; Dagger gives `WindowsFs` its own.
  - Tests: `GitHooksDirectoryTest` compares each case with `git commit` running the same hooks; `WindowsFsTest`.
- `WindowsFs` runs hooks with Git for Windows' `bin\bash.exe` (`GitBash`, which also quotes arguments for MSYS2),
  with JGit's folder and `GIT_*` variables. It must return `ProcessResult(exitCode, OK)`: JGit takes
  `ProcessResult(OK)` alone (exit code -1) as a failed hook. The install is `findGitForWindows`'s: the first one on
  PATH, or in the default folders, with Git Bash.
- JGit passes commit-msg an empty path when the git dir is outside the working tree (linked worktrees, submodules):
  `CommitMsgHook` uses `Repository.stripWorkDir`. `PosixFs` and `WindowsFs` both override `runHookIfPresent` to pass
  the absolute path of `<git dir>/COMMIT_EDITMSG` instead (`hookArguments`), as the git CLI does. Another `FS` that
  runs hooks needs the same.
- Exceptions inside `provide` become `GenericError` (or come from an `errorHandle` mapper). `GpgSigningException`,
  `SshSigningException` and `SshNeedsGitException` are looked for in the cause chain first, as JGit wraps them, then
  (fork-only) an index that JGit can't read (`UnsupportedIndexError`) and a missing object (`MissingObjectError`): see
  Index formats that JGit can't read, and Partial clones.
- Closing a tab, or replacing it ("Open another repository"), closes and drops the cached `Git` of every repository
  that no remaining tab has open (`CleanRepositoriesResourcesUseCase` → `GitProviderService` → `JGit.cleanupExcept`). The keys to keep are the git
  dirs from `RepositorySelectionState.Open.path`, never `<working tree>/.git`: linked worktrees and submodules have no
  such folder. The cache is a `ConcurrentHashMap`, because tabs add to it while another tab closes.
- `provide` does not switch dispatchers. Many actions call `withContext(Dispatchers.IO)` themselves.
- JGit auto-gc is turned off by `NoAutoGcSystemReader` (`data/git/`), which `main.kt` installs before Dagger is
  created. JGit's gc is not worktree-aware. Never run JGit gc; leave it to the git CLI.
- **Config values that JGit lacks (fork-only `GitCompatibleConfigGetter`, `data/git/`):** JGit's enums have no
  `merge.conflictStyle=zdiff3`, and no `diff.algorithm` of `patience`, `minimal` or `default`, and its `getEnum` throws
  "Invalid value" for them. It reads both keys in every merge (`ResolveMerger`, `MergeConfig`) and `diff.algorithm` in
  every diff (`DiffFormatter`), before any setter on a command applies.
  - `main.kt` installs the getter with `Config.setTypedConfigGetter` (`readGitOnlyConfigValues`), which every
    `Config.getEnum` goes through. It reads `zdiff3` as `diff3`, `default` and `minimal` as `myers`, and `patience` as
    `histogram`, as git means them (git's merges use `diff.algorithm` too). Other values go to JGit's reader, so
    values that git refuses still fail. It writes no config.
  - Tests that run JGit's merges or diffs with these values call `readGitOnlyConfigValues()` and put JGit's reader
    back with `Config.setTypedConfigGetter(null)`.
  - JGit's diff3 leaves out as many lines of a conflict's base as it leaves out of the sides, where git's zdiff3 shows
    them all.

**`repositoryPath` is the git dir** (for example `/repo/.git`), not the working tree. It comes from
`OpenRepositoryGitAction`. Get the working tree with `GetWorktreeUseCase` / `IGetWorktreePathGitAction`. In existing
code, "worktree" means the working directory, not linked worktrees.

**Use cases:**
- Mutations are a non-suspend `operator fun invoke` that calls
  `useCaseExecutor.executeLaunch(TaskType.X, dataToRefresh = arrayOf(DataToRefresh...)) { repositoryPath -> ... }`.
  This fires and forgets, shows the blocking `ProcessingScreen`, records the completed or failed task, and refreshes
  on success.
- A use case that runs inside another task's block calls a suspend function, never another mutation's `invoke`: that
  starts a task of its own, which the running task doesn't wait for, and whose end clears `currentTask` (the
  processing screen) while the first still runs. Fork-only: `DoCommitUseCase.commit` is the amend that continuing a
  rebase makes; it used to be a `DoCommit` task that raced `git rebase --continue`, and a failed amend was ignored.
- A completed task's toast says `successTitle()` ("Merge completed"). Fork-only: a task that ran but stopped at
  conflicts passes `stoppedAtConflicts` to `executeLaunch`, which tells it from the result (merge, rebase and pull
  give `true`, and continuing or skipping a rebase that stopped again at a later commit's conflicts). It's recorded
  as `CompletedTask.Success(stoppedAtConflicts = true)` (`addCompletedTaskWithConflicts`), and its toast warns with
  `conflictsTitle()` ("Merge stopped at conflicts, fix them to continue").
  - Fork-only: a toast stays as long as its text takes to read (`notificationDuration`: 2 s plus 60 ms a character,
    4 to 12 s, and at least 6 s for a warning or an error), and while the pointer is over it. Upstream's went after
    2 s, before a longer message could be read.
  - Fork-only (2026-11-10): the tasks whose toast or error dialog the tab has shown are kept while the tab still has
    them (`shownTasksAfter`, `viewmodels/ShownTasks.kt`). Upstream kept the last 50 shown apart from the last 50
    completed, and a task is marked when its toast goes, not in the order they complete, so once a tab had had 50
    tasks old toasts came back one after another. Test: `ShownTasksTest`.
  - Fork-only: a task that succeeded but left the user's set-aside changes in the stash list also shows a dialog,
    `AutostashNoticeDialog` (see Changes that git sets aside).
  - The toast is gone after a few seconds, so `OperationInProgressBanner` (fork-only, `ui/status/`) shows an amber strip under
    the toolbar while the repository is in the middle of a merge, rebase, cherry-pick or revert, with the files that
    still have conflicts and an Abort button right after the text (the text is only as wide as it needs, so the
    button doesn't drift to the far right of a wide window). It follows `StatusState` (`operationInProgress`), not the task, so it
    shows for conflicts from a terminal or an agent too, and stays until the operation is finished or aborted. Its
    Abort and the status pane's go through
    `abortOperationInProgress`, which asks first (`ConfirmableAction.AbortOperation`).
- Queries are `suspend` and use `useCaseExecutor.execute`. So do mutations whose dialog shows the result, such as
  rename branch and delete branch or tag: `execute` records no task, so they get no ProcessingScreen, toast or
  `ErrorDialog`.
- See `domain/.../UseCaseExecutor.kt`.

**Errors:**
- A custom `Either` (`domain/errors/Either.kt`, with `either {}`, `bind()`, `mapErr`) plus the sealed
  `AppError`/`GitError` hierarchy (`domain/errors/AppError.kt`).
- User-facing text: `app/.../ui/Errors.kt`. Dialogs show `getStyledErrorText` (fork-only), which sets the folders and
  commands an error names (`monospaceParts`) in the monospace font. Messages put such a folder on a line of its own,
  between blank lines.
  The text of `ErrorDialog` and of `DialogWarning`, the red box in dialogs, can be selected and copied.
- HIGH-severity failures open `ErrorDialog`; others become toasts.
- JGit reports some failures in a command's result rather than by throwing, so check it (fork-only fixes):
  - A cherry-pick's `FAILED` (local changes in the way) and `CONFLICTING` are errors, as a revert's are.
    `CherryPickCommitUseCase` refreshes after an error too (`refreshEvenIfFailed`), as conflicts are left to resolve.
  - A rebase's `CONFLICTS` means local files stopped the checkout and `FAILED` that they stopped a commit. JGit puts
    the branch back in both, so they throw (`RebaseWouldOverwriteException`, `rebaseHasStopped`), as does `ABORTED`.
    Merge conflicts are `STOPPED`.

**Concurrency:**
- There is no mutex around git operations. Foreground tasks only block UI input. A tab's refreshes take turns (see
  Refresh).
- There is no `CoroutineExceptionHandler`. An exception that escapes as a throw, rather than as `Either.Err`, kills
  its coroutine silently, with only a stack trace in the log (see Logging, under Conventions). Return errors from git
  actions; don't throw them. Opening a linked worktree used to hit this.
- `UseCaseExecutor` turns a throw inside its block into `GenericError`, and logs it (fork-only): callers that ignore
  the result, such as refreshes, used to drop it without a trace.

**Git CLI (fork-only, `data/git/cli/`, `domain/gitcli/`):** use it for anything JGit can't do, starting with linked
worktrees.
- Call `GitCli.run(workingDirectory, args, timeout)`. It returns `Either<String /* stdout */, GitCliError>`.
- `GitCli` locates the binary through `GitExecutableLocator` (the configured path from settings, or auto-detection,
  cached). It adds the login shell's variables, then its own non-interactive, `LC_ALL=C` environment on top.
- Use porcelain or `-z` output and parse it in the data layer.
- Never shell out to git through `ShellManager`.
- `GitCli.execute` returns the output whatever the exit code (`GitCliOutput`), takes extra variables and stdin
  (`input`), and streams stderr to a callback. `run` is built on it.

**Hunk and line actions (fork-only, `data/git/workspace/HunkPatch.kt`, `ApplyHunkGitAction.kt`):** staging,
unstaging and discarding a hunk or a line apply a patch with `git apply`, as `git add -p`, `git reset -p` and
`git checkout -p` do: `--cached` to stage, `--cached -R` to unstage, `-R` to discard from the working tree. The six
upstream actions (`StageHunkGitAction`, `DiscardUnstagedHunkLineGitAction`, …) only pick the action and the lines.
- `hunkPatch` takes each line's bytes from `Hunk.oldText` and `Hunk.newText`, the `RawText`s that the diff compared,
  which `FormatHunksGitAction` puts in every hunk. Never build a patch from `Line.text`: JGit decodes each line as
  UTF-8, or byte for byte when it isn't valid UTF-8, so the bytes can't be told back. The patch keeps each line's
  ending (`\r\n` stays) and `\ No newline at end of file`.
- A line is selected as `git add -p`'s hunk editing does: applied forward, an unselected removed line becomes context
  and an unselected added line is left out; reversed, the other way round. Lines are matched by type and numbers
  (`isSameLine`), as the split view passes copies.
- A line without a line ending has to stay last in its version of the file, which a selection can break
  (`withLastLinesKeptLast`): such a context line moves after the lines that follow it, and a selected line that then
  has a line after it gets a line ending (with `\r` in a CRLF file). Staging the line added after a last line without
  one puts it before that line, as the index can't give that line an ending without staging that change too.
- Context comes from the side that the patch applies to. git refuses the patch when that side no longer has the lines
  that the diff showed, and writes nothing. Its messages (`patch does not apply`, `does not exist in index`, …) become
  `StaleHunkError`, which says the file changed after the diff was shown. The six use cases refresh even then
  (`refreshEvenIfFailed`), so the diff shows the file as it is. Lines added or removed elsewhere in the file don't stop
  the patch: git finds the hunk at its new place, looking from the header's start, nearest first. Both sides of the
  header start where the hunk is in the side that the patch applies to (`newLineNumber` reversed, `oldLineNumber`
  forward), so that a block repeated in the file is found at the copy the diff showed.
- `-c apply.ignoreWhitespace=no` and `--whitespace=nowarn` keep the user's `apply.*` config from loosening the check
  or changing the lines.
- A patch with the whole of an added file creates it (with its mode), and reversed removes it from the index, which
  leaves it untracked. The same goes for a deleted file. Part of one changes the file instead. The diff pane offers
  hunk and line actions for modified files and staged renames only (see Renames in Staged).
- File names are quoted as git quotes them (`patchName`): a tab would end an unquoted name.
- Without a usable git, the actions fail with `GitCliError` and change nothing. There is no JGit fallback: the old
  JGit code decoded and re-encoded the text as UTF-8, and discarded lines by number without checking them.
- A hunk of a diff that ignored whitespace (`Hunk.ignoresWhitespace`) is refused before git runs, and has no buttons (see
  The diff's View menu).
- **A line's buttons and menu (fork-only, `ui/diff/DiffLineActions.kt`):** the pointer over a changed line shows
  Stage and Discard in Unstaged, Unstage in Staged, and its right-click menu has the same items (`lineActions`).
  Upstream had only the button to stage or unstage, and Discard in the menu. Unstaged's text starts 40 dp after the
  line numbers to make room for two buttons (`lineTextStart`, through `DiffText`'s `startPadding`). Like the hunk
  buttons, neither shows while a merge, rebase, cherry-pick or revert goes on (`isRepositoryInSafeState`).

**Wrapping in the diff pane (fork-only, 2026-10-21, `ui/diff/DiffWrap.kt`):** the diff's lines wrapped always
(`DiffText`'s `softWrap = true`). "Wrap long lines" in the diff's View menu (below; shown for any text diff, added and deleted
files too) and in Settings → Layout write one global setting (`AppConfig.DiffWrapLines`, `diff_wrap_lines`, on by
default), which `RepositoryOpenViewModel.diffWrapLines` reads. Chosen with the user: both places, global, sideways scroll.
It was an icon of its own in the header until the View menu took it in (2026-10-21).
- Turned off, the pane makes a `SidewaysScroll` (per file: another file starts at its left edge) and `DiffLines` wraps the
  unified or split list: it provides `LocalSidewaysScroll`, takes Shift with the wheel and sideways swipes
  (`scrollsSideways`) and puts `SidewaysScrollbar` under the lines. `DiffLineText` then lays its text out with
  `UnwrappedLine`, the resolver's, after `lineTextStart`, so the line numbers and the line's Stage and Discard buttons stay
  put. One offset for both sides of a split diff, as in the resolver.
- How far it scrolls (`FitDiffSideways`): the longest line as `DiffText` draws it (`longestDiffLine`: tabs as spaces, cut
  at `MAX_DIFF_LINE_CHARACTERS` with its note), measured once per diff, against a side's width less its line numbers
  (two in unified, one per side in split, as wide as the highest number of any hunk, `lineNumberDigits`) and the text's
  start. At the far end it ends 24 dp (`SidewaysEndMargin`) before the edge.
- Dragging a text selection past the edge doesn't scroll sideways: only the wheel, a swipe and the scrollbar move it.
- Tests: `DiffWrapTest` (rendered unified and split: wrapped, one row, sideways steps, Shift and the wheel, the line
  numbers staying, the far end at 24 dp from the edge, back to wrapped; the helpers), `DiffWrapSettingTest`. Three
  mutations (split's line-number count, the toggled click, the unwrapped text) were each caught by a named test.

**The diff's View menu: ignore whitespace, show whitespace characters (fork-only, 2026-10-21, upstream issues 138 and 139,
`ui/diff/DiffViewMenu.kt`, `WhitespaceMarks.kt`, `domain/diff/DiffScrollAnchor.kt`):** one 32 dp "View options" button after
the Unified and Split icons (the `tune` icon), with a menu (`SortMenuPopup`) that stays open when a row is clicked: a
"Whitespace" group of three rows with a check on the one that is on ("Show all changes", "Ignore different amounts of whitespace"
with the hint "Like git diff -b: new or removed spaces still show", "Ignore all whitespace", "Like git diff -w"), a divider, then the
switches "Show whitespace characters" and "Wrap long lines". Chosen with the user from two layouts (2026-10-21): three more
icons in the header, or this menu. A laptop's diff pane is about 534 dp at a 1100 dp window, where today's header leaves the
file's path 130 dp and two more icons left it 50, so the menu keeps the header as wide as before. The wrap icon moved into
it. The strip below keeps "ignoring" visible, which a lit button alone wouldn't. The group started as one "Ignore
whitespace" switch, and became a choice of three when `-b` was added (2026-10-21, a radio group chosen over a second,
dependent switch). git's own words for `-b`, "ignore changes in amount of whitespace", didn't read clearly (a non-native
speaker couldn't place "in amount"), so the row says "Ignore different amounts of whitespace", chosen with the user.
- **The button** (`DiffViewMenu`) is lit like a toggled icon while a choice differs from how a diff first looks (ignoring
  either way, marking or not wrapping), and its tooltip says which ("ignoring whitespace", "ignoring different amounts of
  whitespace"). The whitespace group, with its title and divider, is left out for an added or a deleted file
  (`canIgnoreWhitespace`: no other version to compare with). A row for the mode that is on does nothing. File history's menu has no wrap row (`onWrapLinesChanged`
  null): its lines always wrap. The menu is in file history's commit strip too (`FileHistoryCommitStrip.viewMenu`,
  `WhitespaceViewOptions`), as that view has no header, and `HistoryViewModel` makes the shown commit's diff again when
  the setting changes, where it was scrolled to.
- **Ignoring** (`DiffWhitespaceMode`: `SHOW_ALL`, the default, `IGNORE_CHANGE` and `IGNORE_ALL`; `AppConfig.DiffWhitespace`,
  key `diff_whitespace`, stored as the lower-case name, and a name that this version doesn't know reads as the default, so
  an older build reads `ignore_change` as showing all; no Settings → Layout entry, decided with the user: the menu is the
  persisted setting): `GetDiffContentGitAction` gives JGit's `DiffFormatter` the mode's `RawTextComparator`
  (`DiffWhitespaceMode.comparator()`: `WS_IGNORE_CHANGE` and `WS_IGNORE_ALL`), through
  `IFormatDiffGitAction`, `IGetDiffContentGitAction` and `GetDiffUseCase`, all with the mode as their last parameter.
  Everything else runs on the edits that JGit gives, so commit, file history and worktree review diffs follow the setting.
  - **JGit's comparators** (probed 2026-10-21 with git 2.54 and JGit 7.7, then kept as a test over the 134 pairs of
    `DiffWhitespaceTest`, whose hunks, context lines included, are compared with `git diff -w` and `-b` in Unstaged, Staged
    and a commit): `WS_IGNORE_ALL`, `WS_IGNORE_CHANGE` and `WS_IGNORE_TRAILING` find the same edits as `git diff -w`, `-b`
    and `--ignore-space-at-eol`; `--ignore-cr-at-eol` has no JGit comparator.
  - **What each mode hides** (git 2.54): `-w` hides every whitespace difference, `f(a,b)` against `f(a, b)` and
    `return x` against `returnx` too. `-b` hides a different amount (4 spaces to 8, a tab to spaces, trailing whitespace,
    CRLF to LF) but not whitespace that appears where there was none or goes: a block's first indent, `f(a,b)` to
    `f(a, b)`, `returnx` to `return x`. So it fits Python, YAML and Makefiles, where the indent carries meaning.
  - **`-b` was added with the user (2026-10-21), the end-of-line modes were not:** `--ignore-space-at-eol` hides only
    trailing whitespace, which `-w` and `-b` hide too, and `--ignore-cr-at-eol` (CRLF against LF alone, which both
    also hide) needs a comparator of Leaf's own. Either would be one more `DiffWhitespaceMode` and a row.
  - **Context lines** (`FormatHunksGitAction`) come from the new version while ignoring, as git prints them: the two
    versions of a context line differ in whitespace, and the old one showed the indentation from before the change.
  - **Algorithms differ on repeated lines:** JGit's and git's histogram diff pick different, equally short edit scripts
    when lines repeat, whitespace or not. `DiffWhitespaceTest`'s random pairs have a number on each line, so that only
    what counts as equal decides the edits.
- **Hunk and line actions are off while ignoring.** Their patches take the context from the side that they apply to, and
  the lines that ignoring leaves as context differ between the two sides: reversed, git would refuse them as stale or
  apply them to the wrong text. `Hunk.ignoresWhitespace` (set by `FormatHunksGitAction`) says that a hunk was made that way;
  the diff pane gives no buttons, menu items or line buttons for it (`canUseHunkActions && !hunk.ignoresWhitespace`, in
  unified and split), and `ApplyHunkGitAction` refuses it before git runs (`WhitespaceIgnoredHunkError`, with a text that
  points to the menu). The hunk's own flag decides, not the setting, so a diff that is still on screen while another loads
  keeps working as it was made.
- **The strip** (`WhitespaceIgnoredStrip`, 24 dp, directly under the header, with a hairline under it) shows while the setting
  is on and the diff is a text diff of a modified file: "Ignoring whitespace changes." (`-b`: "Ignoring different amounts of
  whitespace." Longer wordings, such as "Ignoring changes in amount of whitespace.", were cut at 534 dp with the buttons' text after it) and, in Staged and Unstaged,
  "Stage and discard are off." or "Unstage is off." (`whitespaceActionsOffText`), with "Show them" turning it off in one
  click. It also covers commit diffs, where nothing else says that lines are hidden. It replaced a note in each hunk's
  header, which would have repeated.
- **A file whose only change is whitespace** still lists as changed, and its diff has no hunks: `DiffResult.TextDiff.onlyWhitespaceChanged`
  (`FormatDiffGitAction`: ignoring, no hunk, and the two versions' bytes differ) shows
  `OnlyWhitespaceChanged` ("Only whitespace changed in this file", with "Show whitespace changes"). A change of mode or a
  plain rename has no hunks and differing bytes don't apply, so they aren't called whitespace. It takes the place of
  "Renamed from X. The content is unchanged.", which would be wrong for a rename with whitespace edits.
- **Reloading:** `RepositoryOpenViewModel.diffResult` has the mode in its `combine`, and the settings flows in it are
  `distinctUntilChanged`: DataStore re-emits every key whenever any is written, so writing the wrap setting used to load
  the diff again. `domain/diff/DiffScrollAnchor.kt` keeps the place: the line of the new version at the top of the list
  (`anchorAt`) and the first row of the other diff at or after it (`rowAt`, `rowKeptAcross`), for unified and split. The
  view model and `HistoryViewModel` set a new `LazyListState` at that row (`newLazyListState(firstVisibleItemIndex)`) when
  the mode changes for the same file. Another file, or a commit, starts at its top as before. A removed line counts as
  the new line where its block starts, so a block of removed lines maps to where the block is in the other diff.
- **Show whitespace characters** (`WhitespaceMarks.kt`; `AppConfig.DiffShowWhitespace`, key `diff_show_whitespace`, off by
  default, global): `DiffPane` provides `LocalShowWhitespace` (file history provides its own), and `DiffText` draws an overlay
  over its text from the `TextLayoutResult` (`drawWithContent`; `rememberWhitespaceOverlay`), so the text that is selected
  and copied is the line, with no mark in it. A dot in each space, an arrow across the four columns of a tab, a red tint
  on trailing whitespace, and a small outlined `CR` after the end of a line that ends with `\r\n`. `whitespaceMarksOf` works
  on the pieces of the line that the word diff cut it in, as `formatDiff` draws them: tabs are four spaces there, so the
  marks come from the source, not from the shown text. The word diff can cut between the `\r` and the `\n`, which leaves a
  `\r` in the shown text (upstream's quirk, not changed): the CR is looked for in the joined pieces, and not counted as
  trailing whitespace. Lines are cut at `MAX_DIFF_LINE_CHARACTERS`, so are the marks, and a cut line has no trailing
  whitespace. The resolver's `LineText` doesn't provide the local and is unchanged. Off, a line has no extra node.
- **Cost** (2026-10-21, JGit's own timing in a test): a 10,000-line file with every line re-indented and 300 changed
  gives 20,000 lines to show in 1.0 s, and 2,422 lines in 0.2 s while ignoring. Marks on thirty lines of 10,000 characters
  (150,000 marks): 143 ms for the first frame against 47 ms without, and 8 ms for the next. Off, a line pays nothing.
- **Not done:** the Staged and Unstaged lists show a whitespace-only file as changed, and "Stage file" still stages it (the
  strip and the pane say so); the end-of-line modes; a diff's lines in the conflict resolver (its own view); showing
  the marks while the text is edited there.
- Tests: `DiffWhitespaceTest` (data: 14 fixed and 120 random pairs against `git diff -w` and `-b` in Unstaged, Staged and a
  commit, and the same without ignoring as the control, and JGit's end-of-line comparator against git's; only-whitespace for
  each kind of change in each mode, and not for a mode change or a plain rename; context from the new side; the six hunk
  and line actions refusing, changing nothing, in both modes),
  `DiffWhitespaceSettingTest` (a restart, an old file, an unknown name), `DiffScrollAnchorTest` and `GetDiffUseCaseTest`
  (domain), `DiffViewMenuTest` (the rows of the group and the switches, the mode that is on checked and doing nothing, the
  lit button and its tooltip, the strip in both modes and that its longest text fits 534 dp, the pane, no buttons for an
  ignoring hunk in unified and split), `WhitespaceMarksTest` (the marks, and pixels in `DiffText`), `FileHistoryWhitespaceTest`,
  `HistoryViewModelTest` (a reload in the mode, keeping the line at the top). 27 mutations were each caught by a named
  test. The real `DiffPane` ran against a demo repository through the Dagger graph in a temporary harness, in both
  themes at 760 and 534 dp: every state above, the split view, and wide lines wrapped and not.

**Find, go to line and Select all in the diff and blame (fork-only, upstream issues 275 and 312, 2026-11-11,
`ui/find/`, `domain/find/`):** a strip under the diff's header, file history's commit strip and blame's header finds in
the lines and goes to a line, and Select all and Copy take every line, not only those on screen. Option A of two, chosen
with the user from a mockup (a strip, against a floating box at the top right, which covered the first lines' ends),
with
the recommended answers to the rest: a line that the hunks leave out shows the whole file, Copy gives the lines as
shown,
and Ctrl+F (⌘F) keeps the log search while the log has the focus.
- **The strip** (`FindBar`, 36 dp) shows find or go to line, as the key that opened it last asked (`FindState.mode`, a
  `FindField`), with × at the end. Find: the find field (at most 280 dp, at least 120) with "3 of 9" ("0 of 0" and a red
  edge for none, "10,000+" past `MAX_FIND_MATCHES`; at most 84 dp, so what is typed keeps room), ↑ ↓, Aa (match case).
  Go to line: "Go to line", then the line field (140 dp) with "of 1,501". Both fit the narrowest pane, the diff under
  the log beside both side panes (about 325 dp in a 1,400 px window). Each field keeps what was typed in it when the
  other shows; going to a line puts find's matches and marks away, and back on find they are found again from the list's
  top row. Until 2026-11-13 both showed side by side, and the user found ⌃G and ⌘F opened "the same thing": only a focus
  ring at the far right told them apart (option A of three, chosen with the user; the others kept both with a label, or
  put go to line in a box over the lines). Enter and Shift+Enter in the find field step, Enter in the line field goes.
  `FindState` holds it, one per view (`remember` in `DiffPaneContent`, `FileHistory` and `Blame`), above what the view
  loads, so it stays open, with its text, from file to file. The strip and the list handle each focus and scroll request
  once (`takeFocusRequest`, `takeReveal`): a strip that comes back after a binary file leaves the focus where it is, and
  lines drawn anew (unified to split) don't scroll back.
- **Keys** (`KeybindingOption.FIND`, which was `LOG_SEARCH`, `FIND_NEXT`, `FIND_PREVIOUS`, `GO_TO_LINE`, `SELECT_ALL`,
  `COPY`): Ctrl+F (⌘F); F3 and Shift+F3, and on macOS ⌘G and ⇧⌘G, as every Mac app has them (so go to line can't be ⌘G);
  go to line Ctrl+G everywhere, ⌃G on macOS too, as in VS Code and Sublime Text. ⌘L (Xcode, IntelliJ) was the first
  macOS key, until it opened the apps launcher on the user's Mac: macOS takes it before Leaf sees it (2026-11-13). They
  are in the tab's handler, which sees every key first, through `FindTargets` (`LocalFindTargets`, one per tab): the
  views that find can search register while composed (`FindTarget`), the last one wins (they take each other's place),
  and `findsInLogWhileFocused` on the log tells it where the focus is. Ctrl+F goes to the log's search field while the
  log has the focus or no view can find, and opens the view's strip otherwise, a file list having the focus included. F3
  (⌘G) opens find when the strip is closed, shows go to line or has nothing typed (the user kept that, 2026-11-13, over
  doing nothing as Mac apps do). Esc closes the strip of the view that has the focus (`findableView`, on the view's
  root), before the tab's other Esc handling; elsewhere Esc is what it was. A strip that closes with the focus gives it
  to its view.
- **What it finds** (`findMatches`, `domain/find/TextFind.kt`): the text as drawn, in every row of the model, not only
  the composed ones: `unifiedFindRows` and `splitFindRows` (`FindRows.kt`) lay the rows out as the list does (a header
  row per hunk, then a row per line or pair of sides), with the word diff's pieces, tabs as four spaces, cut at
  `MAX_DIFF_LINE_CHARACTERS`; `blameFindRows`, one per line. Case is ignored until Aa; a match starts after the one
  before ends; a split diff finds both sides, row by row, the old side first, so an unchanged line counts twice. It runs
  off the UI thread (`RunFind`). A new query starts at the first match at or below the list's top row
  (`firstMatchFrom`), or keeps the match it had while typing on (`matchKeptFrom`); a changed text (a refresh) keeps its
  place without scrolling.
- **Scrolling** (`revealRow`): a match or line out of sight comes with a third of the list above it, counted in rows.
  With "Wrap long lines" off, the current match is scrolled into sight sideways once per step (`SidewaysScroll.reveal`,
  from `DiffText`'s layout, `sidewaysRevealPending`), so scrolling back by hand stays, and go to line scrolls back to
  the lines' start. Blame's lines are cut at the pane's edge, as before, so a match past it can't be seen.
- **Marks** (`FindMarks.kt`): `LocalDiffFindMarks` gives `DiffLineText` its line's marks by the `Line` it draws
  (identity, and the side for a split diff's unchanged lines, which both sides draw), so upstream's composables in
  between don't change; blame takes `RowFindMarks` by row. `formatDiff` and blame add the backgrounds after the syntax
  colours (`addFindStyles`), and the current match gets an outline from the text's layout (`currentMatchOutline`). Fixed
  colours, as the compare badges' (`LIGHT_FIND_COLORS`, `DARK_FIND_COLORS`): pale amber matches, a stronger amber
  current one with a darker (light) or brighter (dark) outline. In every built-in style and code colours choice, text
  and code hold 4.5 : 1 on a match and 3 : 1 on the current one (3.45 at worst, Solarized dark with VS Code's colours),
  and the outline 3 : 1 on the current fill and the lines (`FindColorsTest`). The first dark fills held 3.6 : 1.
- **Go to line** (`targetOfLine`, `FindState.goToLine`): the new version's numbers (`lineSideOf`: the old ones in a
  deleted file), from 1 to the version's length, which the hunks carry whole (`Hunk.newText`, so "of 1,501" in the hunks
  view too); a number past either end is the first or the last line. The row gets a 3 dp bar and bold numbers
  (`goToLineMark`; in a split diff the new side's line, and an unchanged line on both sides). A line that the hunks
  leave out turns "View the complete file" on (`changeDisplayFullFile`, the saved setting; file history's
  `HistoryViewModel.showCompleteFile` also loads its diff again) and goes there once the whole file shows
  (`pendingLine`, `goToPendingLine`). Neither pane shows a loading state for a diff loaded again, so the strip and its
  focus stay.
- **Select all and Copy** (`selectAllKeys`, through `findableView` on the view's root, and `selectableLines` on the
  lines' container, which notes their text and the side pressed): the lines' own Compose selection only knew the items
  on screen, and Ctrl+A (⌘A) did nothing at all (probed: a drag over 13 lines of 400, then ⌘A and ⌘C, copied the 13).
  Ctrl+A now selects every line, drawn with the text selection's background, and Ctrl+C copies them from the model
  (`FindableText.copyText`): each line's own text, tabs and all, without its line ending, joined with line feeds, no +/-
  or numbers, hunk headers left out; a split diff's side that the last press was on (the new one at first); blame's code
  without the authors. A press or another key ends it. The root sees the keys wherever the view's focus is: in the
  lines, on its own frame, which the strip gives the focus to when it closes, and which blame and file history take when
  they open. The strip's fields keep them for their own text (`FindState.isBarFocused`). They were on the lines'
  container until 2026-11-13, and did nothing after Esc closed the strip (found when the user tried it on macOS).
- **Where:** the diff pane (`DiffLines` takes a `DiffFind`, `FindableDiff`, so `DiffPane.kt` only passes it), a
  comparison's full view (the same pane), file history (`HistoryContentLoaded`'s `find`, a `HistoryFind`), blame. Not
  the conflict resolver, which has its own view.
- Tests: `TextFindTest` and `FindRowsTest` (domain: matching, case, overlaps, the limit, 500 random texts against a
  plain search, where find starts and keeps its place, steps, the rows and numbers of both views and blame, the drawn
  text, go to line, the line field's number), `FindKeybindingTest` (each key per system, none shared),
  `DiffFindTextTest` (the rows and their lines, the line count of added, deleted and longer files, a split diff's marks,
  Copy), `FindInDiffTest` (rendered in a tab's key handler: the keys, the counter, the marks' pixels in both themes and
  gone after Esc, scrolling, steps that wrap, the log keeping Ctrl+F, Esc only with the focus, go to line unified and
  split, a line the hunks leave out, past the end, Select all and Copy in both views, after Esc, with the focus on the
  view's frame and not in the find field, a match sideways and go to line back to the start, the strip in a narrow pane,
  find and go to line taking turns, typing on from a match, lines drawn anew not scrolling back, a strip back after a
  binary file not taking the focus), `FindInBlameAndHistoryTest` (blame and file history, Select all with the focus that
  blame opens with, the arrows in the field not stepping file history's commits), `FindColorsTest`, `FindRenderTest`
  (PNGs in Tonal and Classic, both themes, at 534 and 900 px with `LEAF_RENDER_DIR`). Not covered by a kept test:
  `RepositoryOpenPage`'s wiring (the provider, the keys, the log's focus) and the real `DiffPane`, which ran through the
  Dagger graph in a temporary harness against the demo: ⌘F with the focus in the diff, the counter against git's own
  hunks, ⌘G, go to a line the hunks leave out turning the complete file on, Esc, and ⌘F in the log going to its search.
  That run found the field squeezed in a narrow pane, when both shared the strip, and the sideways scroll that go to
  line kept. A second run (2026-11-13) clicked the log's uncommitted changes and a file in Unstaged, then tried every
  key with the focus in the file list, the find field, the line field, the lines and the view after Esc: all worked but
  Select all after Esc, which led to the root's keys. 41 mutations: 40 were caught by a named test; the last took out a
  focus request after the whole file loads, which changed nothing, and that code went. Of three more for the root's
  keys, two were caught; the third took out a reset of `isBarFocused` when the strip closes, which the row's own focus
  event already does, and that code went. Three for the strip's two modes were each caught.

**Opening a file in an editor (fork-only, 2026-11-23, `domain/editor/`, `data/editor/`, `ui/editor/`,
`repositoryopen/FileOpeningController.kt`):** a file's menu (Staged, Unstaged, a commit's Files changed, the amended
commit's group) starts with "Open in IntelliJ IDEA", "Open in another editor…" and "Show in Finder" ("Show in Explorer",
"Show in file manager"), which replaces "Open file in folder". The file's name in the diff's and blame's headers, with a
⌄ after it, opens the same items, and an uncommitted diff's line has "Open in IntelliJ IDEA at line 47" in its
right-click menu. ⌘E (Ctrl+E elsewhere, `KeybindingOption.OPEN_IN_EDITOR`) opens the shown diff's file, or blame's.
Option A of the Design artifact "Leaf edit files" (A1 to A4), chosen with the user as drawn; B1 to B3 there are the
editing inside Leaf that comes later. The headers' items are option C3 of the same artifact, chosen after a try of A: A's
editor button made a busy header busier (nine buttons, which left a 534 px pane's file name about 100 px), and its `</>`
icon didn't say "open the file". C1 (the View options menu as ⋯, with the file on top) was turned down: it mixes the
file's actions with how the diff looks.
- **The headers' file name** (`FileNameMenu`, `headerFileItems`, both in `ui/editor/FileOpening.kt`): the name, with a ⌄
  at all times (not only on hover, so that it can be found), opens a dropdown (upstream's `DropDownMenu`, which records
  where it opened in `lastContextMenuPosition` too, for the picker): "Open in IntelliJ IDEA at line 40" with the
  shortcut at its right (only here, where it opens this file), "Open in another editor…" and "Show in Finder"; a deleted
  file only the last. The diff's folder stays selectable text, the name doesn't (`DisableSelection`). Blame's path is now
  its folder and the name. Outside a tab (no `LocalFileOpening`), the name alone.
- **What ⌘E opens** (`openInEditorTarget`): the tab's keys open the shown diff's file, leave the key to blame while it's
  open (`Blame`'s own `onPreviewKeyEvent` opens its file at its first line in view), and do nothing under the conflict
  resolver or file history. It used to open the diff hidden under them.
- **Icons:** the item that opens a file has the editor's own app icon (`EditorMenuIcon`, `AppIconOrOpenIcon`, drawn as it
  is through the fork-only `ContextTextEntry.customIcon`), else a box with an arrow (`open_in_new`), which "Open in
  another editor…", the default app and a command of one's own have too. The pencil was out, as it means Rename and Edit
  lines in Leaf.
- **The editors** (`KNOWN_EDITORS`, `KnownEditor`, `EditorKind`): VS Code and the editors built on it (Insiders,
  VSCodium, Cursor, Windsurf), Zed, Sublime Text, the JetBrains IDEs, Xcode, TextMate, BBEdit, Nova, Kate, gedit and
  Notepad++. Their ids are stored, so they never change. `ExternalEditors` (app singleton) finds them once, and again
  when Settings opens, the picker opens, or a chosen editor isn't where it was:
  - macOS: the `.app` bundles in `/Applications`, `~/Applications` and `/Applications/Setapp`, and in the folders in
    them, by `CFBundleIdentifier` (`bundleIdOf`: the XML `Info.plist` read as text, a binary one through `plutil`, as
    Xcode's is), so a renamed app is found; then the editor's tool inside the bundle (`macTools`: VS Code's
    `Contents/Resources/app/bin/code`, Zed's `Contents/MacOS/cli`, Xcode's `xed`, TextMate's `mate`).
  - Linux: the commands on the login shell's PATH, JetBrains Toolbox's `scripts` folder, `~/.local/bin` and `/snap/bin`.
  - Windows: where the installers put them (`%LOCALAPPDATA%`, `%PROGRAMFILES%`, Toolbox's `.cmd` scripts), else `.cmd`
    and `.exe` on the PATH.
- **The command** (`editorCommand`, checked against each tool's own help and docs on 2026-11-23): VS Code's family gets
  `[worktree] --goto file:line`, and opens the file in the window that has the worktree, or a new one with it; JetBrains
  IDEs start through `open -na <app> --args [worktree] --line n file` on macOS, as Toolbox's scripts do (a running IDE
  takes the arguments), and their script elsewhere; Zed `[worktree] file:line`; Sublime `file:line`; `xed --line n`;
  `mate -l n`; any other editor the file alone (`open -a` on macOS). An editor without its tool opens through
  `open -a`, without a line.
- **Which editor:** Settings › Tools › Editor (`EditorSettingsPage`, `AppConfig.Editor`, key `editor`, no key for none):
  not chosen, the editors found, "Default app for each file type" (`DEFAULT_APP_EDITOR`, `OpenFileInExternalAppUseCase`)
  or "Custom command" (`CUSTOM_EDITOR`, `editor_command`: split as a shell splits words, `{file}`, `{line}` (1 without
  one) and `{folder}` replaced in each word, the file last when it has no `{file}`). A repository can have its own
  (`AppConfig.RepositoryEditors`, `repository_editors`, JSON from the real path of the repository's shared git dir,
  `sharedGitDirOf`, to an editor id), listed under "Repositories with their own editor" with × to take it away.
  `EditorSettings.editorFor` takes the repository's, else the default. A chosen editor that isn't found keeps its name
  (`EditorChoice.NotInstalled`), and opening it says so (`EditorError.NotInstalled`).
- **The picker** (`EditorPickerPopup`, `EditorPickerList`): "Open in another editor…", and "Open in editor…" while none
  is chosen, open it where the file's menu was (`lastContextMenuPosition`, a fork-only global in `ContextMenu.kt`, as one
  menu is open at a time; the headers' name menu records its place too), or in the window's middle from ⌘E. The editors
with their app icons
  (`appIcon`: the PNG of 32 pixels or more in the `.icns` file that the app's `Info.plist` names, `InstalledEditor.icon`,
  `pngOfIcns`; Java's `FileSystemView` gives a folder for an `.app` outside the Aqua look; the box with an arrow without
  one), "Default" after the default, then "Default app for .kt files", and a box: "Use
  from now on" (checked) while there's no default, which the pick becomes; else "Use for leaf from now on" (unchecked),
  the repository's own, or none of its own when it's the default (`FileOpeningController.pick`). ↑ ↓, Enter and Esc as
  in the clone dialog's list.
- **A linked worktree's file** (`folderToOpenWith`, `AppConfig.EditorLinkedWorktree`, `editor_linked_worktree`): "Open
  the worktree" (the default) gives the editor the worktree's folder; "Open the file alone" gives none, which a JetBrains
  IDE opens in LightEdit (`-e`, which takes no line). The main worktree's files always open with it.
- **Lines** (`shownDiffFile`, `editorLineOf`): an uncommitted diff's lines are the working tree's or the index's, so the
  header's name menu and ⌘E open at the first line in view (`anchorAt`, read when the menu opens), and a line's item at its new-version number (a
  removed line where it was). A commit's diff, a comparison's and file history's open the file as it is now, without a
  line. Blame's name menu and ⌘E open at its first line in view. A deleted file has nothing to open; "Show in Finder" shows the
  nearest folder that exists (`ShowInFileManagerUseCase`).
- **Running** (`OpenInEditorUseCase`, `TaskType.OpenInEditor`, a background task: no processing screen, no toast, and
  `ErrorDialog` for a failure; `EditorLauncher`): the program with the login shell's variables (so a custom command
  finds the PATH's tools when Leaf was opened from the Finder), in the working tree, its output to a temporary file, and
  it counts as started unless it can't start or ends within 3 s with an exit code other than 0 (`startAndCheck`,
  `EditorError.Failed` with what it printed). One that runs on, as a JetBrains IDE's Linux script does, is left running.
  "Show in Finder" is `open -R`, `explorer /select,` (whose exit code says nothing), and on Linux the freedesktop
  `FileManager1.ShowItems` over D-Bus, else `xdg-open` on the folder.
- **Not done:** the file lists' menus show no shortcut, as their file may not be the shown diff's; a comparison's file
  list has no menu; file history's header has no name menu; Windows and Linux weren't run (the commands come from the
  editors' docs).
- Tests: `EditorCommandsTest`, `EditorSettingsTest` (domain), `ExternalEditorsTest` (app bundles with XML and binary
  plists, renamed and nested apps, PATH and installer folders), `EditorLauncherTest` (arguments, variables and folder as
  given, an error code with its output, a program left running, one that can't start or reads its input),
  `EditorSettingsStorageTest` (data), `FileOpeningControllerTest`, `FileOpeningMenusTest`, `EditorPickerTest`,
  `AppIconsTest`, `EditorSettingsPageTest`, `OpenInEditorKeybindingTest`, `FileNameMenuTest` (app: a real click on the
  name inside a selectable path, the items at the line when the menu opens, where it opened, a deleted file, blame's
  name and ⌘E, the editor's icon drawn as it is, a menu entry's own icon, what ⌘E opens; PNGs of the name with
  `LEAF_RENDER_DIR`). 7 mutations of the name menu (what ⌘E opens, the shortcut in a list's menu, the line read when the
  menu opens, an app icon tinted, the dropdown's place, an entry's own icon, blame's ⌘E) were each caught by a named
  test. 10 mutations (the folder and LightEdit
  arguments, the repository's editor first, the linked worktree's rule, the default taking a repository's own away, the
  exit code check, the first app found winning, a deleted file's items, the picker's box, a commit's lines) were each
  caught by a named test. On this Mac, detection found all 8 installed editors in 0.2 s.

**Editing a hunk in place (fork-only, 2026-11-23, `docs/fork/inline-editing.md`, `domain/editing/`,
`repositoryopen/HunkEditController.kt`, `ui/diff/HunkEditor.kt`):** in an Unstaged diff, a hunk's header has **Edit**, and
a line's right-click menu "Edit these lines" (unified only), which turn the hunk's new side, its added and context lines
as the working file has them, into a text field. Option B1 of the Design artifact "Leaf edit files", built with the
plan's recommended decisions.
- **Offered** (`canEditHunk`): Unstaged, a modified or new file (an untracked one, or one added with `git add -N`), a
  hunk of at most `MAX_HUNK_EDIT_LINES` (1,000) lines, not a hunk of a diff that ignores whitespace. Not Staged, a
  commit's diff, a conflicted or deleted file. During a merge, rebase, cherry-pick or revert too, unlike the hunk buttons.
  One hunk at a time: the other hunks' Edit and their hunk and line buttons go while one is edited.
- **The header's buttons** (2026-11-24, at the user's request): Edit, Discard hunk and Stage hunk are 8 dp apart, as
  the editing controls are, the first 16 dp from the header's text, and the last ends 8 dp in, where Done does.
  Upstream's two were 32 dp apart, and Edit 16 dp from Discard hunk. Chosen with the user from renders over 32 dp for
  all three, which took about 55 dp more of a narrow pane.
- **The edit** (`HunkEdit`, `hunkEditOf`): the new side's lines from the hunk's `newText` (its first line's
  `newLineNumber` is where it starts, a removed line's too), without their line endings, in their charset (UTF-8 when valid, else
  ISO-8859-1), and the old side's lines, against which `changedTypedLines` (JGit's histogram diff) marks the typed lines
  that differ with a green bar. `LineFormat` and its helpers moved from `domain/conflicts/ResolverEditing.kt` to
  `domain/editing/LineFormat.kt`, shared with the resolver.
- **Done** (`editedFile`, `WriteHunkEditGitAction`, `EditHunkUseCase`, `TaskType.EditHunk`: no processing screen or
  toast, `ErrorDialog` on failure, then STATUS): the working file's bytes are read, and its lines where the hunk was must
  be the diff's, apart from a `\r` before the `\n` (`core.autocrlf`); otherwise `HunkEditError.FileChanged`, nothing is
  written, and the field stays open with what was typed. The typed lines take the replaced lines' line ending, and the
  last one none where the file ended without one; lines typed after a last line without one give it one. The file is
  written next to itself (`.<name>.leaf-edit-*.tmp`) and moved into place, keeping its POSIX permissions. A symbolic
  link, a folder or a missing file is `NotAFile`. The replaced lines are kept in the discard store as
  `DiscardKind.EDIT` (older Leafs skip such records), so the discard strip says "Edited lines of X." with Undo, which
  merges them back as a discard's Undo does, and "Recently discarded" lists it ("Lines edited").
- **While editing** (`HunkEditController`, `HunkEditState`): the diff pane shows the diff that editing started from
  (`state.diff`) and its list state, whatever refreshes come, and the main view keeps the pane while an edit lasts. Find
  isn't offered. ⌘↵ (Ctrl+Enter) in the field and ⌘S (the tab's Stash key) are Done; Esc
  (`CloseableView.HUNK_EDIT`) ends an edit with nothing typed, asks about lines typed, and closes the question when
  asked again. The field takes the focus when it shows, and the pane takes it back when the edit ends. While the typed
  lines differ from the file's, the diff's header has an asterisk after the file's name (see Not saved, under Editing the
  whole file).
- **Leaving with lines typed** asks in `HunkEditLeaveStrip` (under the diff's header, the warning strip's style): Save,
  Discard, Keep editing. Another file or commit selected, or the diff closed: the pane keeps showing the edit with the
  question until answered, and the question goes if the same file is selected again. Closing the tab, a worktree switch
  and another repository go through `whenConflictResolverLeft`, which asks the hunk edit first, then the resolver; the
  quit dialog lists the file (`conflictResolverUnsavedFile`) and Save and quit writes it first.
- **The field** (`HunkEditorField`) reuses the resolver's pieces, made `internal` rather than moved: `EditorLineNumbers`,
  `EditorColours` (it starts in the diff's colours, `EditorSyntax` from `diffHighlights`), `TabsAsSpaces`,
  `FieldSidewaysElement` without wrap, and the field's spacing, so its text starts where the diff's lines start theirs.
  In split view, the edited hunk shows as in unified (B3 would make the right side the field). Upstream's
  `HunkUnifiedTextDiff` and `HunkSplitTextDiff` read the edit from `LocalHunkEditing`, which the diff pane provides, so
  their parameters and file history's calls are unchanged; `HunkHeader` and `DiffContextMenu` got optional parameters.
- **Not done:** colours for lines typed (they keep the colours of the lines they were, and new lines are plain); the
  view's toggles (hunks or the whole file, unified or split) apply after the edit; "Edit these lines" in the split view's
  lines; an edit left for blame, file history or the resolver waits, its field gone, until the diff shows again.
- Tests: `HunkEditTest` (domain: CRLF, Latin-1, no last line ending, a file that changed, all lines deleted, an empty new
  side, the marks), `WriteHunkEditGitActionTest` (data, against git: the typed lines in `git diff`, `core.autocrlf`,
  the executable bit, a file that changed, a link out of the repository and one in it, Undo keeping a later edit, a new
  file), `HunkEditControllerTest`
  (start, one at a time, what can be edited, typing and the charset, Done, a failure, Cancel, Esc, moving on and back,
  leaving, quitting), `HunkEditorViewTest` (rendered: Edit, the field and the removed lines, typing and ⌘↵, a real click
  in the field inside the selectable diff, the other hunks' buttons gone, split, the line menu's action, the question
  strip, the header's buttons 8 dp apart and ending where Done does, the diff header's asterisk; PNGs with
  `LEAF_RENDER_DIR`). 11 mutations (the check of the file's lines, the line ending, the last line's,
  the mode, links, an unchanged Done, moving on with nothing typed, a whitespace-ignoring hunk, the charset, the other
  hunks' buttons, a strip of `\r`) were each caught by a named test, but two: the strip of `\r` was redundant (the line
  reader drops it before a `\n`, and it would have refused a file ending in a lone `\r`), and went; a link into the
  repository got a test of its own. Two more of the buttons' spacing (2026-11-24) were each caught by a named test.

**Editing the whole file (fork-only, 2026-11-23, `docs/fork/inline-editing.md` B2, `domain/editing/FileEdit.kt`,
`repositoryopen/FileEditController.kt`, `ui/diff/FileEditor.kt`):** the working file of an Unstaged text file, modified
or new, edited whole in the diff pane's place: "Edit the whole file" first in the diff header's file name menu (at the
line in view; greyed out with "Too long" past the limit), first in the Unstaged list's right-click menu, and "Whole
file" in a hunk's editing header (B1), which carries the hunk's lines typed over, not saved yet, and ends the hunk's edit
once the file shows. Option B2 of the Design artifact "Leaf edit files", built with the plan's recommended decisions.
- **Reading** (`ReadFileForEditGitAction`, `ReadFileForEditUseCase`, `TaskType.OpenFileEdit`: no processing screen,
  `ErrorDialog` for a failure): the working file (B1's `editableFile`: a regular file in the working tree, no link), and
  its index version as text in the file's charset (`FileForEdit.indexText`), which the markers compare with, as the
  Unstaged diff does: empty for a file that the index doesn't have (every line added), null for an LFS pointer. More than
  `MAX_FILE_EDIT_LINES` (2,000) is `HunkEditError.TooLong`. The limit is measured (`FileEditorViewTest` with
  `LEAF_MEASURE`): a keystroke and its frame took 31 ms at 1,000 lines, 53 at 2,500, 112 at 5,000, 232 at 10,000.
- **The text** (`FileEdit`): the lines without their line endings, joined with `\n`; the charset as B1's.
- **Save** (⌘S, the tab's Stash key; `WriteFileEditGitAction`, `SaveFileEditUseCase`, `TaskType.SaveFileEdit`) stays in
  the editor; ⌘↵ saves and goes back. The file must still be the bytes that editing started from, or last saved, else
  `FileChanged` and nothing is written. `savedBytes` keeps every line that typing didn't change byte for byte, with its
  own line ending (a histogram diff of the file's lines against the typed ones), and gives typed lines the file's (its
  first line's); the last line has none where the file's last line had none. Written next to itself and moved, with its
  mode (B1's `writeInPlace`), and kept for Undo as `DiscardKind.EDIT`.
- **Markers** (`changeMarkers`, worked out again off the UI thread after each change): a green bar beside added lines, a
  blue one beside changed lines, a red notch where lines were removed; a click on a changed or removed one shows the
  index's lines in a popover with **Put it back** (`puttingBack`, not saved until Save). The strip down the right edge
  (`OverviewRuler`) has the markers and the name's places by their line's place in the file, where the view is, and
  scrolls where it's clicked.
- **The name under the caret** (`occurrencesAt`: a whole word of letters, digits, `_` and `$`, two characters or more,
  not a number, `MAX_OCCURRENCES`) is marked wherever it's used (`OccurrenceMarks`, over the code's colours, which are
  worked out 80 ms after typing stops with `HighlightTextUseCase`).
- **Not saved** (2026-11-24, at the user's request): while the field has lines that Save would write, the header has an
  asterisk after the file's name (`withNotSavedMark`), as editors mark a file, and the name says "Not saved" to screen
  readers (`notSaved`); typing back to what is saved takes it away. The diff's header does the same for a hunk edited in
  place (B1, `DiffHeader`'s `isNotSaved`, from `HunkEditState.hasTypedChanges`). It replaced a small grey dot and
  "Edited", which was easy to miss, and B1 had no sign. Chosen with the user from renders over a dot in the accent
  colour, as blue already marks a changed line in the editor.
- **Leaving** as B1 (`HunkEditLeave`, `EditLeaveStripContent`, shared): Back to diff and Esc (`CloseableView.FILE_EDIT`)
  close without lines unsaved, ask with them, and close an open popover first; another file, the tab, a worktree and
  quitting go through the same hooks, after a hunk edit's. The diff pane (`DiffPane`) shows the editor while it's open,
  and the main view keeps the pane. An editor's field that had the focus when it went gives it to the diff pane
  (`EditorFocusReturn`, `returningFocusOnDispose`), and one that lost it to a click elsewhere leaves it there; this
  replaced B1's own focus return.
- **Not done:** the find strip and go to line in the editor; undo across Saves (the field's own undo, and the discard
  strip's Undo of a Save); colours past `MAX_COLOURED_EDIT_CHARACTERS`; files over 2,000 lines.
- Tests: `FileEditTest` (domain: the text, byte-for-byte round trips with mixed line endings, typed lines' endings, the
  last line, Latin-1, the limit, markers, Put it back, occurrences), `FileEditGitActionsTest` (data, against git: the
  index version, `core.autocrlf`, a new file, Save and `git diff`, the mode, a file that changed, a link, Undo),
  `FileEditControllerTest` (open, typing and markers, Save staying, a failure, Back and its question, ⌘↵, Put it back,
  moving on and back, leaving and quitting, a hunk carried over), `FileEditorViewTest` (rendered: the file and its
  header, the asterisk while something isn't saved and gone once typed back, the shortcut, a marker's popover and Put it back, a real click on a marker, the question, occurrence
  marks; PNGs with `LEAF_RENDER_DIR`, the measurement with `LEAF_MEASURE`), and menu cases in `FileOpeningMenusTest`.
  12 mutations (unchanged lines' endings, the last line's, the markers' kinds, Put it back, whole words, the check of
  the file before Save, the index version, Save staying, Back closing a marker first, moving on with lines unsaved, the
  marker column's height, the occurrence marks) were each caught by a named test, and two of the asterisk and its "Not
  saved" (2026-11-24) by both editors' tests. Not covered by a kept test: `DiffPane` passing a hunk edit's state to
  `DiffHeader`, which needs the view model.

**Diff of a conflicted file (fork-only, `data/git/diff/UnmergedDiffEntry.kt`):** the unstaged diff of a file with
conflicts compares the working file with ours (stage 2). For a file that both sides changed, that's what
`git diff --ours` shows.
- JGit's diff of the index against the working tree gives such a file one entry per stage, and the first compares
  stage 1, the common ancestor. So `GetDiffEntryFromStatusEntryGitAction` asks `unmergedDiffEntry` first. That runs
  `git.diff()` against an in-core index holding only ours, at stage 0. It looks at the index, not at the status
  entry, so a stale selection is handled too.
- Without ours (deleted by us), the whole file is added, where git shows nothing. A working file that is ours as it
  is gets an `UnchangedDiffEntry`, so the pane shows the file instead of closing. Its working tree id is zero: JGit's
  `DiffFormatter` throws while parsing the header of an entry whose two ids are the same.
- The rest of the diff code is unchanged. It reads the old side by object id and the new side from the working tree
  by path, whatever index it scanned.
- Conflicted files get no hunk or line actions (see above).

**Ignoring untracked files (fork-only, `domain/ignore/IgnoreRules.kt`, `data/git/workspace/IgnoreFiles.kt`,
`ui/dialogs/IgnoreDialog.kt`, upstream issue 175):** "Ignore…" in the Unstaged menus of an untracked file (after "Delete
file"), of a selection (`Ignore N files…`) and of a folder row (`Ignore folder…`) opens `IgnoreDialog`
(`Screen.Ignore`).
- **Who offers it:** `ignoreRequestFor` (the untracked files, `StatusEntry.isUntracked`, of an Unstaged selection) and
  `ignoreRequestForFolder` (a folder row that shows one), both in `IgnoreRules.kt` and used by `StatusPane`. A tracked
  file isn't offered: ignoring it changes nothing until `git rm --cached`. Nor is a file added with `git add -N` (see
  Intent-to-add files). Staged has none.
- **The dialog** (`IgnoreViewModel`, `IgnoreState`): what to ignore (`ignoreOptions`: the files, their folders, their
  extensions; or a custom pattern, one rule per line, written as typed, starting from the first option's rules), where
  (`IgnorePlace.GITIGNORE`: `<working tree>/.gitignore`, `EXCLUDE`: `<common git dir>/info/exclude`, shared by the
  worktrees, or `GLOBAL`: the user's global ignore list), and the lines it adds (`rulesToAdd` leaves out those the file
  has). `GetIgnoreContextUseCase` reads both
  files' lines and the place used last (`ignore.place` in `<common git dir>/leaf`, `IgnorePlaceConfig`) when it opens;
  `AddIgnoreRulesUseCase` (`TaskType.AddIgnoreRules`) writes and refreshes the status. The place used last is never
  `GLOBAL`: one click from a hurried Add shouldn't write a rule for every repository. The file watcher would see a
  `.gitignore` change too, but drops refreshes while a task runs and for 1.5 s after one, and doesn't see `info/exclude`.
- **Rules** (`ignoreFileRule`, `ignoreFolderRule`, `ignoreExtensionRule`): `/path/file`, `/path/folder/`, `*.ext`.
  Backslashes go before `\ * ? [` and before the white space that ends a name. **JGit reads pattern lines differently
  from git:** git drops only trailing spaces unless escaped, JGit all trailing white space, and also before the slash of
  a folder rule. So a name ending in a tab was ignored by git and still listed by Leaf. Every end of a name is escaped.
  A name with a line break has no rule (a pattern line can't hold it).
- **Writing** (`IgnoreFiles.append`): bytes appended, so the encoding, a byte order mark and the line endings stay. The
  file's first line ending is used (LF for a new or one-line file), a last line without one gets it first, and a line
  that is there already (byte for byte without `\r`) isn't added. Nothing is written through a symbolic link, which git
  2.32 and later ignores as `.gitignore` too, or to a folder: `IgnoreError.FileNotWritable`, checked again at the open
  (`NOFOLLOW_LINKS`). Only the three files of the places are ever written (`IgnoreTargets` finds them).
- **The global list** (`GlobalIgnoreFile`): `core.excludesFile` from `git config --global --type=path` (`~`, `includeIf`),
  else `$XDG_CONFIG_HOME/git/ignore` or `~/.config/git/ignore` from the login shell's environment. Never from the
  repository's own config, which could point Leaf at any file: when `git config` without `--global` says another path,
  the place is refused (`GlobalListOverridden`). A link to a file is written through (dotfile managers), a link to
  nothing, a folder and a relative path aren't.
- **The watcher:** a folder that the rule ignores stops being watched once the refreshed status lists it, and so does
  one that an editor's edit of a pattern file ignores (see Refresh, `WorkingTreeWatches`).
- Tests: `IgnoreRulesTest` (domain), `AddIgnoreRulesGitActionTest` (every rule, 120 random names, the `.gitignore`
  states and the places, against `git ls-files --others --exclude-standard` and Leaf's JGit status, which must agree),
  `AddGlobalIgnoreRulesGitActionTest` (the global list), `IgnoringFilesTest` (a `TestTab`), `IgnoreContextMenuTest`,
  `IgnoreDialogTest`.

**Intent-to-add files (fork-only, 2026-11-12, `data/git/workspace/IntentToAdd.kt`):** a file added with `git add -N`, as
agents and terminals do, has an index entry with the empty blob and a flag. git takes it as a file that the index doesn't
have yet (probed with git 2.54): `git status` lists it as new in the working tree (` A`, "Changes not staged for commit:
new file"), `git diff` shows it whole and `git diff --cached` not at all, and `git commit` leaves it out of the tree and
keeps it in the index; with nothing else staged it refuses ("no changes added to commit"). JGit 7.7 reads the flag
(`DirCacheEntry.isIntentToAdd`) and nothing in it uses it: its status listed the file as added and modified, so Leaf showed
it in Staged and Unstaged; its commit stored it as an empty file (`DA` in `git status` afterwards); its add kept the flag
on the entry it updated, so Stage left the file intent to add. Fixed on its own before the renames in Staged
(`docs/fork/status-renames.md`, D5), whose candidates, Staged's added and removed paths, now never have such an entry.
- **Status** (`GetStatusGitAction`, `Repository.intentToAddPaths`): not in Staged; in Unstaged as `StatusType.ADDED` with
  `StatusEntry.isIntentToAdd`, or as `REMOVED` with it once the file is gone from the disk (` D`). One over a path that
  HEAD has is staged as `REMOVED`, as git's `DA`. JGit lists an empty one in no set, so they come from the index. An index
  in version 2 of the format can't hold the flag and is read no further than its header (git writes version 3 while
  there is one).
- **Commit and amend** (`DoCommitGitAction`, `IncludedConfigRepository.leavingIntentToAddOut`): the first lock of the
  index on the commit's thread drops them from JGit's in-memory index (`DirCache.leaveIntentToAddOut`). JGit's commit
  writes its tree from the index that it locks once, and writes nothing back, so the tree leaves them out, the index file
  keeps them, and the hooks see the index as git's do. Only an `IncludedConfigRepository` does this: Leaf opens every
  repository as one, and a test that opens repositories as JGit does (`testJGit()` without `includedConfig`) commits as
  JGit does. A commit with nothing else staged is empty, which JGit refuses, as git does.
- **Staging** (`stageIntentToAdd`, after JGit's add in Stage, Stage all and a folder's Stage): clears the flag, so the
  file is staged as new, as `git add` stages it, an empty one too, which JGit's add leaves as it is.
- **Unstaged** (decided with the user on 2026-11-13, both choices as recommended): in Changes when grouped
  (`fileGroup`), where `git status` lists it. A new file to every action, as untracked ones are:
  - no Discard: git's `git restore` and `git checkout --` write the empty blob over it. A selection's discard leaves it
    (`selectionDiscard`, `StatusEntry.isIntentToAddFile`), and so does `DiscardEntriesGitAction` for one on the disk, a
    folder's discard keeps it, and Discard all counts it with the new files;
  - "Delete file", and Discard all's "Also delete N new files", delete the file and drop its entry
    (`forgetIntentToAdd`), as `git rm -f` does; deleting the file alone would leave ` D`;
  - no Ignore (`StatusEntry.isUntracked`): a `.gitignore` rule doesn't apply to a file the index has.

  One deleted from the disk is restored empty by Discard, as `git restore` does, and Stage drops its entry, as `git add`
  does. Unstage all makes them untracked again, as `git reset` does. The diff shows the whole file as added
  (`GetDiffEntryFromStatusEntryGitAction`), an empty one too, where JGit compared it with the empty blob.
- **Rebase:** Continue is blocked by one (`FinishBlocker.UnstagedChanges`), as `git rebase --continue` refuses, and Skip
  too (`rebaseSkipOtherChanges`), as `git rebase --skip` deletes it.
- **Not done:** Leaf's Stash (JGit's) stashes it and brings it back staged as an empty file, where `git stash` refuses
  ("Cannot save the current worktree state"). Abort of a merge, cherry-pick or revert (JGit's hard reset) may delete it,
  where `git merge --abort` refuses; a rebase's Abort deletes it, as `git rebase --abort` does.
- Tests: `IntentToAddTest` (data: every kind of file in the status against `git status`, with the index in versions 3 and
  4; Leaf's commit and amend against `git commit` in twin repositories, the commit apart from its dates, the index and
  the status; what the hooks see; Stage, Stage all and a folder's Stage against `git add`; Delete against `git rm -f`;
  the discards; the diff), `IntentToAddInTabTest` (a `TestTab`), `IntentToAddMenuTest`, and cases in `FinishBlockersTest`,
  `RebaseSkipStatusTest`, `IgnoreRulesTest`, `GroupedFileRowsTest`, `StatusFileItemsTest` and `DiscardAllTest`. 22
  mutations of the status, the commit, staging, the diff, the discards, Delete, the group, Ignore and the rebase's
  buttons were each caught by a named test.

**Resolving conflicts (fork-only, `data/git/conflicts/`, models in `domain/models/FileConflict.kt`):** "Open in merge
tool" runs `git mergetool`, and "Use ours" / "Use theirs" take one side. Findings from git 2.54 are in the tests.
- `StatusEntry.conflict` (a `FileConflict`) says what ours (stage 2) and theirs (stage 3) have at a conflicted path: a
  file, a symlink, a submodule, or nothing where that side deleted it. `GetStatusGitAction` reads it from the index
  (`fileConflicts` in `IndexConflicts.kt`). git records a file against a symlink or a submodule at two paths
  (`both`, `both~feature`), each with one side.
- **Merge tool (`OpenMergeToolGitAction`):** `git --literal-pathspecs mergetool --tool=<tool> --no-prompt -- <path>` in
  the tab's working tree, with no timeout and stdin closed. The tool is `merge.guitool`, else `merge.tool`, as
  `--gui` picks it, so the user's `mergetool.<tool>.cmd`, `.path` and `.trustExitCode` apply.
  - Leaf names the tool itself: without one, git guesses and asks "Hit return to start" even with `--no-prompt`, and an
    unknown `merge.tool` sends it there too. None set is `ConflictError.NoMergeTool`, and git isn't run.
  - Only a conflict between two files goes to git (`mergeToolRefusal`). For a deletion, a symlink or a submodule, git
    asks which side to keep, also with `--no-prompt`. Names with `*`, `?` or `[` are refused too: git-mergetool's
    `set -- $files` lets the shell expand them, and `[ab].txt` merged `a.txt`, whatever `--literal-pathspecs` says.
  - When git stops at a question, or the tool isn't installed, it exits without removing its `_BASE_`, `_LOCAL_`,
    `_REMOTE_` and `_BACKUP_` copies. So Leaf adds `-c mergetool.writeToTemp=true`, which puts them in a temporary
    folder, and `-c mergetool.keepBackup=false`, so that no `<file>.orig` shows in Unstaged. Each only when the user
    hasn't set it (`MergeToolConfig`).
  - "Was the merge successful?" (an untrusted exit code and a file that isn't newer than its backup, to the second)
    reads the end of input: git puts the file back, exits 1, and Leaf reports `ConflictError.NotResolved` with what git
    and the tool printed. So does a trusted exit code other than 0.
  - A trusted exit code of 0 stages the file whatever it holds. `git diff --cached --check` then looks for
    `leftover conflict marker`, and when it finds one, `git update-index --unresolve` puts the conflict back from the
    index's resolve-undo record, leaving the file as the tool left it, partial work included (`git checkout -m` would
    rewrite it). That's `ConflictError.MarkersLeft`, in `ErrorDialog`.
  - A `mergetool.<tool>.cmd` that starts the tool with `open -a` (macOS) runs it from `/`, so git's relative paths
    (`$MERGED`, and `$LOCAL` without `writeToTemp`) point nowhere, and `open -W` exits with 0 whether the file was
    saved or not. With `trustExitCode`, that staged the file with its markers before the check above. git's own
    support for a tool runs its program from the working tree: Homebrew's `meld` wrapper execs Meld's binary.
  - The processing screen shows `<tool>: <path>` with Cancel, which kills git and what it started. A tool that detaches
    from its starter, as `open -W -a Meld` does, stays open.
- **Ours and theirs (`ResolveConflictGitAction`):** for a side that has a file, `git checkout --ours|--theirs` then
  `git add` (with `keepWorkingFile`, the resolver's Keep, only `git add` where the working file is there and isn't a
  folder); for one that deleted it, `git rm`; for a submodule, `git update-index --cacheinfo` with that side's commit
  (`git add` would stage whatever the submodule has checked out). All with `--literal-pathspecs`. A path that has no
  conflicts any more stops it before anything runs (`ConflictError.NotConflicted`).
- **Which side is which (`GetConflictSidesGitAction`, `ConflictSides`):** read from what git and JGit leave in the
  worktree's git dir. Merge: HEAD's branch, and `MERGE_HEAD`'s (a local branch at it, then a remote one, then the name
  in git's merge message). Rebase: the branch at `onto`, and the commit replayed (`REBASE_HEAD`, or JGit's
  `rebase-merge/stopped-sha`) with `head-name`'s branch. Cherry-pick and revert: HEAD's branch, and the commit. Anything
  else (a stash that didn't apply cleanly) has no theirs. `StatusViewModelExtender.conflictSides` reads them again with
  each status that has conflicts, as a rebase's next commit can stop at the same files.
  `ui/status/ConflictSideLabels.kt` words them: `main`, `main (onto)`, `a1b2c3d "Fix parser" from feature`,
  `the revert of …`.
- **UI:** a conflicted file's Unstaged menu starts with "Open in external merge tool" (only when `canOpenInMergeTool`),
  "Use ours" and "Use theirs"; a selection of conflicted files only gets the last two. The diff pane of a conflicted
  file has `ConflictBar` under its header: "Ours: main · Theirs: feature", then the same buttons, with the sides in
  their tooltips. The header itself had no room in a narrow pane. `OperationInProgressBanner` adds the same sides after
  its message while files have conflicts.
  - Ours and theirs ask first (`ConfirmableAction.UseConflictSide`): the other side's changes and the user's edits are
    lost, and a file that the chosen side deleted is deleted.
  - Discard leaves conflicted files alone (see Confirmations).
  - Their toast is "Conflict resolved". Markers left by the merge tool give `ErrorDialog` instead, which stays.
  - Double-click on a conflicted file and the banner have no conflict action of their own: the built-in resolver
    (`docs/fork/conflict-resolver.md`, another session's work) adds them, with a setting to pick it or the external
    tool.
- Tests: `OpenMergeToolGitActionTest` sets up a fake tool through `mergetool.<name>.cmd`, as users set up Meld, and
  `ConflictRepository.kt` makes each kind of conflict. git compares the file's time with its backup's to the second,
  so a fake tool with an untrusted exit code has to `touch -t` the file. git removes its copies once the tool exits.

**Built-in conflict resolver (fork-only, `data/git/conflicts/`, models in `domain/models/TextMerge.kt` and
`ConflictedFile.kt`, UI in `ui/conflicts/`):** steps 1 to 5 of `docs/fork/conflict-resolver.md`: the model, its git
actions, the views, Columns (ours | result | theirs) and Stacked (the sides on top of the result), editing the result
one part at a time, with one undo history, and a card per side for the conflicts that three panes can't show. Also
step 6: the size limit, from measurements (the doc's section 10), and the words that each side changed, marked inside
its lines, with colours while editing (section 11).
- `GetConflictedFileGitAction` loads a conflicted path as `ConflictedFile`: its stages (through `stagesOf`), its
  `FileConflict`, its `ConflictSides`, and a `ConflictContent` picked in `git mergetool`'s order:
  - `OtherPaths`: a stage alone (DD, AU, UA), as rename/rename leaves;
  - then `Submodule`, `Deleted` and `SymbolicLink`;
  - `Lfs`: a pointer of 1,024 bytes or less on ours or theirs. JGit's `LfsPointer` throws on an id that isn't hex,
    which counts as not a pointer;
  - `Binary`: the `merge` attribute unset or `binary`, or `RawText.isBinary` on each whole version, as JGit's merge
    reads them;
  - `TooLarge`: text over `MAX_RESOLVER_TEXT_SIZE` (10 MB), or whose merge took longer than
    `MAX_RESOLVER_COMPARE_TIME` (2 s), with a `TextLimit` that says which. Below 10 MB, a pick, Undo and switching
    layouts took under 100 ms. Dense changes, as in a lock file, make the diffs take time that grows with the square
    of the size: 16 s for a 10 MB lock file, and minutes past it;
  - then `Text`: the merge, and the working file's check.
- `textMerge` (`TextMergeChunks.kt`) merges with JGit's `MergeAlgorithm` and `diff.algorithm`, read as `ResolveMerger`
  reads it, through `GitCompatibleConfigGetter` (`mergeDiffAlgorithm`, histogram for a value that git refuses too), so
  the conflicts are the ones that Leaf's merges write.
  - JGit's chunks give their lines in one version only. So `mergeParts` walks the two diffs with `MergeAlgorithm`'s
    own comparisons (`<` for an edit alone, `>=` to join edits), and each part takes JGit's chunks, which must fit
    (`IllegalStateException` otherwise). Every `TextMerge.Chunk` has its lines in the base, ours and theirs.
  - JGit cuts a conflict's base by the lines alike at its start and end, which gives `[1,-1)` with an empty base: it's
    clamped. Myers can give two edits of one side that touch; such changes are joined.
  - The diffs are nearly all of the time a merge takes, so `KeptDiffs` keeps the two that JGit's merge computed for
    `mergeParts`, which used to compute them again.
  - With a `timeLimit`, the merge compares lines through `comparatorWithin`, which reads the clock every 1,024 lines
    compared and throws `ComparisonTookTooLong` past it. JGit's diffs can't be stopped otherwise, and compare lines
    all along, so nothing is left running.
  - `TextMergeChunksTest` checks 5,000 random merges per algorithm against JGit's formatter and its OURS and THEIRS
    strategies, and that keeping one side's changes gives that version back byte for byte.
- `resultBytes` (`ConflictResult.kt`) writes each line's own bytes and line ending, from `RawText`, and open conflicts
  with markers as git writes them (`ConflictResultTest` compares with `git merge-file`):
  - CRLF as git's `is_cr_needed` decides (JGit always writes LF), and a line ending added before a marker;
  - `diff3` style for `diff3` and `zdiff3`, and the `conflict-marker-size` attribute (`ConflictAttributes.kt`);
  - JGit's formatter can drop the file's last line ending; this doesn't.
- `scanConflictMarkers` (`ConflictMarkerScan.kt`) counts the working file's conflicts as `git rerere` does
  (`WorkingFileCheck`: `MATCHES`, `NO_MARKERS`, `DIFFERENT`, `MISSING`). git joins and splits conflicts where JGit
  doesn't, so a file nobody edited can count differently from the merge.
- `WriteConflictResultGitAction` writes in place, through a checkout's line ending conversion, with git's labels
  (`conflictLabels`: `HEAD`; the branch merged, or `<id> (<subject>)` and `parent of …`; git stash's `Updated
  upstream`). It writes nothing when the stages changed (`ConflictError.NotConflicted`, `StagesChanged`), when the
  working file changed since loading unless `overwriteChanges` (`WorkingFileChanged`), or when a folder or a symbolic
  link is in the file's place (`NotAFile`).
- Use cases: `GetConflictedFileUseCase`, `SaveConflictResolutionUseCase` (no refresh: the file watcher sees the file)
  and `MarkConflictResolvedUseCase` (refused with `ConflictsLeft` while a conflict is open, then stages with
  `StageEntryGitAction` and refreshes the status). They use `execute`, so the resolver shows their errors itself.
- Tests: `GetConflictedFileGitActionTest` and `WriteConflictResultGitActionTest` use conflicts that git's own merge,
  rebase, cherry-pick, revert and stash leave (`ConflictMerges.kt` writes each side's files), and Save with nothing
  resolved must give back git's file. `ResolvingConflictsTest` runs the use cases in a `TestTab`.

- **The view (step 2):** `ConflictResolver` takes the whole tab, as file history does: `RepositoryOpenViewModel`
  holds `showConflictResolver` and a `ConflictResolverViewModel` (`openConflictResolver`, made through a `Provider`),
  and `RepoContent` shows it in place of the main view. A worktree switch closes it (`closeNow`), after the worktree
  picker asks about changes that aren't saved (`whenConflictResolverLeft`, see Region editing).
  - Entry points: "Resolve…" first in a conflicted file's menu (`ConflictMenuActions.onResolve`), a "Resolve…" button
    in the diff's `ConflictBar`, "Resolve conflicts" before Abort on the banner (`resolveConflicts`, the first
    conflicted file), and double-click on a conflicted file. They go through `StatusAction.OpenInResolver` and
    `RepositoryOpenViewModel.onAction`, which also turns `EntryAction` on a conflicted file into `openConflict` instead
    of staging it with its markers.
  - `openConflict` follows Settings → Conflicts (`AppConfig.ConflictOpener`, `conflict_opener`, built-in by default):
    with the external tool picked, a file it can take (`canOpenInMergeTool`) in a repository with a tool
    (`GetMergeToolUseCase`, `readMergeToolConfig`) goes to `git mergetool`, anything else to the resolver.
  - The banner's button follows the same setting (`conflictsToOpen`, `domain/conflicts/ConflictsToOpen.kt`, Phase 3.6):
    with the external tool picked, every conflicted file that it can take goes to `git mergetool`, one after another
    in path order, in one task (`OpenMergeToolUseCase.inTurn`, `TaskType.ResolveConflictsInMergeTool`), as
    `git mergetool` goes through them in a terminal. The processing screen shows `<tool>: <path> (2 of 3)`.
    - `resolveInTurn` skips a file that has no conflicts any more, or that the tool can't take, as the status was
      older. Any other failure stops it, as `git mergetool` stops when it can't ask "Continue merging other unresolved
      paths?": closing the tool without saving is how the user stops. `NotResolved` and `MarkersLeft` then carry how
      many files it resolved before (`resolvedBefore`), which `ErrorDialog` says.
    - The files that the tool can't take wait for the next click, which opens them in the resolver once none of the
      files left can go to the tool.
    - Tests: `ResolveInTurnTest`, `ConflictsToOpenTest` (domain), and `ResolvingConflictsInMergeToolTest`, which runs
      the files that `conflictsToOpen` picks from a tab's status through a fake tool.
  - The rows come from `columnRows` (`domain/conflicts/ResolverColumns.kt`): one `ColumnRow` per line of a chunk's
    tallest column, fillers in the others. `arrowFor` and `taking` are the arrows: ▶ and ◀ take a side; once one is
    taken, the other side's adds after it. A gutter's buttons go one a row from the chunk's first, those left over on
    its last (`gutterButtonsOnRow`), and a resolved conflict's × (open it again) where the side taken had its arrow
    (`reopensFrom`): two stacked on one row made it a button taller than its line (found in the manual run,
    2026-10-15). A button is still 4 px over a line, as the first row of every change is.
  - The view model follows the status (`afterStatus`): it stays on the shown file once that stops being conflicted,
    until the user opens the next one (below), and says "All conflicts resolved" when none is left, or closes when
    nothing was resolved here. Leaving a file with changes that aren't saved, picks or lines typed, asks in a strip
    (`ResolverPrompt`). Save's `WorkingFileChanged` gives Reload or Keep mine.
  - A shown file that stops being conflicted gives `AfterStatus.Resolved(next)`, and the view model sets
    `ConflictResolverState.handOff`. The view dims the file (`PAUSED_ALPHA`), which scrolls but takes no clicks
    (`takingNoClicks` consumes presses in `PointerEventPass.Initial`), shows "✓ Resolved" after the file's name and
    one "Next file" where Mark resolved was, so the pointer stays put: in the toolbar, or on the choice card picked.
    `HandOffStrip` only says what Cmd+Enter opens. `nextFile`, or `markResolved` again (Cmd+Enter), loads it. Choice
    cards dim themselves, all but the card's Next file. While
    paused, picks, editing, Undo, Save and the panels' actions do nothing, and leaving doesn't ask about unsaved
    picks: the file was written and staged.
  - While the next file loads, the view keeps the last one (`LastLoaded`), fading it out under `LoadingCover`, which
    takes the pointer and says "Loading…" after 400 ms; the next one fades in.
  - Keys: the tab's handler sends Cmd+S (Stash elsewhere) and Esc to the resolver while it shows; the view handles
    Cmd+Enter (Mark resolved), F7 / Shift+F7, ← and → on choice cards, and while no part is edited Enter (edit the
    current conflict), Cmd+Z and Shift+Cmd+Z (Ctrl+Z, Ctrl+Shift+Z and Ctrl+Y elsewhere) itself, so `Keybinding.kt` is
    unchanged. The view takes the focus when it opens, so `RepositoryOpenPage` gives it back to the tab whenever
    `showConflictResolver` turns false, however the resolver closed. Without that, the tab's shortcuts did nothing
    until a click.
  - Colours come from the theme (`primary` for ours, `conflictFile`, `addFile`), and a fixed purple for theirs.
  - The conflicts that three panes can't show get a card per side (see Choice cards).
  - Tests: `ConflictResolverTest` renders `ConflictResolverContent` from a state and clicks it, `ResolverColumnsTest`
    (domain) the rows and arrows, `ConflictResolverStatusTest` `afterStatus`. The view model itself was run against a
    real repository through the Dagger graph in a temporary harness (see Offscreen UI checks), not by a kept test.
- **The Stacked layout (step 3, `ResolverStackedView.kt`):** ours and theirs on top, the result below at the full
  width, with a handle between them (45% for the top by default, kept in the app singleton `ConflictResolverSession`
  until Leaf quits, not saved).
  - The switch: the toolbar's Columns and Stacked icons, and Settings → Conflicts → "Resolver layout". Both write
    `AppConfig.ConflictResolverLayout` (`conflict_resolver_layout`, Columns by default), which the view model reads.
  - Rows: `sidesRows` and `resultRows`, next to `columnRows`. The result gets one filler row for a chunk with no line
    in it (deleted lines, an open conflict's placeholder), so that every chunk has a place in both lists. Chips stand
    in for the arrows: Take ↓, Add ↓, Taken (`dropping` takes that side's lines out) and Applied or Apply.
  - The lists of both layouts are hoisted (`ResolverLists`), so a switch keeps the place: the chunk and the row of it
    at the top (`ChunkPlace`, `placeOf`, `rowOf`). The top pair follows the result's place through a `snapshotFlow`,
    except while `ResolverLists.pinned` says the view moved to a conflict.
  - The follower scrolls with `requestScrollToItem`, applied at the next layout. `scrollToItem` lays out at once, and
    throws "performMeasureAndLayout called during measure layout" when the collector runs during a layout, as it does
    in an offscreen scene, whose effects run inline. That exception killed the follower without failing anything.
- **Widths and long lines:** the Columns layout's gutters and the file list's edge are drag handles (`dragHandle`,
  `ColumnShares` in `domain/conflicts/ResolverSizes.kt`), kept in `ConflictResolverSession` until Leaf quits. "Wrap
  lines" in the toolbar turns wrapping off, and writes the setting "Wrap long lines" in Settings → Conflicts
  (`AppConfig.ConflictResolverWrapLines`, `conflict_resolver_wrap_lines`, on by default), which the view model reads.
  - Without wrapping, `LineText` (`ResolverSideways.kt`) lays each line out on one row through `UnwrappedLine`
    (`ui/components/SidewaysScroll.kt`, shared with the diff pane since 2026-10-21) and its `UnwrappedNode`, which
    measures it with an unbounded width and places it `SidewaysScroll.offset` to the left, so scrolling only places
    the lines again. It answers intrinsic heights for an unbounded width: the rows' `IntrinsicSize.Min` asks with the
    column's width, and DiffText would report its wrapped height, making each row as tall as wrapped text.
  - `scrollsSideways` takes sideways swipes and Shift with the wheel in `PointerEventPass.Initial`, before the lists,
    and consumes them. `FitSideways` sets how far it goes from the longest line, measured once per merge.
  - Tests drive the handles and the wheel with `ImageComposeScene.sendPointerEvent` (`drag`, `doubleClick` in
    `ConflictResolverTest`). A drag's deltas start past the touch slop, but `draggable` hands over the whole movement.
- **Focus:** the toolbar's last button and ⇧⌘F (Ctrl+Shift+F elsewhere, `isFocusShortcut`) hide everything around the
  resolver: `RepositoryOpenPage` leaves out its toolbar (`Toolbar`), the operation banner and the bottom bar, and hides
  `App`'s tabs through the fork-only `LocalAppChrome` (`ui/AppChrome.kt`, a flag that `App.AppTabs` reads). On macOS the
  title bar stays, empty, as it holds the window's buttons. The resolver hides its file list, and the toolbar's file
  name becomes a menu of the files (`FileMenu`), followed by "2 of 3 files" (`FileCounter`, the files resolved here
  first). Esc goes to `ConflictResolverViewModel.escape`, which leaves Focus before closing. Kept in
  `ConflictResolverSession`.
  - Semantics actions run even on a disabled item, so tests check `SemanticsProperties.Disabled` rather than clicking
    it. A clickable node merges its children's text into its own config in the merged tree that `semanticsOwners`
    gives.
- **Region editing (step 4, `ResolverEditor.kt`, `domain/conflicts/ResolverEditing.kt`):** one part of the result at a
  time turns into a `BasicTextField` in place of its rows, in both layouts. A part is a chunk: the view model cuts runs
  of unchanged lines into chunks of `MAX_PART_LINES` (200) when it loads a file (`inParts`).
  - Starting: a double-click on the result's line, the Edit button that the pointer over a line shows
    (`EditableRow`), "Edit these lines" in the result's menu, or Enter for the current conflict
    (`ConflictResolverViewModel.startEdit`, `editCurrentConflict`). The caret goes to the end of that line.
  - The field starts from the lines that the result shows, or the base's for an open conflict, as Meld, IntelliJ and
    VS Code do (`editStart`). `LineFormat` writes the text back: in the part's charset (UTF-8 when its lines are, else
    ISO-8859-1, which keeps every byte), with its line ending, and without the last one where the file ends without
    one. Characters that the charset can't hold aren't taken (`typeInEdit`). An empty text is no line.
  - `TypedLines` hold the bytes, equal by content. `Chunk.Unchanged.edited` and `Chunk.Change.edited` replace their
    lines in the result (`CellKind.EDITED`); a conflict's are `ConflictResolution.Edited`, which counts as resolved.
    `resultBytes` writes them, with `TypedLines.lineEnding` for a last line that lines follow. A change's ✓ and ×, a
    conflict's arrows and menu, and `putBack` (unchanged lines' ↺, and the menu) replace them.
  - Finishing (`finishEdit`): Esc (the tab's EXIT branch reaches `escape`, which finishes first), a press anywhere in
    the resolver but the field (`finishingEditOnPressOutside`, after the field notes its own presses in
    `PointerEventPass.Initial`, `EditorPresses`), or anything that changes the merge, saves, moves or leaves. The field
    finishes too when it leaves the composition, as when the layout changes. Scrolled out of sight, it stays: LazyColumn
    keeps the focused item composed, and typing brings it back into view. A text that didn't change leaves the part as
    it was, so an open conflict stays open. The view takes the focus back when editing ends.
  - Undo and Redo (`ResolverHistory`, the toolbar's two icons and the keys) go through the merges before each pick and
    finished edit of the file shown, 500 at most, and start over when a file loads. While a part is edited, its field
    has the keys and undoes the typing. A step out of sight scrolls into view (`revealChunk`).
  - The list stays still (`EditorPlace`, one per list in `ResolverLists`): rows are keyed by chunk and row
    (`rowKey`), so LazyColumn keeps its first item by key while a part's rows turn into one item and back
    (`listItems`). When the list's top is inside the part, the field is keyed as that row and moved once laid out for
    the row's line to stay where it was, and finishing puts the line at the top back as a row.
  - Columns: `EditorRowLayout` makes the item as tall as the field or a side's lines, and the others get one filler.
    Line numbers are placed at the field's lines (`EditorLineNumbers`). Tabs show as four spaces (`TabsAsSpaces`), as
    `DiffText` shows them, and code in its colours (`EditorColours`, see Blame's and the conflict resolver's colours;
    plain past `MAX_COLOURED_EDIT_CHARACTERS`). Without wrapping, the field doesn't wrap, scrolls with `SidewaysScroll` (its
    `editorWidth` lets the longest typed line be reached), and keeps the caret in sight.
  - **Opening a file that was saved** (`ResumedMerge.kt`, `resumedFrom`): `GetConflictedFileGitAction` cuts the merge
    into parts, converts the working file as `git add` would (`checkinLineEndings`, through JGit's input stream: its
    output streams only convert for a checkout), and picks out the state that Save wrote. First a state of picks
    alone, matched part by part against the file's lines (`pickedFrom`, every way through, 64 at most, as picks with
    the same lines can write other line endings; a loop, as a recursion per part overflowed the stack with a lock
    file's thousands of parts). Otherwise each conflict still open anchors at its block of markers,
    the stretches between them are diffed with what the merge writes untouched, and each part takes the lines that
    the diff maps to it: a pick that gives them (`pickOf`), or lines typed. Lines inserted where a pick meets unchanged
    lines go to the unchanged lines. The state is kept only when it writes the file again byte for byte, and the
    conversion back gives the file; otherwise the merge opens as before (`MATCHES` while the markers count the same,
    else `DIFFERENT`). A file without markers still gets the No conflict markers panel.
  - Unsaved changes: `ConflictResolverViewModel.hasUnsavedChanges` counts typing that isn't finished. Closing the tab
    (`AppViewModel.closeTab`, through `RepositoryTabViewModel.whenConflictResolverLeft`), the worktree picker's switch
    and opening another repository in the tab ask in the resolver's strip first (`ResolverLeave.Then`).
  - **Quitting** (`ui/QuitRequests.kt`, `ui/dialogs/QuitDialog.kt`): closing the window, and on macOS Cmd+Q, Quit in
    the app menu and the Dock, and logging out go through `AppViewModel.quit`. When a tab's resolver has changes that
    aren't saved (`unsavedFile`), `QuitDialog` asks first ("Quit Leaf?", each file and its tab): Save and quit
    (Enter), Discard and quit, or Cancel (Esc). Save and quit saves the files one after another (`saveBeforeQuit`); one
    that fails stops the quit and selects its tab, whose strip says why. A quit asked for while another waits for its
    answer or its saves is left to that one.
    - On macOS, the JDK's default quit handler exits at once (`System.exit`), without the window's close request. So
      `App.kt` installs its own (`Desktop.setQuitHandler`), which answers `cancelQuit()` when the user stays: a logout
      stops, as with TextEdit. Leaf comes to the front, un-minimized, while the dialog shows. Cmd+Q now clears Leaf's
      temp files too, as the close button already did.
  - Tests: `ResolverEditingTest` (domain), `ResolverEditingBytesTest` (data: 2,000 random merges, CRLF and ISO-8859-1
    included, where editing a part without changing it writes the same file, and 2,000 random saved states, which
    come back from their bytes), the saved files in `GetConflictedFileGitActionTest` (`core.autocrlf` included), and
    the editing tests in `ConflictResolverTest`. The view model, with the keys, was run against a real repository in a temporary harness.
- **Choice cards (step 5, `ResolverChoiceCards.kt`, `ConflictPreviews.kt`):** a conflict that three panes can't show
  (`ConflictedFile.hasChoiceCards`) shows what happened, then a card per side, ours left and theirs right. A click on a
  card, or ← and →, picks it (`ConflictResolverViewModel.pick`, a `ChoicePick` in `ResolverFile.Loaded.pick`); Mark
  resolved (Cmd+Enter, or the button on the card picked; the toolbar has none for cards) stages it through
  `ResolveConflictUseCase`, with no dialog, as picking stages nothing. Once resolved, the card's button is Next file,
  in the same place. The toolbar's Base adds the base's card (`showsBaseCard`), except where one side deleted the file.
  A resolved file takes no picks.
  - `GetConflictedFileGitAction` reads `ConflictedFile.preview` (`conflictPreview`, models in
    `domain/models/ConflictPreview.kt`); a failure there is logged and leaves it null, as the choice doesn't need it.
    Each version is a `VersionPreview`: a file's size, its lines for text too large to merge (`TooLarge`), and its
    bytes for an image (`PREVIEW_IMAGE_TYPES`, by extension, up to `MAX_PREVIEW_IMAGE_SIZE`, 16 MB), which the card
    decodes off the UI thread; a link's target and whether it resolves from the link's folder; a submodule's commit,
    named from the submodule's repository (`SubmoduleWalk.getSubmoduleRepository`), with which contains the other and
    its checkout (`SubmodulePreview`); a Git LFS pointer's object, downloaded when the store has it with the
    pointer's size (`lfsVersion`, `LfsStore.find`, see One LFS store), which the card can download (below).
  - One side deleted the file: Keep stages the working file as it is (`keepWorkingFile`), as `git mergetool`'s
    "modified" does, so edits since the merge stay. The card's diff (`keptChanges`, git's hunks with 3 lines of
    context, at most `MAX_PREVIEW_LINES`, 300) is the working file's, converted as `git add` would (`checkedIn`), and
    `workingFileEdited` says when it isn't the side's version any more. A diff that takes longer than
    `MAX_RESOLVER_COMPARE_TIME` is left out. With a `filter` attribute
    (`ConflictFileAttributes.filtered`), the working file isn't the blob's bytes, so the diff is the blob's.
  - "Open in the default app" (binary files and downloaded LFS objects): `OpenConflictVersionUseCase` has
    `WriteConflictVersionGitAction` write the stage's blob, or its LFS object, to `<app data>/tmp/<id>_<name>`, moved
    into place, then opens it as the diff pane opens an image.
  - **Downloading an LFS object (decided 2026-10-15):** a card whose object isn't in the store has "Download 4.2 MB"
    (`LfsDownloadRow`), which downloads that object alone with the built-in LFS client (`DownloadLfsVersionUseCase`,
    `DownloadLfsVersionGitAction`), then reads the version again (`lfsVersion`): the image, or "Open in the default
    app". Nothing downloads without the click, as LFS servers can be slow or metered.
    - The server is the checkout's (`IGetLfsUrlGitAction`, the app's `GetLfsUrlGitAction`), from the remote that
      git-lfs picks: a rebase's HEAD is detached, so `remote.lfsdefault`, the only remote or `origin` (see The built-in
      LFS client's server). Not git-lfs: it has no command that fetches one object, and `git lfs fetch` takes a
      commit, which a revert's or a stash's side isn't on the remote.
    - `ConflictResolverViewModel.downloadLfsObject` keeps the downloads by object id in
      `ConflictResolverState.lfsDownloads`: `Running` with the bytes received (`LfsRepository.downloadObject`'s
      `onProgress`) and Cancel, or `Failed` with the error in the card and Try again. One that ends well leaves the
      map, and the shown file's versions of that object take the new preview (`withLfsVersion`), so the pick stays. A
      download goes on when another file opens. Closing the credentials dialog puts Download back
      (`LfsError.CredentialsDenied`, `lfsDownloadFailure`).
    - It runs with `execute`, without the processing screen: the card shows its progress and its failure.
    - `FetchLfsObjectGitAction` (`data/git/lfs/`) downloads one object for the card and for `LfsSmudgeFilter`:
      `git-lfs-authenticate` for an SSH server, the batch API, then `DownloadLfsObjectGitAction`. The batch API's
      refusal of the object (`LfsObject.error`, such as `404 Object does not exist`) is `LfsError.ObjectRefused`; the
      smudge filter used to skip the download then, and fail reading a file that wasn't there. Exceptions (ssh's, an
      unknown host) are `LfsError.RequestFailed`. `LfsObjectDownloadError` carries them as a `GitError`.
  - **Renamed on both sides (`RenamedFiles.kt`, `ConflictContent.Renamed`, `RenamedFile`):** git records the old name
    at stage 1 alone, ours' new name at stage 2 alone and theirs' at stage 3 alone, and writes the same merged blob at
    both new names. `renamedFiles` pairs the new names by that blob (a blob that two pairs share stays out), and the old
    name by content (JGit's `RenameDetector`, at git's 50%, through `IndexEntryChange`, as JGit keeps
    `DiffEntry.add` and `delete` to itself), or as the only one left. `GetConflictedFileGitAction` opens any of the
    three paths as one `ConflictedFile` under the old name; the view model reads the groups with each status
    (`GetRenamedFilesUseCase`) and lists each once (`ResolverFileEntry.renamedTo`, `a.txt → b.txt, c.txt`).
  - The cards are the new names and "Keep both names" (`ChoicePick.BOTH`, `pickBothNames`).
    `ResolveRenamedFileGitAction` runs `git rm` on the old name and a new name not kept, and `git add` on a name kept
    (checked out from its side first when its working file is gone). A name kept whose working file has conflict
    markers (`hasConflictMarkers`, any length: git's are eight characters there) gets the stages of a content conflict
    instead, through `git update-index --index-info`: the base from the old name, ours from HEAD, theirs from the
    commit applied (`theirsCommit`: `MERGE_HEAD`, `CHERRY_PICK_HEAD`, or the commit a rebase replays). Its working file
    is written again with the resolver's markers (`writeMergeResult`, Save's writer) unless it was edited since, and
    the view model opens it next (`follow`). Without theirs' commit (a revert, a stash), Mark resolved waits
    (`renamedContentUnknown`, `ConflictError.RenamedContentUnknown`), and markers fixed by hand are staged as they are.
  - Other conflicts at several paths (`ConflictContent.OtherPaths`, such as `d~HEAD` for a file against a folder) get a
    card per side, as a deleted file does: the side with a file keeps it there (`keepWorkingFile`), the other leaves it
    out.
  - Tests: `ConflictPreviewsTest` (data: each kind from real merges, a submodule's repository, the LFS store, CRLF and
    filters, and the hunks against git's), `RenamedFilesTest` (pairing, conflicting content, the stages written, a
    stale group), `WriteConflictVersionGitActionTest`, Keep in `ResolveConflictGitActionTest`, `FileSizesTest`, and the
    cards in `ConflictResolverTest`. The view model, with the keys and the cards' buttons, was run against a real
    repository with one conflict of each kind, two renamed files and a file against a folder, in a temporary harness.
  - Tests of the download: `DownloadLfsVersionGitActionTest` (data: a `FakeLfsServer`, and a stand-in for
    `IGetLfsUrlGitAction`), `LfsDownloadsTest` (app), and the cards' states in `ConflictResolverTest`. The view model
    downloaded from a local LFS server through the Dagger graph in a temporary harness.
- **Words marked (step 6, `domain/conflicts/ChangedWords.kt`, `ResolverWords.kt`):** the rows mark the words that each
  side changed inside its lines, against the base, in a stronger shade of the line's colour (`CellKind.markColor`). The
  result's lines keep the marks of the side that they come from; lines typed and the base's lines get none, nor does a
  line changed whole.
  - `changedWords` diffs a chunk's words (runs of letters, digits and `_`, runs of spaces, other characters alone) with
    JGit's histogram diff, and joins the words alike between two changes when they're on one line and no longer than
    either change (diff-match-patch's semantic cleanup). A chunk of more than `MAX_COMPARED_WORDS` (2,000) gets none.
  - `ChangedWords` keeps them per chunk and side, the first time that a row asks, for as long as the file is shown
    (each layout remembers one by the merge's texts). The cells take it as a parameter, not a `CompositionLocal`: the
    lists scroll from a `LaunchedEffect`, which in an offscreen scene lays them out before the composition is applied,
    and a local changed in it threw "pending composition has not been applied", which froze the view.
  - Marks go through `DiffText`'s `MatchLine` (`LineMarks.matchLine`), whose inserted text takes `insertedColor`.
  - Tests: `ChangedWordsTest` (domain), the marks of each cell in both layouts and the field's colours in
    `ConflictResolverTest`, and `EditorColoursTest`.

**Linked worktrees (fork-only, `data/git/worktrees/`, models in `domain/models/Worktree.kt`):**
- `GetWorktreesInfoUseCase` returns a `WorktreeList`: the base branch, and for each worktree its `Worktree` entry,
  its `WorktreeStatus`, how it compares to the base, and the time of its last commit. It runs at most 4 worktrees'
  git processes at once. A part that fails for one worktree is left null.
- The git actions (`GetWorktreesGitAction`, `GetWorktreeStatusGitAction`, `GetAheadBehindGitAction`,
  `GetWorktreeBaseBranchGitAction`, `SaveWorktreeBaseBranchGitAction`, `GetCommitTimesGitAction`) are bound in
  `WorktreeGitActionsModule`, with `GetCommonGitDirGitAction` (JGit's `commonDirectory`, for the file watcher).
- **Base branch** (`WorktreeBaseBranch`): the worktrees are compared to the branch chosen for the repository, local or
  remote (`refs/remotes/origin/main`), or else to the automatic one: the branch `origin/HEAD` points to, then `main`,
  then `master`, as local branches.
  - The choice is `worktrees.baseBranch` in `<common git dir>/leaf` (`WorktreeBaseBranchConfig`), a full ref, so every
    worktree's tab shares it. No key means automatic, and a value outside `refs/heads/` and `refs/remotes/` counts as
    automatic.
  - It's read on every worktree refresh, not kept in the view model: a choice made in one tab reaches the others with
    their next refresh. `SetWorktreeBaseBranchUseCase` saves it and refreshes only the list (`DataToRefresh.WORKTREES`).
  - A chosen branch that doesn't exist (deleted, renamed outside Leaf, pruned) stays chosen, and the worktrees are
    compared to the automatic one until a branch of that name exists again. Deleting it in Leaf doesn't clear it.
    Renaming it in Leaf moves the choice to the new name (`RenameBranchGitAction`), as git moves `branch.<name>`
    config.
  - Chosen from the Worktrees section header's button (back to Automatic) and from a branch's right-click menu, in the
    side panel and the log. Both are left out while the repository has only one worktree
    (`WorktreeList.baseChoice()`); its row is still compared to the base.
- The output parsers are in `WorktreeParsers.kt`, with fixtures from git 2.54 in `WorktreeParsersTest`.
- `Worktree.branch` is a full ref, as in `Branch.name`. `git worktree list` works from any git dir, a linked
  worktree's included.
- `Worktree.rebasingBranch` and `bisectingBranch` name the branch that a detached worktree rebases or bisects from,
  which `git worktree list` doesn't tell. `GetWorktreesGitAction` reads them from the worktrees' git dirs
  (`worktreeHeads` in `BranchWorktrees.kt`, which the guards read too), matched by canonical folder. Such a worktree
  is compared to the base by that branch, not by the commit it stopped at.
- Each tab keeps the list in `RepositoryDataRepository.worktrees`. `RefreshDataUseCase` refreshes it last, with ALL,
  BRANCHES, LOG or STATUS (`refreshesWorktrees`), and alone with WORKTREES, through the tab's
  `WorktreesRefreshRunner` (`ConflatedRunner`): one refresh at a time, and calls that come meanwhile share the next
  one. The file watcher and a poll keep it up to date with the other worktrees (see Refresh).
- The side panel shows the list (Worktrees section) and marks the branches that worktrees use (see Sidebar and branch
  list).

**Worktree actions (fork-only, Phase 3, `docs/fork/worktree-lifecycle.md`):** creating, removing, discarding, pruning,
locking and unlocking worktrees, and merging and rebasing their branches, run the git CLI, and their dialogs show the
commands.
- An action is a list of `WorktreeStep`s (`domain/worktrees/WorktreeSteps.kt`): a git command and the folder it runs in
  (`Git`), switching the tab (`SwitchTab`, or only when a command before it stopped at conflicts with
  `onlyIfStoppedAtConflicts`), copying gitignored files into a new worktree (`CopyFiles`), or writing a squash merge's
  message (`WriteSquashMessage`).
  - The dialog shows the list (`WorktreeCommands`, from `shellLines`): a `cd` each time the folder changes, the commands
    quoted as a shell reads them, the home folder as `~`, and other steps as comments, so the lines can be pasted
    into a terminal.
  - `RunWorktreeStepsUseCase` runs the same list on confirm, as a foreground task. It stops at the first failure,
    whose `GitCliError.CommandFailed` names the command, and refreshes even then. `RunGitCommandGitAction` gives git
    no time limit, and runs a command that may check out or stage files through `GitCliRemoteCommand`, with Leaf's LFS
    filter and Cancel (see Leaf's LFS client as git's filter, Local commands). `runSteps` runs them inside another task
    (`CreateWorktreeUseCase`).
  - A merge or a rebase (`Git.mayStopAtConflicts`) that stops at conflicts doesn't stop the steps: the task ends as one
    that stopped at conflicts (`stoppedAtConflicts`). git exits with 1 for conflicts, but also when it refuses a squash
    merge or a rebase (a plain merge refuses with 2), so only exit code 1 with unmerged paths
    (`git ls-files --unmerged`) counts.
  - The commands run in the main worktree, and name a worktree relative to it when it's inside or next to it
    (`pathArgument`: `../leaf-agent1`, `.claude/worktrees/a1`), and absolute otherwise.
- **Remove and Discard** share `RemoveWorktreeDialog`. When it opens, `GetWorktreeRemovalUseCase` reads again what
  removing would lose (`WorktreeRemoval`), as the list may be stale:
  - the worktree's status;
  - its last change (`GetWorktreeActivityGitAction`): the newest of its git dir's `index`, `HEAD` and `logs/HEAD`,
    and of the files `git status` lists. A change in the last 5 minutes warns that an agent may still be working in
    it;
  - whether its branch is merged into the base (`GetBranchMergedGitAction`): its tip is in the base, or
    `git merge-tree --write-tree <base> <branch>` gives the base's tree, so a squash-merged branch counts as merged.
    git before 2.38 only gets the first test. The merge's tree is written to the object database, unreferenced.
- **Remove** asks for what loses work:
  - "Delete its uncommitted changes too" (`--force`) for a worktree with changes, or whose status couldn't be read;
  - "Remove it although it's locked" for a locked one, which runs `git worktree unlock` first. git's own override,
    `--force --force`, would also delete changes made after the dialog checked;
  - "Also delete the branch" adds `git branch -D`. Not `-d`, which checks HEAD or the upstream rather than the base,
    and fails for a squash-merged branch. The base branch, or the local branch of a remote base, is never offered.
- **Discard** always forces and deletes the branch, and asks a second time ("Discard anyway") when that loses work:
  changes, or a branch not merged into the base (`RemoveWorktreeState.onConfirm`).
- **The tab's own worktree:** removing it switches the tab to the main worktree first. `SwitchWorktreeUseCase.switch`
  runs inside another task; `invoke` and `followRemovedWorktree` launch it as a task of its own.
- **Prune** shows `git worktree prune --dry-run -v`'s lines (git writes them to stderr), then runs
  `git worktree prune`. "Clean up merged worktrees…" removes merged and missing worktrees in one go (see Cleaning up
  merged worktrees). **Lock** asks for an optional reason. **Unlock** runs at once, as it loses nothing.
- **Create** (`NewWorktreeDialog`, `NewWorktreeViewModel`) opens from the Worktrees header's "+", the picker's last
  row, a branch's menu (side panel and log) and a commit's menu, with a `NewWorktreeStart`. The log gets it through
  `LocalOnNewWorktree`, so that upstream's composables in between don't change.
  - `NewWorktreeStart.startPoint` (`domain/worktrees/NewWorktreeSteps.kt`) turns it into git's start point: the base
    branch, or the tab's branch or commit without one; `--no-track` for a remote base, `--track` for a remote branch
    picked in a menu. A local branch that no worktree uses can be checked out instead of branched from.
  - `GetNewWorktreeContextUseCase` reads the main worktree, the base, the branches and which worktree uses them, and
    the repository's settings (`WorktreeCreationConfig`: `worktrees.newWorktreeFolder` and
    `worktrees.switchToNewWorktree` in `<common git dir>/leaf`). `CreateWorktreeUseCase` saves them and runs the steps.
  - The folder is `<repo>-<branch>` (`/` as `-`) next to the main worktree or in the chosen folder
    (`newWorktreeFolder`), shown with the home folder as `~` (`abbreviateHome`, `expandHome`). git checks the branch
    name as it's typed (`CheckBranchNameGitAction`, `git check-ref-format --branch`, which must print the name back:
    it expands `@{-1}`).
  - **`.worktreeinclude`** (`GetWorktreeIncludeGitAction`), the file that Claude Code, Codex and Conductor read: in the
    main worktree, gitignore syntax. git picks the files: `git ls-files --others --ignored --exclude-from=<file>`
    lists the untracked files that its patterns match, and `git check-ignore --stdin` keeps those that git ignores.
    A nested worktree comes as its folder, with a final `/`, and is skipped. `CopyWorktreeFilesGitAction` never copies
    a link, over an existing file, or out of either worktree. Without the file, the dialog explains it and creates
    one (`CreateWorktreeIncludeGitAction`, `WORKTREE_INCLUDE_TEMPLATE`), and it reads the file again when Leaf's
    window gets the focus back.

**Reviewing a worktree (fork-only, Phase 3.3):** "Review changes" in a worktree row's menu shows, in place of Files
changed, what the worktree's branch would bring into the base: the commits and the changed files, as
`git log base..branch` and `git diff base...branch` show them. It's offered for a worktree on a branch other than the
base (`branchToReview`, `domain/worktrees/WorktreeReview.kt`). Since 2026-10-21 it is one kind of comparison
(`ComparisonViewModelExtender.openReview`, a `ComparisonTarget` with `reviewedWorktreePath`), with A the base and B the
worktree's branch, so the next section covers it: the pane, the full view, the switch, the swap, the refresh. What is
its own:
- It keeps its order, and asks for "Since they split" whatever the relation, which is the review's question: a branch
  that the base already has says "No changes: a merge would change no file.".
- Ending it (Esc, the close button) selects again what was selected before it opened, where a comparison selects A.
- The worktree's uncommitted changes aren't in it, as a merge leaves them out. A line under the files counts them,
  from the worktree list's status, with a link that switches the tab to the worktree, or shows the tab's own
  (`ComparisonAction.ShowUncommittedChanges`).

**Comparing two commits or branches (fork-only, upstream issues 206 and 283, 2026-10-21, `docs/fork/compare.md`,
`domain/compare/CompareRules.kt`, `ui/compare/`):** ⌘-click (Ctrl-click on Windows and Linux) on a second log row, or a
menu item, compares two commits, branches or tags: the commits that each has and the other lacks, and the files that
differ. It shows in the right pane next to the log, in place of Files changed, and a file opens in a full view of the
whole tab. The entry points, the default modes, the A and B labels and the layout (1c, of three) were approved with the
user on 2026-10-21, from mockups (Claude Design, "Leaf compare commits and branches").
- **The git action** (`GetComparisonGitAction`, `data/git/compare/`, through `IGetComparisonGitAction` and
  `GetComparisonUseCase`; it replaced `GetBranchComparisonGitAction`): JGit, as it only reads, inside
  `PartialCloneFetch.retryingMissing`. A side is a full ref or a commit id, read as `<side>^{commit}`, so a tag is its
  commit; a side that doesn't resolve is an error that names it ("feat/x doesn't exist."). It returns a `Comparison`
  (`domain/models/Comparison.kt`):
  - the merge base (`RevFilter.MERGE_BASE`; with several, as after a criss-cross merge, the first that JGit finds, as
    git takes one);
  - the commits that only B has and that only A has, as `git log A..B` and `B..A` list them, oldest first: the newest
    `MAX_COMPARED_COMMITS` (1,000) of each, and the count of all;
  - how the histories meet (`ComparisonRelation`, from `comparisonRelation`): `SAME`, `A_IS_ANCESTOR`,
    `B_IS_ANCESTOR`, `DIVERGED`, or `UNRELATED` (no commit in common, as with an orphan branch);
  - the changes of the mode asked for, by path, with moved files as renames (`diffWithRenames`, see Renames in file
    lists). A file opens in the diff pane as a commit's file does (`DiffType.CommitDiff`): both sides are read by blob
    id.

  It does what it's asked, as git does: "Since they split" without a merge base lists nothing, as git refuses `A...B`.
  The worktree merge dialog reads the commits that a branch brings with it too (`GetWorktreeMergeUseCase`).
- **The two modes** (`ComparisonMode`): `SINCE_SPLIT`, "Since they split", from the merge base's tree to B's
  (`git diff A...B`, what merging B would bring), and `ALL`, "All differences", from A's tree to B's (`git diff A B`),
  where what A did since they split shows as if B had undone it.
  - A comparison starts in "Since they split" when both sides are branches (two branch tips, a branch's menu, the
    review), and in "All differences" otherwise: two commits, a commit or a tag against the current branch
    (`defaultMode`).
  - The switch shows only for sides that diverged (`showsModeSwitch`). When A is B's ancestor, the merge base is A and
    both modes list the same files. When B is A's ancestor or the histories share no commit, "Since they split" would
    list nothing, so the comparison shows "All differences" (`modeToShow`). The review is the exception, above.
  - The mode belongs to the comparison: not saved, kept by a swap, back to the default when another comparison starts.
- **The sides** (`CompareSide`, in `CompareRules.kt`):
  - A `Branch` (a full ref) follows its branch: the comparison is read again when the branch's tip moves in the tab's
    branch data, local or remote, as the review did when an agent committed, and its badge moves to the new tip. A
    refresh that leaves the tips where they were reads nothing, and the last comparison stays on screen while the next
    loads.
  - A `Commit` stays where it is, named by the tag it came from (`tag`) or by its short id.
  - ⌘-click takes the row's first branch in its chips' order (`compareSideOf` over `logRefs`: the current branch, local
    branches that another worktree uses, other local branches, then remote ones), leaving out a detached HEAD, or else
    the commit, named by its first tag. A menu item takes what it names, and the current branch, or the commit of a
    detached HEAD.
- **Which is A:** the ancestor, when one contains the other, however the comparison started, so that the changes read
  forwards, from the older snapshot to the newer.
  - Before git has compared them, ⌘-click and "Compare with selected" put the older commit first by commit date
    (`inPickedOrder`; equal dates keep the order picked), and "Compare with main (current)" puts the current branch
    first, so that a branch's comparison reads as what merging it into main would bring.
  - A new comparison's first read settles it (`orderSettled` in the view model's `Active`): when B turns out to be A's
    ancestor (`putsAncestorFirst`: a clock that was wrong, a date set by hand, a current branch that is newer), the
    sides turn around and are read again, and when the relation calls for the other mode, that mode is read. That first
    result never shows.
  - After that only the swap button changes the order. It flips the known relation (`ComparisonRelation.swapped`), so
    it reads the right mode at once. The review starts settled, with the base first. The same commit twice compares
    nothing.
- **State** (`repositoryopen/ComparisonViewModelExtender.kt`, which replaced `WorktreeReviewViewModelExtender`;
  `RepositoryOpenViewModel.comparisonState`): a `ComparisonTarget(a, b, reviewedWorktreePath)`, started by
  `comparePicked(PickedSide, PickedSide)` (⌘-click and "Compare with selected"; a `PickedSide` is a side and its
  commit's date), `compareWithCurrent(current, other)` (the menus) and `openReview`. `pick` is ⌘-click while comparing.
  - `ComparisonState` has the target, the mode shown, whether it reads, the comparison (the last one of the same sides
    and mode stays on screen while it's read again), the error, `aCommit` and `bCommit` (where the sides are now, which
    the log marks), the file rows, `isFullView` and the reviewed worktree. The view sends `ComparisonAction`s
    (`SelectEntry`, `OpenFullView`, `LeaveFullView`, `SetMode`, `Swap`, `ViewStateChanged`, `TreeDirectoryToggle`,
    `TryAgain`, `End`, `ShowUncommittedChanges`).
  - As the review did, it sets the selection to `SelectedItem.None` while it's shown, rather than being a
    `SelectedItem` of its own, which upstream's code handles in many places. Selecting anything else (a plain click in
    the log, anything in the side panel) ends it without selecting, and so does a switch of the tab's worktree. Nothing
    of it is kept across restarts.
  - Ending it with Esc or its close button selects A, at the commit it is at now (`selectionFor`: the commit in the
    loaded log, a stash as a stash).
  - A read that fails, such as a branch side deleted or renamed outside Leaf, shows its error in place, with Try again,
    until the user acts, not as a toast.
- **⌘-click in the log** (`ui/log/LogComparison.kt`, `ui/log/Log.kt`): a row's click reads the window's modifiers when
  it happens (`LocalWindowInfo`, so that pressing a key recomposes nothing). `isCompareClick` is Meta on macOS, where
  Ctrl-click is the right-click, and Ctrl elsewhere, and `commitRowClick` makes the click `LogAction.CommitPicked`
  rather than `CommitSelected`.
  - `RepositoryOpenViewModel.pickCommit` compares the row with what is selected: a commit row, a branch picked in the
    side panel (the branch), or a tag (its commit, named by the tag). With nothing selected, the uncommitted changes, or
    the row itself, it selects the row as a click does. While comparing it goes to `pick`: ⌘-click on A or B drops that
    side and selects the other as one commit, and on another row it replaces B.
  - A stash row compares like a commit, the snapshot it saved. ⌘-click on the uncommitted changes' row does nothing
    while comparing (`uncommittedRowClick`): comparing with the working tree comes later.
  - Both sides' rows are drawn as selected, with a badge before their chips (`CompareRowBadge`), whose tooltip names the
    side and says that ⌘-click leaves it out. The badge starts 8 dp in, clear of the column's divider, and takes the
    place of the chips' start padding (`LogRefChips`' `startPadding`), so a side's chips move 14 dp. `Log` gives the
    rows `LocalLogComparison`, so that upstream's composables in between don't change.
  - The log scrolls to neither row when the comparison starts, as the user just clicked them. Its keys
    (`moveLogSelection`) move on from A, and the selection they make ends the comparison.
- **The menus** (`ui/context_menu/CompareContextMenu.kt`, with the `compare_arrows` icon):
  - a commit row (`logContextMenu`'s `compare`, `CompareMenuItems`, `addCompareItems`), in a group after "Copy commit
    hash": "Compare with selected (5be239a)" while a commit, or a branch or tag in the side panel, is selected, and not
    on the selected row, with "⌘-click" ("Ctrl-click" elsewhere, `compareClickName`) at its right through a new optional
    `hint` of the menu's text entries (`ContextMenu.kt`), and "Compare with main (current)", not on the current branch's
    tip;
  - a branch (`branchContextMenuItems`' `onCompareWithCurrent`), in the side panel and on a log chip, after Merge and
    Rebase, not on the current branch; the remote part of a shared chip (`sharedChipRemoteItems`) for its remote
    branch;
  - a tag (`tagContextMenuItems`), between "Checkout tag's commit" and "Delete tag";
  - "Compare with HEAD (detached)" when HEAD is detached (`addCompareWithCurrent`).

  The chips get the current branch and the callbacks through `LocalCompareWithCurrent`, which the list behind +N gives
  again, closing itself first.
- **The pane** (`ui/compare/ComparisonPane.kt`, which replaced `ui/WorktreeReview.kt`; `ComparisonPaneView` takes the
  state, for tests), in the right pane, where the two picks in the log stay in sight. Top to bottom:
  - a header with A and B on two lines (`SideLine`: the badge, the name, and the short hash unless the name is it, read
    as one by screen readers), then swap (`compare_arrows` turned upright), the full view and end;
  - the switch (`ModeSwitch`) and a line that says what the mode leaves out, with names ("What feat changed since it
    branched off main at e3c6632. main's 4 newer commits are left out.", `comparisonLine`), or else a note on how the
    two meet (`compare_note_*`);
  - "Commits only in B" ("Commits from A to B" when A is B's ancestor), open, and "Commits only in A", closed, each
    opening and closing with its header, at most 40% of the pane's height, and "N older commits aren't listed." past
    the newest 1,000. A commit's menu is the commit details' parents' (`parentContextMenu`: "Select in the log",
    "Copy commit hash");
  - the files (`ChangedFilesList`, with its views, sort, split columns and rename hints), or "The two have the same
    files.". A file's click opens the full view at it;
  - a progress bar while it reads, and a failure in `DialogWarning` with Try again.

  The lists' scroll states (`ComparisonListStates`) are kept with the tab (`rememberInTab`).
- **The full view** (`ui/compare/ComparisonFullView.kt`; `ComparisonFullViewContent` takes the state and a slot for
  the diff, for tests): `RepoContent` shows it in place of the main view while `isFullView`, after the conflict
  resolver's branch and before file history's, so a file's diff gets about 850 px rather than 640 in a 1180 px window.
  - Its header has A → B with names, short hashes and subjects (the subjects are cut first), the switch, swap, back to
    the log and end, and the mode's line under it.
  - On the left, as wide as the right pane, are the pane's commits and files (the same composables). On the right is
    `DiffPane`, without its close button, with "‹ 2 of 5 ›" in its header (`FileStepper`) and A and B above its lines
    (`SideLabels`: over the two sides of a split diff, or "A main · 5d5537f → B feat · 7d03f51" for a unified one).
    Without a file: "Select a file to see what changed in it.". ↑ and ↓ step through the files (the view's own
    `onKeyEvent`). A diff that the comparison opened follows the list when it changes (`followFiles`, below).
  - `DiffPane` has three optional parameters for it, which leave a commit's diff as it was: `isClosable` (false: no
    close button, and the pane doesn't add itself to the views that Esc closes), `headerActions` and `sideLabels`.
  - **Two Escs:** `CloseableView.COMPARISON` is added when a comparison starts, and `COMPARISON_FULL_VIEW` while the
    full view shows. Esc closes the last closeable view, so the first Esc leaves the full view: back to the log, with
    the comparison in the pane and no diff open (`leaveComparisonFullView` and `clearComparisonDiff`, which also
    takes out the diff's `CloseableView.DIFF`, that an extra Esc would otherwise close). The second Esc ends the
    comparison. `RepositoryOpenPage` gives the focus back to the tab when the full view closes, as for the conflict
    resolver.
- **A commit's own changes** (step 7.4, 2026-10-22, option a of `Compare Step 7.dc.html`): a click on a commit in the
  commits sections lists its own changes, against its first parent (`GetCommitDiffEntriesUseCase`, a merge's too), in
  place of the comparison's; the row stays highlighted (`backgroundSelected`).
  - A strip above the files (`ShownCommitStrip`): "Changes of e701c86 · 2 of 5", ‹ › through its side's commits, oldest
    first, and "All changes". "Changes of" gives way first in a narrow pane; at 330 px all of it fits. Its tooltip is the
    message, and for a merge says which parent.
  - Back to all changes: "All changes", a second click on the row, or Esc (`CloseableView.COMPARISON_COMMIT`, added when
    a commit shows, so Esc leaves views in the order they opened). A commit that a new read no longer lists (a branch
    side rebased) stops being shown, and a new comparison starts with all changes.
  - In the full view, the labels above the diff are the parent and the commit ("Parent · 30756d6 → e701c86", "No
    parent"), not A and B.
  - While its changes load, the list keeps what it showed (`CommitReading.shownBefore`); a failure shows in place of
    the files with Try again, which reads both again.
  - `ComparisonState.files` is what the list shows (the comparison's changes or the commit's); the files' count, the
    empty note, the stepper and `OpenFullView` read it. `followFiles` moves a diff that the comparison opened (one it
    shows now, `shownEntry`) when `files` changes: to the same paths, else in the full view to the first file, else it
    closes (`clearDiff`, the view model's `clearComparisonDiff`). The same paths and blob ids keep the diff as it is,
    so a comparison read again when an agent commits doesn't reload an unchanged file.
- **The badges** (`ui/compare/CompareBadges.kt`, `CompareBadge`, `CompareLetter`): a 16 dp square with the letter, A
  amber (`#E9C754`) and B light blue (`#9FD1FF`), the letter near-black (`#0E1621`, 11 : 1 on both), in the log, the
  pane, the full view's header and above the diff.
  - Fixed colours, as the avatars' are, not the style's: a style doesn't set them (see Styles, Not set by a style).
  - Renders showed the fills only 1.2 to 1.6 : 1 against the light theme's white, grey and selected rows, so on a light
    theme a 1 dp outline of the same hue draws the badge (`#8A6D12`, `#2F6FA8`, at least 3 : 1 on all three).
- **Any two refs** (step 7.1, 2026-10-22): A's and B's lines in the pane's header open a list of the tab's refs under
  the header (`SidePickerLine`, `RefChoicesPopup`, `ui/compare/SidePicker.kt`; `refChoicesFor`, `RefChoices.kt`): a
  commit row for a typed hash or revision (`ResolveCommitGitAction`, `<revision>^{commit}`, asked 150 ms after typing
  pauses), then local branches, tags newest version first, and remote branches, filtered as the clone dialog's list is,
  whose rows, headers and keys it shares (`PickRow`, `ChoiceGroupHeader`, `branchChoicesKeys`). A pick reads again with
  the other side kept, in the user's order, in the new pair's default mode; not in the review.
  - The field keeps the focus; the first row is highlighted once something is typed. Esc goes through
    `CloseableView.COMPARISON_SIDE_PICKER`, after which the pane gives the focus back to the tab
    (`LocalTabFocusRequester`), and leaving the field closes the list too.
  - "Compare with…" (`addCompareWith`) after "Compare with main (current)" in the commit, branch (the current one too),
    tag and shared chip menus, and "Compare…" in the Actions list (from the current branch), start a pending comparison
    (`compareWith`, `ComparisonState.isPending`): A alone and B's list open, nothing read, no swap or full view. Closing
    the list ends it, selecting what was selected before.
- **The working tree as B** (step 7.2, 2026-10-22): `CompareSide.WorkingTree` (HEAD's commit, the branch), from
  ⌘-click between a row and the "Uncommitted changes" row (`LogAction.UncommittedChangesPicked`, `pickWorkingTree`) or
  "Compare with working tree" in the commit, branch, tag and shared chip menus (`addCompareWithWorkingTree`).
  - Always B: no swap; its relation is HEAD's, with the uncommitted work B's own, so A ahead of HEAD shows the switch
    (`showsModeSwitch(bIsWorkingTree)`, `modeToShow(chosen, bIsWorkingTree)`). Since they split by default against a
    branch. The log badges the uncommitted row (`LogComparison.workingTreeIsB`), not HEAD's, which ⌘-click treats as any
    other row. Ending on it, or dropping A, selects the uncommitted changes.
  - `GetWorkingTreeComparisonGitAction` lists HEAD's commits and `workingTreeChanges`: one `TreeWalk` of the old tree,
    the index and the disk (git's stat cache through `setDirCacheIterator`), leaving out ignored untracked paths and
    folders, with untracked files in `Comparison.untrackedPaths` (an "untracked" tag in the rows, `FileItem.isUntracked`)
    and renames through `withRenames(newSource = …)`, which reads added files from disk.
  - Its diffs are `DiffType.CommitDiff(entry, readsWorkingTree = true)`: `FormatDiffGitAction` gives the formatter an
    `EmptyTreeIterator` and a `FileTreeIterator`, so the old side is read by blob and the new one from disk. Read-only.
  - It reads again on each status refresh (`refreshTriggered` with ALL or STATUS) and when HEAD moves (`Tips`).
- **Not done** (`docs/fork/compare.md`, section 6): a worktree's review with its uncommitted changes (7.2c), a pinned base
  in file history (7.3b), "Compare with working tree" in file history. Enter in the pane's file list opens nothing. Two
  versions in file history (7.3) are under File history's two versions.
- Tests:
  - `CompareRulesTest` (domain): a row's side, the picked order, the ancestor's swap, the default modes, the switch,
    `modeToShow`, `swapped` and the relation.
  - `GetComparisonGitActionTest` (data, temp repositories): every pair of six sides (two diverged branches, a branch
    that moves files, an orphan branch, a tag and a commit id), in both modes, which meet in every relation, against
    `git diff --name-status` (`A B` and `A...B`), `git rev-list` both ways and `git merge-base`; also a criss-cross
    merge, a remote branch, a missing side, more than 1,000 commits and a moved file's diff. `PartialCloneTest` has one
    for a blobless clone.
  - `GetWorkingTreeComparisonGitActionTest` (data, against git on a twin copy with everything added), `RefChoicesTest`
    (domain), `ResolveCommitGitActionTest` (data).
  - `ComparisonViewModelExtenderTest` (43, a fake git action): the review, the order, an ancestor turned first and
    never shown the wrong way round, the default modes, the switch, a swap (onto an ancestor too), the current branch
    first, ⌘-click on A, on B and elsewhere, ending on a branch side that moved, the full view and the two Escs, Try
    again; a commit's own changes (stepping, the list kept while loading, the diff following, Esc's order); the list of
    refs and a pending comparison; the working tree as B.
  - `ComparisonPaneTest` (29, rendered at 330 px from a state: each state of the pane and the review's, the buttons, a
    narrow pane, a commit's strip and row, the list of refs, the working tree), `ComparisonFullViewTest` (11, at
    1180 × 640, with a stand-in for the diff pane), `CompareBadgeTest`
    (the fills and the light theme's outline in pixels, and the contrasts), `LogComparisonTest` (the letters, both
    clicks, the badge before the chips in both themes, from its pixels) and `CompareMenusTest` (each menu's items,
    their order, separators and hint, a detached HEAD, the click per system). The pane, the full view and the log's
    badges write PNGs in both themes when `LEAF_RENDER_DIR` is set.
  - The view model's part with the log and the menus ran against a real repository through the Dagger graph in a
    temporary harness, and the real diff pane in the full view in a dev run (2026-10-21). 16 mutations of the menus,
    the clicks and the badge were each caught by a named test.

**Renames in file lists (fork-only, `data/git/diff/RenameDetection.kt`, the commit and review lists of upstream issue
347, 2026-10-19):** a commit that git shows as `R old -> new` used to list a deletion and an addition. `git.diff()`
finds renames only when `diff.renames` is set, as JGit reads the unset key as off, where git's default is on.
`GetCommitDiffEntriesGitAction` and `GetComparisonGitAction` call `Repository.diffWithRenames` instead, so a
commit's list and a worktree review's show a moved file as one `RENAME` entry (`DiffEntry.filePath` is the new path,
`oldPath` the old one, `score` how much is alike). Staged shows renames since 2026-11-12, Unstaged none (see Renames
in Staged, next).
- **Detection:** a plain scan with `DiffFormatter` (renames off), then JGit's `RenameDetector` on its added and deleted
  files, at git's score of 50 (JGit's own is 60), in stages, each on what the one before left:
  1. exact renames, the same blob: found by id, no blob read (1,500 moved files, a few ms);
  2. files of the same name, each added file against the deleted files of its own name only: how a refactor that moves
     files and edits their `package` line goes (git does this stage too);
  3. everything left, when each side has at most `diff.renameLimit` files, for a file renamed as well as moved.
     `DEFAULT_RENAME_LIMIT` (100) applies when the key isn't set. JGit's own is 400, git's 1,000.
- `diff.renames=false` turns it off; any other value, `copies` too, finds renames. Not `DiffFormatter`'s own detection
  (`setDetectRenames(false)` after `setRepository`, which switches it on from the key with JGit's score and limit).
- **Why a limit of 100 (probe, 2026-10-19, JGit 7.7):** the content stage (2 and 3) re-reads and hashes the added
  file's blob for every deleted file it compares it with, so it costs the square of the files per side. Moved and
  edited files on loose objects, which an agent's fresh commits are: 150 files took 2.7 s, 400 files 27 s (100 KB each,
  120 s). Packed objects are about 20 times faster. The same cost applied to `diff.renames=true`, with JGit's limit.
- **A budget:** stages 2 and 3 stop after `MAX_RENAME_DETECTION_TIME` (2 s) and when the coroutine is cancelled
  (`TimeAndCancellation`, a `ProgressMonitor`), keeping what the earlier stages paired. A cancelled call throws
  (`ensureActive`), though `JGit.provide` turns that into an error result. `DiffFormatter` can't do this: it returns an
  empty list when its monitor cancels, which would have blanked the list.
- **A partial clone** (`readableBlobs`): stages 2 and 3 only see the files whose blobs the repository has, so a list
  downloads nothing (see Partial clones, Lists don't read blobs). A commit's exact renames are found whatever is
  missing, and a commit made in the clone itself pairs its edited moves too.
- **JGit's quirks, handled:**
  - `RenameDetector` changes the entries that it pairs (it turned a deleted file's change type into `RENAME`), so the
    entries that stay as they are (`MODIFY`) are taken before it runs, and only its own leftovers are used after it.
    A stage that is cancelled in the middle changes none.
  - A file that was added twice with a deleted file's content is a `RENAME` and a `COPY`. git shows an addition for the
    second, so a copy is the `ADD` it came from.
- **The rows (`FileItem.renamedFrom`, `RenamedFrom`, `ChangedFilesList`):** `toFileItems` sets it from the entry
  (`DiffEntry.renamedFrom`), and Staged and Unstaged leave it null. A renamed row shows `← label` right after the file
  name, in split columns at the start of the directory column, and its tooltip says "Renamed from <old path> (92%
  similar)". Option B of three (chosen 2026-10-19); the first layout put the hint after the directory, which is long in
  Kotlin and Java paths and took all the room in a 380 px pane, so the hint was cut off in most rows.
  - The directory is what gives way. The name takes at most 55% of the row and the hint 80% of what's left
    (`atMost`), so a long class name leaves the hint room.
  - `RenamedFrom.label` shows only the part of the old path that differs, as git writes `{old => new}`: the old name
    when the file stayed in its folder (`Lexer.kt`), the old folders that differ when it kept its name (`…/legacy/`,
    the `…/` standing for the folders that both paths start with), and those with the old name when both changed
    (`…/parse/Lex.kt`). The whole old path when nothing of its folder is left: into a folder below its own, or from the
    top folder.
  - The arrow has the colour of the row's icon (`modifyFile`), and the label is stronger than the muted directory. The
    rename icon is `ArrowForward`, where `Refresh` read as "reload".
  - A search matches the old path too (`matchesSearch`). Sorting and the three views need nothing: `path` is the new
    path, and `FileChangeKind.Renamed` already ranked.
- **The diff pane (`ui/diff/RenamedDiff.kt`):** the header adds `← old path · 92% similar` after the name (the path is
  cut first when it's narrow; no percentage for 100). A rename with no change has no hunks, which left the pane blank:
  it says "Renamed from X. The content is unchanged." (`renamedWithoutChanges`, for the unified and the split view).
  A rename with edits shows the diff from the old file to the new one, read by blob id as any commit's file.
- **File history:** `HistoryViewModel` finds the commit's entry by the new or the old path. Under the new path only,
  the history of `old.txt` closed its diff at the commit that moved it, which was a deletion before.
- Tests: `RenameDetectionTest` (exact, edited, in a folder, half alike against git's `-M`, copies, `diff.renames` false,
  true and `copies`, the limit and `diff.renameLimit`, many files by name, 1,500 exact, no time, out of time half way,
  cancelled, a blobless partial clone and a commit made in one), `GetComparisonGitActionTest` (the review, and the
  diff of a moved file), `RenamedFromTest`, `CommitChangesRenamesTest`, `ChangedFilesListRenamesTest`,
  `RenamedDiffTest`, `HistoryViewModelTest`.

**Renames in Staged (fork-only, upstream issue 347, 2026-11-12, `docs/fork/status-renames.md`):** a file that the index
moved is one row in Staged, as `git status` shows `R  old -> new`; Unstaged pairs nothing, as git doesn't (a file moved
with plain `mv` stays a deleted file and an untracked one until both are staged). Decided with the user from the doc's
probes and a mockup (Design artifact "Leaf renames in Staged"): Staged only, "Undo the move…" in place of Discard, blame
and file history from the old path. Intent-to-add files were fixed first, on their own (see Intent-to-add files).
- **The model:** `StatusType.RENAMED` and `StatusEntry.renamedFrom` (a `RenamedFrom`, the commit lists'), with
  `filePath` the new path. `StatusEntry.paths` is both paths, which every action that goes by path takes. `toFileItems`
  sets `FileItem.renamedFrom`, so the row, its tooltip, sorting, the views and the search are a commit's row's.
- **Detection** (`GetStagedRenamesGitAction`, `data/git/workspace/`, tab-scoped): only for the status that the lists
  show, as a step after it in `RefreshDataUseCase` (`refreshStatus`); a failure leaves the list unpaired. The file
  watcher's, the log's, Stage all's and Discard all's own status reads don't run it. The candidates are Staged's added and
  deleted paths, and their ids come from a `DiffFormatter` scan of HEAD against the index for those paths only, read
  without its intent-to-add entries (`leaveIntentToAddOut`), as git compares them: a move whose old path `git add -N`
  added again (Staged's deletion, see Intent-to-add files) is still a rename, `R  a -> b` and ` A a` in `git status`.
  The rename's diff reads the index the same way. Then `withRenames` with `statusRenameSettings()`:
  `status.renames` and `status.renameLimit`, each falling back to its `diff.` key, as git reads them (`RenameSettings`;
  `withRenames` takes them as a parameter, `diffRenameSettings()` by default). Conflicted paths are in Unstaged, so never
  candidates.
  - **Kept per tab** while the candidates (path, blob id and mode of each, and the settings) don't change: saving files
  in the working tree changes none, so the refreshes while an agent writes read nothing. A result that ran out of the
  2 s budget is kept too, so rows don't change between two refreshes of the same index. Measured on a busy machine
  (load 168 on 14 cores): 3 ms for 252 exact moves, 762 ms for 252 moves with an edited `package` line, once per index
  change (`docs/fork/status-renames.md`, section 3, which says to measure again on a quiet machine).
- **The diff** (`stagedRenameEntry`, `data/git/diff/StagedRenameEntry.kt`): a RENAME entry from the old path in HEAD to
  the new one in the index, read by blob id as a commit's file; the header shows `← old path · 92% similar`.
- **Unstage** (the row's button, double-click, Enter, a selection, Unstage all, the search's matches) resets both paths,
  as `git restore --staged old new`: Unstaged then shows the old file deleted and the new one untracked. A folder's
  Unstage in the tree goes by the paths of its rows, each rename with both, when a staged rename has a path under the
  folder (`StatusViewModelExtender.unstageByDirectory`): the folder as a pathspec would split a rename whose other path
  is outside it.
- **Hunk and line actions** work on a staged rename (`hasHunkActions`, `ui/diff/DiffLineActions.kt`): `hunkPatch` names
  the new path on both sides, and `git apply --cached -R` keeps the move.
- **"Undo the move…"** (the menu's Discard; `DiscardEntriesGitAction` with staged entries): resets both paths, checks
  the old one out, and deletes the new file (`deleteNewFile`, shared with Discard all), as `git restore --source=HEAD
  --staged --worktree -- old new`. Its dialog names both paths and says the changes since the last commit are lost; a
  selection's Discard says how many moves it undoes (`DiscardFiles.movesUndone`).
- **Blame** (`blameMovedFile`, `data/git/log/MovedFileBlame.kt`): JGit's blame of the new path gave every line as not
  committed, as HEAD has no such path. `BlameFileUseCase` finds the old path in the shown status, and the blame starts
  from it at HEAD with the new file on disk (read as `git add` would, through a check-in tree walk) as the uncommitted
  version, so the lines that the move kept show their commits. **File history** from the row opens the old path's
  history, with "before the move" in the menu.
- Tests: `StagedRenamesTest` (data: every case of the doc's probes against `git status --porcelain=v2`, the settings, the
  kept result, and unstage, Unstage all, Undo the move, the diff, a hunk and blame against git in twin repositories),
  `StagedRenamesInTabTest`, `StagedRenameEntriesTest` (domain), `StagedRenameRowTest` (app: the row rendered at 330 px,
  the menu, the line actions; PNGs with `LEAF_RENDER_DIR`) and the dialog in `ConfirmActionDialogTest`.

**Merging a worktree into the base (fork-only, Phase 3.4, `MergeWorktreeDialog`, `WorktreeMergeSteps.kt`):**
"Squash-merge into main…" and "Merge into main…" follow "Review changes" in a worktree row's menu, for a worktree on a
branch that is neither the base nor the branch merged into (`branchToMerge`). That's the base's local branch
(`mergeTarget`): the base itself, or `main` for `origin/main`. Without a local branch, the items aren't offered.
- `GetWorktreeMergeUseCase` reads, when the dialog opens (`WorktreeMerge`): the worktree that has the target checked out
  and its status, the branch's worktree's status and last change, the commits that the branch brings (3.3's
  comparison, from the target), and whether its changes are already in the target (`GetBranchMergedGitAction`).
- git gets the branch's short name, unless `git rev-parse --symbolic-full-name` resolves it to something else, such as
  a tag of the same name, which `git merge agent1` would merge. Then it gets the full name, and its message says
  "Merge branch 'refs/heads/agent1'".
- **Refused** (`refusal`), with the button disabled:
  - nothing to merge;
  - a squash merge whose changes are already in the target, which would stage nothing (a merge is allowed);
  - staged changes or conflicts in the target's worktree, as `git merge --squash` takes staged changes in without a
    word; also when its status can't be read, or its folder is missing;
  - a worktree that rebases the target or bisects from it;
  - no worktree with the target checked out, when the tab's worktree is the branch's own, or has changes to tracked
    files that `git switch` would carry over (untracked files don't count: git refuses to overwrite them).
- **Steps** (`mergeSteps`): the tab switches to the target's worktree (or `git switch main` runs in the tab's worktree
  when no worktree has it), then `git merge --squash <branch>` or `git merge --no-ff --no-commit <branch>`, then for a
  squash `WriteSquashMessage`, over git's "Squashed commit of the following:".
- **The squash message** (`squashMessage`): a single commit's own message; otherwise the branch's name, then
  `- <subject>` per commit, oldest first, and a line counting the commits past `MAX_COMPARED_COMMITS`.
- **A squash merge in progress:** git records no state for it (no `MERGE_HEAD`; JGit says SAFE), so
  `isSquashMergeInProgress` is `SQUASH_MSG` there while something is staged or has conflicts. A leftover `SQUASH_MSG`
  doesn't count.
  - The commit field shows `SQUASH_MSG` then (`CommitMessageSource`: `MERGE_MSG` during a merge, cherry-pick or
    revert, an edit stop's message during a rebase, then a squash merge's, then the plain draft), and saves edits to it
    (`PersistSquashMessageUseCase`, which never empties it).
  - `OperationInProgressBanner` says "Changes staged as one commit…" (`Operation.SQUASH`; "Squash merge staged…" until
    2026-10-22, when picking a branch's commits as one commit started to end in the same state, see Cherry-picking a
    branch's commits), and its Abort is "Undo staged changes". It runs `git reset --merge`
    (`AbortSquashMergeUseCase`), which undoes the staged changes and keeps unstaged ones, and refuses, changing nothing,
    while a file that the squash merge changed has unstaged changes. What `merge.autoStash` set aside comes back too
    (see Changes that git sets aside).
  - A squash merge that stops at conflicts writes `MERGE_MSG` too. Ours is the target; theirs is "the changes being
    applied", as git doesn't record the branch.
- **After Leaf's commit,** `CleanUpAfterCommitGitAction` removes what git's commit removes and JGit's leaves:
  `SQUASH_MSG`, `MERGE_MSG`, `MERGE_MODE` and `AUTO_MERGE`, unless a rebase goes on. A `MERGE_MSG` left there would be
  the message of the next commit made in a terminal. Then `PutBackMergeAutostashGitAction` puts back what
  `merge.autoStash` set aside (see Changes that git sets aside).
- **The commit field** (fork-only fixes): a commit clears the field it committed from. Upstream cleared the field shown
  after the commit's refresh, which was the plain draft after a merge, and the next merge then showed the old merge
  message, as a field fills from its file only while it's blank. For the same reason, the fields of `MERGE_MSG` and
  `SQUASH_MSG` are cleared once their file is gone, unless the field still shows `MERGE_MSG` (a merge, cherry-pick or
  revert goes on). What disables its buttons, and the line that says why, are in the next bullet.
- **What disables the primary button, and the hint that says why (fork-only, `ui/status/FinishBlockers.kt` and
  `FinishHint.kt`, 2026-10-19, upstream issues 120 and 124):** `StatusState.finishBlocker()` returns the first thing
  that stops Merge, a cherry-pick's or a revert's Commit, a rebase's Continue, or Commit and Amend outside an operation,
  or null. `CommitField` enables the primary button when it's null, and shows `FinishHint` for `finishHint()` in a line
  between the message field and the buttons ("Resolve the conflicts in 2 files first.", "Stage or discard the changes to
  3 tracked files to continue.", "Write a commit message.", "Stage some changes to commit."). Until 2026-10-19 Merge, a
  cherry-pick's Commit and a rebase's Continue were disabled by any file in the Unstaged list (`!hasUnstagedFiles`), an
  untracked build output or a merge tool's `.orig` file included, and nothing said why. Agents leave such files in their
  worktrees, so finishing a merge in Leaf was blocked.
  - **The rules**, each against git 2.54 (the tests below): Merge needs no conflicts and a message, and nothing else:
    git finishes a merge with unstaged and untracked files around, and with nothing staged (every conflict taken from our
    side), where the merge commit still has two parents. A cherry-pick's or a revert's Commit needs no conflicts, a
    message (JGit commits an empty one, which git refuses) and something staged (`DoCommitGitAction` allows an empty
    commit only for a merge or an amend, so JGit refuses it there, which was an error dialog once the button was
    enabled). A rebase's Continue needs no conflicts and no unstaged changes to tracked files: git refuses those, in both
    backends, and ignores untracked ones (`has_unstaged_changes` in builtin/rebase.c; it ignores submodules, where Leaf's
    status lists a changed one as modified, so Leaf may block where git wouldn't). In the Unstaged list, `MODIFIED` and
    `REMOVED` are tracked changes and `ADDED` is an untracked file, but for one added with `git add -N`, which counts as
    a tracked change (see Intent-to-add files). Outside an operation, Commit needs a message, staged
    files and no conflicts (a squash merge's), and Amend a message and a commit to amend, as before. "A message" is one
    that git's clean-up leaves something of (`CommitMessageLayout.isEmpty`, see Commit message conventions): not blank,
    and not only comment lines, which says so (`EmptyMessage.commentsOnly`).
  - **JGit's rebase gets git's rule too:** its continue goes on with tracked changes that aren't staged and commits what
    is staged. The status pane doesn't know which tool started the rebase, and a rebase should behave the same whichever
    did, so the rule is git's for both.
  - **Continue or Skip (`showsContinue`):** Continue shows when something is staged, when something blocks it (so it's
    disabled with its reason rather than turning into a Skip, which discards the changes), or at an amendable stop with
    an amended message. With only untracked files or nothing left, the commit being applied came out empty and the
    button is Skip: JGit's continue does nothing there (`NOTHING_TO_COMMIT`, which Leaf reports as a plain continue),
    git's apply backend refuses it, and git's merge backend drops the commit. Skip loses no work in that state: it
    discards tracked changes, staged or not, in both tools, and keeps untracked files.
  - **The hint** is silent outside an operation while the field rests (no message, nothing staged), which is how the
    pane sits most of the time, and says what is missing once the user has staged something or typed a message. During
    a merge, cherry-pick, revert or rebase it is there whenever the button is disabled. When several reasons apply it
    names the first: conflicts, unstaged tracked changes (rebase), an empty message, nothing staged. A revert's button
    also waits for the status to load (`isLoading`) without saying so.
  - **The key** (Ctrl or Cmd+Enter in the message field) does what the primary button does in a merge, cherry-pick or
    revert (`acceptsCommit`); it needed staged files, whatever the Merge button allowed. Elsewhere it is as before.
  - `CommitField` is `internal` for its test. `StatusPane` passes it the values that `StatusState` derives
    (`canCommit`, `canAmend`, `showsContinue()`, `finishBlocker()`, `finishHint()`), and `CommitFieldTest` repeats that.
    It has the title row and the hint too (see Status pane sections), and no Amend checkbox.
  - Tests: `FinishBlockersTest` (the rules for every repository state, all combinations of files, message and amend
    against the rules written out, and that the reason given is true), `CommitFieldTest` (rendered from a `StatusState`:
    the buttons, what a disabled one does when clicked, the hint and where it is, the key),
    `RebaseWithUnstagedFilesTest` (what git's two backends and JGit do with each kind of unstaged file, for Continue and
    Skip) and `FinishingWithUnstagedFilesTest` (a tab commits a merge, a cherry-pick and a revert, and continues and
    skips rebases of both kinds, with an untracked and a changed file around; JGit refusing an empty cherry-pick and
    revert commit).
- **The plain draft** (fork-only, `data/git/repository/CommitDraft.kt`, 2026-10-16) is in `<git dir>/LEAF_COMMIT_DRAFT`
  (`AppStorage.COMMIT_DRAFT_FILE_NAME`), in the worktree's own git dir. Upstream kept it in git's `COMMIT_EDITMSG`,
  which git uses as scratch space: every `git commit` from a terminal (an agent's) and `git rebase --continue`, with its
  comment lines, left their message there, and a blank field took it as the draft.
  - Leaf no longer reads, writes or removes `COMMIT_EDITMSG`. JGit's commit writes the message there every time, for
    the commit-msg hook, whether there is one or not (`CommitMsgHook.canRun` only checks the file's path, see
    `hookArguments`). Leaf used to remove it right after; it now keeps the last message, as after git's commit.
  - A draft that an older Leaf left in `COMMIT_EDITMSG` isn't moved over, as nothing tells it from git's message.
  - A commit removes only the message it committed. The caller says which (`DoCommitUseCase`'s `isMergeMessage`,
    from the field's `CommitMessageSource.isMergeMessage`). A plain commit removes the draft. The commit of a merge,
    cherry-pick, revert or squash merge leaves it, as the commit removes their own files (JGit's commit,
    `CleanUpAfterCommitGitAction`). Until 2026-10-16 merges and squash merges removed the draft too, as the repository
    is SAFE after them, where `PersistCommitMessageGitAction` picks the draft.
  - **Which message, in each state** (`commitMessageSource`, `domain/models/CommitMessageSource.kt`, 2026-10-16): the
    field shows it, and `PersistCommitMessageGitAction` saves the field's edits there, as both go by it:
    - while merging, cherry-picking or reverting, `MERGE_MSG` (`MERGE`): git's message, which `git commit` takes
      then: the merge's, the picked commit's, or `Revert "…"` and `This reverts commit <id>.`. The draft waits, out of
      view, and comes back after the commit or Abort (JGit's commit and its hard reset remove `MERGE_MSG`);
    - while rebasing (`REBASE`), the message for the commit that the rebase stopped at to edit (`rebase-merge/amend`,
      which git and JGit write at an `edit` stop), in `rebase-merge/leaf-amend-message-<commit>`
      (`RebaseEditMessage.kt`, `AppStorage.REBASE_EDIT_MESSAGE_FILE_PREFIX`). Until one is saved, the field shows the
      commit's own message, HEAD's, which `git commit --amend` starts from (`headCommitMessage`). Amend is ticked at
      such a stop (upstream's default), so Continue amends with it even unchanged, a commit that the rebase rewrites
      anyway; with an empty field, the button read Skip. Continue's amend removes the file. Each stop has its own, so a
      message that a Continue from a terminal left isn't the next stop's, and the field's text is replaced when the
      stop changes (`persistedCommitMessageFlow`'s `key`). The file goes with the rebase's folder. At the other stops
      of a rebase the field can't be edited, shows the last commit's message, and nothing is saved;
    - `SQUASH_MSG` while a squash merge waits, and the draft otherwise, also while bisecting.

    Until 2026-10-16 the field showed `MERGE_MSG` only while merging (upstream's `isMerging`), and the draft
    otherwise, while its edits went to `MERGE_MSG` during a revert or a rebase and nowhere during a cherry-pick: a
    restart showed the draft as it was before, and a cherry-pick's or a revert's commit took the draft. At an edit stop
    a draft, typed for another commit, became the amended commit's message, as Amend fills only an empty field.
    `MERGE_MSG` wouldn't do for an edit stop: JGit's interactive rebase leaves a conflicted commit's `MERGE_MSG` through
    the later stops, and after the rebase.
  - **git's conflict comments** (`withoutConflictsHint`, `data/git/workspace/ConflictsHint.kt`): git and JGit add the
    conflicted files to `MERGE_MSG` as comments (`# Conflicts:`, then `#\t<path>` lines, in `core.commentChar`),
    which `git commit` strips. JGit's commit kept a message as it was, so a merge committed in Leaf after conflicts kept
    them. `GetPersistedCommitMessagesGitAction` leaves them out, and git's scissors line with what follows it
    (`commit.cleanup=scissors`), so the field shows what its commit will have. The user's own `#` lines stay in the
    field, dimmed, and the commit leaves them out as git does (see Commit message conventions). git adds them at the
    end, JGit before the message's footers.
- A plain merge then goes on in Leaf's merge UI: `MERGE_MSG` in the field, the Merge button, the banner.
- When a merge ends, conflicts or not, the tab selects the uncommitted changes (`worktreeResultsToShow`), where its
  result waits. A selected commit, or the review, would hide it.

**Commit message conventions (fork-only, 2026-10-21, `domain/commitmessage/`, `ui/status/CommitMessageField.kt`):** the
commit field shows how git will commit its message and guides its form, without blocking anything but an empty message.
Chosen with the user from mockups: a count with a tint (A + B), the blank-line hint, comment lines as git handles them,
and a ruler as an option (R1).
- **The commit is cleaned as git cleans it** (`cleanCommitMessage`, `MessageCleanup.kt`): Leaf commits what
  `git commit -e -F <message>` commits when the editor changes nothing, as the field is that editor. `commit.cleanup`
  picks the mode (`strip` by default and for `default`, `whitespace`, `verbatim`, `scissors`; a value git refuses is
  logged and read as the default), and `core.commentString` or `core.commentChar` the comment prefix (git 2.45 takes any
  string; `commentString` wins when both are set, as JGit can't tell their order across files). `Config.messageCleanup`
  (`data/.../workspace/CommitMessageCleanupConfig.kt`) reads them from the repository's config, so `includeIf` files
  count (`IncludedConfigRepository`).
  - It follows git's `strbuf_stripspace`: each line loses trailing space, tab, CR and LF (not other Unicode spaces), a
    line that *starts* with the prefix is dropped (an indented `  #` stays), blank lines at both ends go, runs become
    one, and every line ends with a line feed. So Leaf's commits now end with `\n`, as git's do; until 2026-10-21 JGit
    committed the field's text as it was, `#` lines and all. `scissors` cuts at `<prefix> ------------------------ >8
    ------------------------` followed by a line feed, then cleans whitespace only.
  - `DoCommitGitAction` cleans the message and gives JGit the result (JGit's `CommitCommand` stays `VERBATIM`). JGit's
    own clean-up differs: it reads an indented `#` as a comment, takes only the first character of a longer prefix, and
    strips nothing for `auto`. A message that comes out empty returns an error, as `git commit` refuses it; the field
    blocks it first. The commit-msg hook gets the cleaned message, where git gives it the editor's file before cleaning,
    and what a hook adds isn't cleaned.
  - **`core.commentChar=auto`** (git 2.54 warns it goes in git 3.0) picks a prefix per message (`commentPrefixFor`), as
    measured on git 2.54: `#` when the cleaned message has none; else the first of `#;@!$%^&|:` that starts no line,
    counting the message's first character and the lines before its trailing block of `#` comments, empty lines and old
    `Conflicts:` lists (`ignored_log_message_bytes`, from the scissors line on too; a block that starts at the first line
    doesn't count). So a trailing `# note` is dropped and the same line higher up stays. When every candidate starts a
    line, git refuses to commit and Leaf commits with nothing stripped.
- **The field** (`CommitMessageLayout`, `commitMessageLayout`, worked out from the text on each change):
  - comment lines, and with scissors everything from the scissors line on, are dimmed (50% of the text colour) and
    slanted, through the `TextField`'s `VisualTransformation` (`CommitMessageStyling`, which works the layout out from
    the text it is given, so its spans always fit);
  - the subject is the first line that git keeps and isn't blank. Past `SUBJECT_SOFT_LIMIT` (50) code points the title
    row counts it, muted (`SubjectCountText`, tabular digits, a tooltip that explains); past `SUBJECT_LIMIT` (72, where
    git tools and servers often cut it) it reads "87 / 72" in amber and the characters past 72 get a 34% amber background. The count's amber
    is `#8A5C00` on light themes (4.9:1 on the title row, where the shared `amberText` holds 4.1:1);
  - when the next line that git keeps isn't blank, `SubjectRunsOnHint` says "No blank line after the subject." with a
    link, "Insert one" (`LinkAnnotation.Clickable`), that inserts a line feed at the subject's end (`blankLineAt`,
    `TextFieldValue.withBlankLineAfterSubject`, which moves the selection with its text), and why in its tooltip. It sits
    above `FinishHint`, on one line at the pane's default 330 dp: the first wording took two, which left the message one
    line at the section's minimum height;
  - none of it at a rebase stop that can't be amended, where the field shows the last commit's message.
  - The repository's settings reach `StatusState.messageCleanup` through `GetCommitMessageCleanupUseCase`, read again
    with each status (JGit's cached config). `StatusState.messageLayout` is what the blockers use.
- **Settings → Git → Commits** (`AppConfig.CommitSubjectLengthHint`, `commit_subject_length_hint`, on by default;
  `AppConfig.CommitMessageRuler`, `commit_message_ruler`, 0 for off, `CommitMessageRuler.CHOICES` 50, 72, 80, 100),
  read together as `AppSettingsService.commitMessageHints` into `StatusState.messageHints`. The ruler switches the field
  to Noto Sans Mono at 13 sp (`monoTypography()`, the diff's) and draws a 1 dp line at 20% of the text colour at the
  column (`columnRuler`, measured with a `TextMeasurer`, 16 dp in as Material's field pads its text). The text keeps
  wrapping at the pane, so the line shows only while the column fits: about 600 dp for 72 (the pane is 330 dp by
  default). Option R1; R2 (no wrap, sideways scroll) was turned down.
- Tags still take their messages as typed; the commit editor's and part A's are cleaned as here. The rest of the same
  mockups came next: Co-authors, Conventional Commits suggestions, and "Wrap body, ticket keys and the commit
  template".
- Tests: `CommitMessageLayoutTest` (domain), `CommitMessageCleanupTest` (data: random messages against `git stripspace`
  with `#`, `;` and `//`; every mode with every kind of prefix, and 160 random messages with `auto` and the default,
  against `git commit`; Leaf's real commit against git's in twin repositories; the config, `includeIf` included),
  `CommitMessageConventionsTest` (the count, its colours in both themes, the styles, the dimmed ink, the hint and its
  link, the selection, the ruler's place and when it hides), `FinishBlockersTest`.

**Co-authors (fork-only, 2026-10-21, `domain/commitmessage/CoAuthors.kt`, `Trailers.kt`, `ui/status/CoAuthorSuggestions.kt`):**
the commit field credits co-authors with `Co-authored-by: Name <email>` trailers, which git hosts read. Option C of
three, chosen with the user from mockups: suggestions while a `Co-authored-by` line is typed (B), and "Add co-author" in
the title row's ⋯ menu, which adds that line and opens the same suggestions (A was a picker dialog). The message stays
plain text.
- **Whom it suggests** (`coAuthorCandidates`): the authors of the commits that the log has loaded, newest first, and the
  co-authors that their messages name (`coAuthorsIn`); one per email, ignoring case, under its latest name; not the
  user (`AuthorInfo.identityToUse`), nor anyone without a name or an email. Committers are left out: hosts commit merges
  made on their websites under an identity of their own. Nothing is fetched. `StatusViewModelExtender.coAuthorCandidates`
  works it out on `Dispatchers.Default` when the log or the identity changes, into `StatusState.coAuthors`
  (`CoAuthorState`).
- **The suggestions** (`coAuthorSuggestion`): while the field has the focus and the caret is on a `Co-authored-by:`
  line, any case, past its colon (`coAuthorLineAt`), and the line doesn't name someone yet (`isComplete`, ending with
  `>`). Those who match what follows the colon, by name or email, and whom no other line names (`coAuthorChoices`), the
  first `MAX_CO_AUTHOR_CHOICES` (8), then "N more: keep typing" or "Someone else? Type Name <email>". Rows have the
  person's avatar and colour, the name, the email (cut first) and the match in bold (`CoAuthorSuggestionsList`).
  - A popup that takes no focus, above the field (`AboveLeftAlignedPositionProvider`), as the field is at the bottom of
    the window, below it when there's no room. The field keeps the focus: ↓ and ↑ move the highlight, Enter picks the
    highlighted row, Tab the highlighted or the first (`suggestionKey`), a tap on a row picks it (`detectTapGestures`, as
    Clone's branch list does). Keys with a modifier stay with the field, so Cmd+Enter still commits.
  - Nothing is highlighted on a line that names no one yet (`firstHighlighted`), and the first row once something is
    typed, as a code completion list does: on an empty line Enter isn't a pick but ends the list (below).
  - **Enter continues the list** (`coAuthorEnter`, `afterCoAuthorEnter`, `isPlainEnter`), as an editor continues a
    bulleted list: at the end of a line that names someone, Enter starts the next line with `Co-authored-by: ` and the
    suggestions open; on a line that names no one, Enter takes the key out and leaves the line empty. Elsewhere, in the
    middle of a line, and with a modifier, Enter is a plain line feed. Chosen with the user after trying the first
    version, where a second co-author had to be typed in full or added from the menu again.
  - A pick writes `Co-authored-by: Name <email>` in git's spelling of the key, whatever was typed, with the caret at the
    line's end (`withCoAuthor`).
  - Esc reaches the tab first (see Keys), so the suggestions are a `CloseableView` (`COMMIT_FIELD_SUGGESTIONS`) while they
    show (`CoAuthorAction.SuggestionsShown`). Closing them counts a dismissal (`CoAuthorState.dismissals`), and the
    field hides them until its text changes.
- **"Add co-author"** (`commitMessageMenuItems`, `CommitMessageHeader.canAddCoAuthor`): in the ⋯ menu wherever the field
  can be edited, merges, cherry-picks, reverts and amendable rebase stops included, after the switches (Amend, Add Signed-off-by)
  and a divider; the menu now shows in those states too. It asks git to place `Co-authored-by: LEAF-CO-AUTHOR-CARET`
  (`MARKED_CO_AUTHOR_TRAILER`) and turns the marker into the caret (`withEmptyCoAuthorLine`), then focuses the field
  (`CoAuthorState.insertion`), where the suggestions show. Leaving the line as it was, by Esc or by leaving the field,
  puts the message back (`takeOutUntouchedCoAuthorLine`), and a commit or a rebase's Continue drops any
  `Co-authored-by:` line that names no one (`withoutEmptyCoAuthorLines`), so no empty trailer is committed.
- **Placing trailers** (`AddTrailerGitAction`, `IAddTrailerGitAction`): `git --git-dir=<git dir> interpret-trailers
  --if-exists <mode> --trailer <trailer>`, with the message on stdin. git puts the trailer with the message's trailers
  when its last paragraph is a trailer block, before its comment lines at the end (in the repository's comment
  character), or after a blank line, and reads the repository's `trailer.*` settings. `TrailerIfExists`:
  `addIfDifferent` for a co-author (never twice), `addIfDifferentNeighbor` for the sign-off (as `git commit -s`, which
  adds it again when another trailer follows it). Without a usable git, `appendTrailer` does the simple cases (no
  comment lines, `Key: value` trailers only).
- **"Add Signed-off-by" in the ⋯ menu** (`CommitMessageHeader.signOff`, `SignOffItem`, `StatusAction.ToggleSignOff`):
  a switch, checked while the repository's sign-off setting is on (`<git dir>/leaf`, per worktree, which the Actions
  list's "Signoff config" dialog also edits with its format). It keeps the format. While it's on, the title row adds a
  muted "· with Signed-off-by" after its other tag ("· amending last commit · with Signed-off-by"), as the line is
  added when committing, out of the field's sight. Where the field can be edited, as Add co-author. Named as git's
  `--signoff` describes it ("Add a Signed-off-by trailer"): the first label, "Sign off", read as an action and clashed
  with the dialog's "Signoff" (chosen with the user, 2026-10-21).
  - `StatusViewModelExtender.isSignOff` reads the setting with each status (a worktree switch changes it) and when it is
    saved: `SaveSignOffConfigUseCase` (upstream, one line added) counts each save in the tab-scoped `SignOffChanges`, as
    the dialog refreshes nothing and the file watcher ignores Leaf's `leaf` file.
- **The sign-off joins the trailers** (upstream's `DoCommitUseCase`, changed 2026-10-21): it used to add
  `"\n\n" + signature`, a paragraph of its own, which left the trailers before it, a `Co-authored-by` included, out of
  the message's trailer block, where git hosts look. A signature that is a trailer line (`isTrailerLine`) now goes
  through `IAddTrailerGitAction` with `addIfDifferentNeighbor`; any other format as before.
- Tests: `CoAuthorsTest` (domain: candidates, the line, choices, picking, Enter, empty lines, `appendTrailer`),
  `SaveSignOffConfigUseCaseTest` (domain: each save counts as a change),
  `CoAuthorTrailersTest` (data: the sign-off of eight messages against `git commit -s -e` in a twin repository; the
  repository's comment character; the two modes; "Add co-author"'s line against git, where picking someone gives what
  `interpret-trailers` gives for them; the fallback without git), `CoAuthorSuggestionsTest` (app, rendered: the menu in
  each state, Add Signed-off-by's check and the tag, focus, rows, keys and the highlight rule, Enter continuing and ending the
  list, a tap, above the field, Esc's dismissal, the inserted line's focus, leaving the field, modifiers). The view model's own steps (the insertion through git, its revert, the focus after the menu) have no kept
  test: `StatusViewModelExtender` needs the Dagger graph.

**Conventional Commits suggestions (fork-only, 2026-10-21, `domain/commitmessage/ConventionalCommits.kt`,
`CommitlintConfig.kt`, `ui/status/CommitTypeSuggestions.kt`):** at the start of the subject, the commit field suggests a
type (`feat`, `fix`, …), and after `type(` a scope, in the co-authors' list above the field. A pick writes `type: ` or
`type(scope): ` with the caret after it (`withConventionalChoice`, which keeps the rest of the message). The defaults of
the mockup, chosen with the user.
- **Where** (`conventionalQueryAt`): the caret at the end of the message's first line, which is a type being typed
  (`[A-Za-z][A-Za-z0-9-]*`, the first letter on its own too: an empty subject suggests nothing) or `type(` and a scope
  being typed. Not past the colon, nor in the body, nor with a selection. The co-authors' list is asked first.
- **Which repositories** (Settings → Git → Commits → "Conventional Commits suggestions", `AppConfig.ConventionalCommitsSuggestions`,
  `conventional_commits_suggestions`: `automatic`, the default, `always` or `off`; an unknown value reads as the
  default): Automatic suggests where at least half of the newest 50 subjects that aren't merges have a type
  (`ConventionalHistory.usesConventionalCommits`, `CONVENTIONAL_SUBJECT`: `type(scope)!: text`, with a space and some
  text after the colon), or where the worktree has a commitlint config. It reads into `CommitMessageHints.conventionalCommits`,
  so `SettingsViewModel` now reads the commit settings as one flow (`commitMessageHints`): its `combine` was at 30.
- **The history** (`conventionalHistory`, `StatusViewModelExtender`, on `Dispatchers.Default` when the log changes, into
  `StatusState.conventionalHistory`): every loaded commit but merges counts its type's and its scope's uses (types in
  lower case); the newest 50 decide whether the repository uses the format. Nothing is fetched.
- **The choices** (`commitTypeChoices`, `commitScopeChoices`): the 11 usual types (`STANDARD_COMMIT_TYPES`, those of
  `@commitlint/config-conventional`) and the history's, that start with what was typed (ignoring case), the most used
  first, then the usual ones in their order. Scopes: the type's own, or every type's summed when the type has none,
  that start with what was typed, the most used first. The first `MAX_COMMIT_TYPE_CHOICES` (8), then "N more: keep
  typing". A usual type's row has what it's for ("A new feature"), and every row its uses at the end.
- **The note under the list** says where it comes from: "Types from commitlint.config.js" (or scopes) when the config
  lists them; for types, "44 of the last 50 subjects here start with a type", or "commitlint.config.js is set up here";
  for scopes from the history, "Type ! before the colon for a breaking change". With Always, a list of types that no
  config lists has no note, as the history may not use the format.
- **The keys** are the co-authors' (`FieldSuggestions.kt`, shared: `suggestionKey`, `firstHighlighted`,
  `SuggestionsPopup`, `SuggestionRow`, `SuggestionNote`, `withMatch`): ↓ ↑, Enter on a highlighted row, Tab, a tap;
  nothing highlighted until a letter is typed, so Enter on an empty subject is a line feed. Esc closes either list
  (`CloseableView.COMMIT_FIELD_SUGGESTIONS`, which was `CO_AUTHOR_SUGGESTIONS`) until the text changes.
- **commitlint** (`GetCommitlintRulesGitAction`, `GetCommitlintRulesUseCase`, read again with each status, into
  `StatusState.commitlintRules`): the first file in the working tree's root, in commitlint's order
  (`COMMITLINT_CONFIG_FILES`: `package.json` with a `commitlint` key, `.commitlintrc` and its `.json`, `.yaml`, `.yml`,
  `.js`, `.cjs`, `.mjs`, `.ts`, `.cts`, then `commitlint.config.*`), up to 1 MB. A bare repository has none. Its rules
  (`CommitlintRules`, `EnumRule`): `type-enum` and `scope-enum` with `always` keep only the values listed and add them,
  `never` leaves them out. A config without `type-enum` that extends `@commitlint/config-conventional` or
  `config-angular` gets the preset's types.
  - **Read, not run** (`parseCommitlintConfig`): commitlint runs JavaScript and TypeScript configs and parses YAML; Leaf
    has neither, so it finds the rule's literal list (`'type-enum': [2, 'always', ['feat', 'fix']]`, in JSON, JS or
    YAML's flow style, comments allowed). Bare words count only in the YAML files. A rule at level 0, or one that Leaf
    can't read (a list that code builds, a variable, YAML's block style), allows every value, even where a preset
    would narrow them: the config's own rule overrides it. A `package.json` that isn't JSON counts as none.
  - Leaf suggests, it doesn't check: a subject that commitlint would refuse still commits.
- Tests: `ConventionalCommitsTest` and `CommitlintConfigTest` (domain), `GetCommitlintRulesGitActionTest` and
  `ConventionalCommitsSettingTest` (data), `CommitTypeSuggestionsTest` (app, rendered: Automatic, Always and Off, the
  config's types and scopes, the note, Enter and the caret, scopes, a tap, Esc, no focus). 11 mutations of the rules, the parser and the field were each
  caught by a named test.

**Wrap body, ticket keys and the commit template (fork-only, 2026-10-21, `domain/commitmessage/BodyWrap.kt`,
`TicketKey.kt`, `MessageStart.kt`, `ui/status/MessageStartHint.kt`):** the last three items of the commit message mockups,
built with the defaults proposed to the user (the user was away; the proposal and its mockup are in the session).
- **Wrap body at 72 columns** (`wrapBody`, `BODY_WRAP_COLUMN`; the ⋯ menu's last item, `WrapBodyItem`, after "Add
  co-author", wherever the field can be edited): a paragraph of the body with a line past 72 characters (code points)
  has its lines joined and broken again between words (greedy), so no short line is left after each long one.
  Paragraphs that fit stay as typed.
  - Left alone: everything up to the end of the subject's paragraph (git tools take a subject that runs on whole), the
    last paragraph when every line is a trailer (`isTrailerLine`, or a folded line), lines that start with the comment
    prefix, indented lines, fenced code (```` ``` ```` and `~~~`), and from the scissors line on.
  - A list item (`- `, `* `, `+ `, `1. `, `1) `) is a paragraph of its own, with its lined-up and its unindented (lazy)
    lines; its next lines start under its text.
  - A word that would make a line something else never starts one (`canStartLine`): one that starts with the comment
    prefix (`Fixes #123` would lose `#123` to git's clean-up), a list marker such as a lone `-`, or a fence. It stays on
    the line before, past 72. A word longer than 72 (a URL) gets a line of its own and isn't broken.
  - The item is greyed out when wrapping changes nothing, with the reason of the first line past 72 that git keeps
    (`wrapBodyBlocker`, `WrapBodyBlocker`; since 2026-11-05): "Every line fits", "Long lines have no spaces" (words longer
    than 72, which it doesn't break), "Only the subject is long", "No blank line after the subject" (lines that run on
    from it, the subject's paragraph), "Long lines are indented or code" and "Long lines are trailers". Until then it
    always said "Every line fits", also for long lines without a space, which a manual run met. `wrapBody` and the
    reason read the message through one `WrapLayout`. `SortMenuItem.Option`
    gained `isEnabled` for it. The selection stays before the same characters (`offsetAfterWrap`: wrapping only changes
    white space), and Cmd+Z undoes it, as the field's undo keeps the value it is given.
- **The ticket key** (`ticketKeyIn`): the first `[A-Z][A-Z0-9]+-[1-9][0-9]*` in the current branch's short name, not inside
  a longer word, as Jira writes keys. Uppercase only: `hotfix-12` or `release-2` would read as keys. A detached HEAD's
  branch is `HEAD`, which has none. Its form (`ticketKeyStyle`, `TicketKeyStyle`) is the one most of the newest 50
  subjects that aren't merges start with: `PROJ-1: `, `[PROJ-1] ` or `PROJ-1 `, and `PROJ-1: ` when none does.
  - Where the field suggests Conventional Commits types (`ConventionalCommitsMode.suggestsIn`, shared with
    `commitTypeSuggestion`), the key isn't put in front of the subject: it is the first scope instead (`StatusState.scopeKey`,
    `commitScopeChoices`'s `branchKey`, `ConventionalChoice.isFromBranch`, "From the branch name" in its row), as long as
    the typing and a commitlint `scope-enum` allow it.
- **The commit template** (`GetCommitTemplateGitAction`, `IGetCommitTemplateGitAction`, `GetCommitTemplateUseCase`, read
  again with each status): `commit.template` from the repository's config (`IncludedConfigRepository`, so `includeIf`
  counts), `~/` in JGit's user home, a relative path from the working tree's root, where git runs (checked against
  `git commit`'s editor in a linked worktree too), up to 1 MB. A file that can't be read, `~user/` and `%(prefix)/` are
  logged and offer nothing, where git refuses to commit. A bare repository has none.
- **The start** (`messageStart`, `MessageStart`; `StatusState.messageStart` from `MessageStartInputs`, which
  `StatusViewModelExtender` builds from the current branch, the log and the template): the key's prefix, then the
  template; a template that starts with a comment gets an empty line before it for the subject, and the key goes on the
  template's first line. The caret goes at the end of the first line. Only for a plain commit (`CommitMessageSource.NORMAL`,
  not amending), as git uses the template only there.
  - While the field is empty and has the focus, its hint is the start (the placeholder, dimmed), and
    `MessageStartHint` under it says what Tab does ("Tab adds PROJ-482 from the branch name", "Tab starts from the commit
    template", "Tab adds PROJ-482 and the commit template", the template's file in the tooltip). Tab alone writes it
    (`isPlainTab`). Without the focus, the field keeps its usual hint. Chosen over filling the field automatically, as
    git's editor does, which would make a field that fills itself.
  - **Unedited** (`isUneditedStart`, `FinishBlocker.UneditedStart`, `StatusState.isStartUnedited`, which `canCommit`
    checks): git refuses a message that is its template unedited (`template_untouched`: the cleaned message starts with
    the template, cleaned with comments stripped only in the strip mode, and has nothing after it but white space and
    `Signed-off-by:` lines; not in the verbatim mode). Leaf refuses the same, and the key with nothing after it: "Edit
    the commit template first." or "Write the message after PROJ-482.". A template of comments only is an empty
    message first.
- Tests: `BodyWrapTest`, `MessageStartTest` and two in `ConventionalCommitsTest` (domain; the wrap's 2,000 random messages
  keep their words, wrap once and only to fit), `CommitTemplateTest` (data: the template's path against what `git commit`
  puts in its editor, absolute, relative in two worktrees and in `~/`; 13 messages over templates in each clean-up mode,
  where Leaf refuses what git refuses), `MessageStartAndWrapTest` (app, rendered: the state's rules, the ghost, its hint,
  Tab, Shift+Tab, the scope row, the greyed-out item, wrapping from the menu with the caret, undo). 24 mutations of the
  wrap, the key, the start, the template's path and the field were each caught by a named test; counting UTF-16 units
  rather than characters needed the emoji test to have a paragraph that only the right count leaves alone.

**Rebasing a worktree onto the base (fork-only, Phase 3.5, `RebaseWorktreeDialog`, `WorktreeRebaseSteps.kt`):**
"Rebase onto main…" follows the merge items in a worktree row's menu, for a worktree on a branch that is neither the
base nor its local branch (`branchToRebase`): rebasing `main` onto `origin/main` would be a pull. It rebases onto the
base as chosen, `origin/main` too, which is what the row's ↑↓ count against, so it's offered without a local branch.
- `GetWorktreeRebaseUseCase` reads, when the dialog opens (`WorktreeRebase`): the worktree's status and last change,
  and how many commits the rebase replays and brings in (`GetAheadBehindGitAction`). git gets the base's short name
  unless it means something else, as with the merged branch (`refArgument`, shared with the merge): with a tag named
  `main`, `git rebase main` would rebase onto the tag.
- **Refused** (`refusal`), with the button disabled: changes to tracked files in the worktree (git refuses too, and
  Leaf doesn't stash an agent's work in progress), a status that can't be read, a missing folder, and a branch that
  already has every commit of the base. Untracked files don't stop it: git refuses to overwrite one, and changes
  nothing. An agent's recent change is a notice (`RecentChangeNotice`), as in Remove and Merge.
- **Steps** (`rebaseSteps`): `git rebase --no-autostash <base>` in the worktree, then a `SwitchTab` to it that runs only
  when the rebase stopped at conflicts. `--no-autostash` keeps a user's `rebase.autoStash` from stashing changes made
  after the dialog checked; git refuses them instead. The tab stays where it was when the rebase ends, and when it
  stops, the tab shows the worktree's conflicts, with the uncommitted changes selected (`worktreeResultsToShow`).
- The dialog's content is `RebaseWorktreeDialogContent`, which takes the state, so `RebaseWorktreeDialogTest` renders
  it offscreen.

**Merge, cherry-pick, revert and rebase with git (fork-only, `data/git/cli/operations/`):** Merge in the branch menu,
cherry-pick, revert and Rebase run the git CLI, as a terminal would: git's merge engine (ort, which follows a file that
one side renamed), git's messages, every hook that git runs (`pre-merge-commit`, `post-merge`, `post-checkout`,
`post-rewrite`, …), and the identity and signing settings that git reads. JGit ran them until 2026-10-15, and still
does when git can't.
- `GitCliOperations.run` runs `git merge --ff|--no-ff --no-edit <branch>` (`--ff` and `--no-ff` follow Leaf's
  "Fast-forward merge" setting, over `merge.ff`, as with JGit), `git cherry-pick <commit>`,
  `git revert --no-edit <commit>` or `git rebase <branch>` in the working tree, with `GIT_EDITOR=:` and no time limit,
  as git runs hooks.
- A branch is named as `refArgument` (domain, shared with the worktree dialogs) names it: its short name, so that
  git's message says "Merge branch 'feature'" or "Merge remote-tracking branch 'origin/feature'" (and " into dev" off
  `main` and `master`), unless git would take a tag of that name first. JGit's message was "Merge branch 'feature' into
  main" for both.
- They run through `GitCliRemoteCommand`, as git may have to ask: it downloads what a partial clone lacks itself (so
  they don't prefetch, see Partial clones), git-lfs's filter or Leaf's downloads LFS files (see Leaf's LFS client as
  git's filter), and ssh-keygen asks for the
  passphrase of a key that signs commits (`SshPasswordDialog`). So the processing screen has Cancel: git gets SIGTERM,
  removes its lock files, and leaves the working tree as far as it got.
- Stopped at conflicts is exit code 1 with unmerged paths (`git ls-files --unmerged`). Exit code 1 without them is a
  refusal (a rebase with local changes, a merge of something that isn't a commit, a hook that refuses), and so is any
  other code (2 for a merge that local changes stop, 128 for a merge while conflicts are left):
  `GitCliError.CommandFailed` with git's message, in `ErrorDialog`. Merge and rebase return whether they stopped, for
  the toast; cherry-pick and revert give an error, as JGit's did.
- A cherry-pick or a revert of a commit whose changes are already there stops, as in a terminal: the cherry-pick keeps
  `CHERRY_PICK_HEAD` (Abort in the banner), and the revert leaves only `MERGE_MSG`, which Leaf's commit field doesn't
  show without `REVERT_HEAD` (the repository is SAFE).
- The `Selecting…GitAction`s are bound in place of JGit's: git when `GitCliOperations.useGitCli()` (a usable git and
  the askpass helper), JGit otherwise. The "Use git for remote operations" setting doesn't apply. Pull runs
  `git pull` (see Remote operations), and the commit editor's plans `git rebase -i` (see The commit editor).
- `MergeBranchUseCase` deletes its backup snapshot ("Automatically stash uncommitted changes before merge") after a
  merge that completed, as before, and (fork-only) after a failure that changed nothing: HEAD still at the backup's
  first parent and no merge in progress (`IsUnchangedSinceGitAction`), unless the task was cancelled. Each of git's
  refusals used to leave a stash. It's kept after conflicts and after a hook that refuses with `MERGE_HEAD` left.
- The backup's message, and the pulls', names branches, which can hold `'` and `{`. So (fork-only)
  `SnapshotStashCreateCommand` takes a message as text, and formats only its own default patterns with `MessageFormat`,
  where `'` quotes and `{` starts an argument. JGit's `StashCreateCommand` formats any message, so
  `StashChangesGitAction` passes the user's through `messageFormatText`. Tests: `StashMessagesTest`, and two in
  `MergingWithAutostashTest`.
- Tests: `GitCliOperationsTest` (each operation, conflicts, git's refusals, a renamed file, hooks, an identity from
  `includeIf`, a merge signed with an SSH key whose passphrase Leaf asks for, Continue after git's rebase stopped, and
  JGit without git or the helper).

**Cherry-picking a branch's commits (fork-only, 2026-10-22, `domain/cherrypick/BranchCherryPick.kt`,
`data/git/cherrypick/`, `ui/dialogs/CherryPickBranchDialog.kt`):** a branch's menu, in the branches pane and on its label in
the log, offers to copy the branch's commits that the current branch lacks onto the current branch. Cherry-pick was only on a
commit row's menu, and a label's own menu covers the row's, so right-clicking a branch found none. Options 1b and 2b of the
Claude Design board "Leaf cherry-pick from a branch" (`Cherry-pick From a Branch.dc.html`), chosen with the user. A plain
"Cherry-pick" on a branch was turned down: git takes a branch name as its tip commit alone, so a branch of three would lose two
without a word, and the label's menu offering the commit's own item (1c) would sit next to it copying something else.
- **The item** (`branchCherryPickItem`, after Merge and Rebase, `addBranchCherryPick` in `CherryPickContextMenu.kt`): one
  commit is "Cherry-pick commit a4880d1" and runs at once, as the commit row's item does (`CherryPickCommitUseCase`, with the
  branch's tip, as the only commit that the current branch lacks is the tip); several are "Cherry-pick 3 commits…", which opens
  the dialog (`Screen.CherryPickBranch`). None on the current branch, on a detached HEAD (as for Merge and Rebase), when there's
  nothing to pick, or when the only new commit is a merge. Remote branches get it too, the remote part of a shared chip doesn't
  (its local branch's item is the same commits). The side panel builds a `BranchCherryPick` and the log provides one as
  `LocalBranchCherryPick`.
- **The counts** (`GetBranchesAheadGitAction`, `RepositoryDataRepository.branchesAhead`, refreshed after the ref dates with
  BRANCHES, REMOTES, TAGS and LOG, as a commit moves HEAD): one `git --git-dir=<git dir> for-each-ref
  --format=%(refname)%00%(ahead-behind:HEAD)%00%(parent) refs/heads refs/remotes` for every branch, HEAD being the worktree's.
  git before 2.41 doesn't know `%(ahead-behind)`: then `--no-merged=HEAD` says which branches have commits to pick, without a
  count, and the item is "Cherry-pick commits…" (`BranchAhead.count` null). A repository without commits has none. Without a
  usable git there are no counts and no item, as the dialog runs git.
- **The dialog** (`CherryPickBranchViewModel`, `GetBranchCherryPickUseCase`): the commits from `git log --cherry-mark
  --right-only --topo-order --reverse HEAD...<full ref>` (`GetBranchCherryPickCommitsGitAction`, by full ref, so a tag of the
  same name doesn't stand in; parents before children, the order git applies them), each with a check box, every one ticked
  at first. Merge commits (`git cherry-pick` refuses them without `-m`) and commits whose changes the current branch has (`=`
  marks) show greyed, "Merge commit, left out" and "Already applied", and can't be ticked. A partial clone skips
  `--cherry-mark`, whose patch ids read both sides' files, which git would download. git sees a copy that the branch itself
  merged in as one of the branch's own commits, so it isn't marked: picking it comes out empty, and git stops (Skip).
  - **As one commit** (a check box, off at first): `git cherry-pick --no-commit`, then `SQUASH_MSG` gets the messages
    (`squashMessage`, as a worktree's squash merge: one commit's own message, or the branch's name and a line per subject),
    which the commit field then shows. The state is a squash merge's (`isSquashMergeInProgress`), so its banner and Abort
    were reworded to fit both: "Changes staged as one commit. Review them, then commit." and "Undo staged changes".
  - **Refused**, with the button disabled (`refusal`, in this order): a detached HEAD, more than `MAX_CHERRY_PICK_COMMITS`
    (500; merge or rebase instead), nothing to pick, a merge, rebase, cherry-pick or revert in progress (git's sequencer
    included), a status that can't be read, staged changes or conflicts (git refuses staged changes, and `--no-commit` would
    mix them in). Nothing ticked is a note. Unstaged changes are a note: git stops before a commit that changes one of those
    files, and keeps them.
  - **What runs** (`CherryPickPlan`, `cherryPickArguments`): the commands box shows `plan.steps`, and confirming runs the
    same plan through `CherryPickCommitsUseCase` → `GitCliCherryPickCommitsGitAction` → `GitCliOperations.run`, not the
    worktree dialogs' steps runner: cherry-picks make commits, and only `GitCliOperations` has the askpass helper for a signing
    key's passphrase, and Cancel. Commits by full hash.
- **A cherry-pick of several commits that git stopped** (`CherryPickSequence`, `GetCherryPickSequenceGitAction`,
  `RepositoryDataRepository.cherryPickSequence`, refreshed with REPO_STATE): git keeps the commits left in
  `<git dir>/sequencer/todo` (per worktree) and the options in `opts`. A single cherry-pick has none, and a revert's todo
  (`revert` lines) isn't read. JGit reads the repository as cherry-picking only while `CHERRY_PICK_HEAD` is there: not with
  `--no-commit`, nor after local changes stopped a later pick. Leaf's own Commit would have committed the stopped commit and
  left the rest in the sequencer, which then refuses the next `git cherry-pick`; its Abort would have kept the commits already
  picked. So while a sequence waits, from Leaf, a terminal or an agent:
  - the status pane has Abort and Continue, with Skip between them where git stopped at a commit
    (`StoppedOperationButtons`, `canSkipCherryPick`: `CHERRY_PICK_HEAD`, not `--no-commit`), conflicts open or not, and
    Cmd+Enter continues. Where nothing is staged (the commit came out empty), Skip takes Continue's place, as before. Not
    after `--no-commit`, where git's skip also drops what the commits before it staged, nor after local changes stopped a
    pick (no `CHERRY_PICK_HEAD`), where it would leave out the next commit, which no one has seen (both probed on git
    2.54). Skip is in the neutral style, as Abort is the red one. It asks first, and says how many files' changes, staged
    or with conflicts, are lost (`SkipCherryPickCommit.discardedFiles`, `skipDiscards`);
    `StatusAction.ContinueCherryPick`, `SkipCherryPick`, `AbortCherryPick` → `CherryPickSequenceUseCase` →
    `GitCliCherryPickSequenceGitAction` (`git cherry-pick --continue|--skip|--abort` through `GitCliOperations.run`);
  - Continue writes the field's message to `MERGE_MSG` first when git commits the stopped commit
    (`continueCommitsStoppedCommit`: `CHERRY_PICK_HEAD` and not `--no-commit`), as git takes it from there and cleans it as
    `git commit` does (comments dropped, probed);
  - each stop has its own message: `PersistedCommitMessage.mergeMessageStop` is `CHERRY_PICK_HEAD` (or `REVERT_HEAD`), the
    key of the field's `MERGE_MSG` flow, so the field starts over with the next commit's message when git stops again, as
    at a rebase's edit stops. In the first version, the field only filled while blank, so it kept the first stop's
    message, which Continue then committed for the next one;
  - rules probed on git 2.54 (`FinishBlockers.kt`): conflicts block Continue (git: "Committing is not possible"), and an empty
    message when it commits (git: "Aborting commit due to empty commit message"); unstaged changes don't (git goes on, and
    stops, changing nothing, at a later pick that touches them). Skip takes Continue's place when nothing is staged where it
    would commit, as git then says "The previous cherry-pick is now empty". Skip asks first (`SkipCherryPickCommit`);
  - the banner (`OperationInProgress.isSequence`): "Cherry-pick stopped at conflicts in 2 files. Resolve them, then continue
    it." or "Cherry-pick in progress. Continue it to pick the rest.", ahead of a squash merge's;
  - Abort asks (`AbortOperation.Operation.CHERRY_PICK_SEQUENCE`): git puts the branch back where it was, taking the commits
    already picked off, and keeps unstaged changes in other files (probed). After `--no-commit`, git's abort also removes
    the `SQUASH_MSG` that Leaf wrote (as `git reset --merge` does), which would make the next staged change look like a
    squash merge: `CherryPickingBranchTest` checks it, as a mutation that removed Leaf's own deletion found it redundant.
- After a pick as one commit, and after a cherry-pick of several commits that stopped at conflicts, the tab selects the
  uncommitted changes (`worktreeResultsToShow`).
- **Not done:** a revert of several commits that git stopped (the same sequencer, and Leaf's Commit has the same problem);
  picking another branch's commits onto a branch that isn't checked out.
- Tests: `BranchCherryPickTest` (domain: the item, refusals, the plan, the todo), `CherryPickGitActionsTest` (data: counts
  against `git rev-list --count` and the merge parents, a linked worktree, an empty repository, git without
  `%(ahead-behind)` through a fake git; the commits against `git rev-list --reverse --topo-order`, the marks, the limit, a tag
  of the same name; the sequence against git's todo, `--no-commit`, a single pick, a revert, a linked worktree),
  `CherryPickingBranchTest` (a `TestTab`: picking, as one commit, Continue with the field's message, Skip of an empty
  commit and of one with its conflicts open, each stop's own message, Abort, the `SQUASH_MSG` removed, the refusal), `CherryPickBranchDialogTest`, `CherryPickMenuTest`, `CherryPickSequenceStatusTest`
  (rendered and rules). 19 mutations were each caught by a named test; a 20th, Leaf's own removal of `SQUASH_MSG` after an abort, survived because git's abort removes it, and that code went. Skip with conflicts and each stop's message: 6 more, each caught. The dialog was rendered in both themes with a long branch name, which found the
  "Already on <branch>" reason squeezing the subject to a few letters.

**Changes that git sets aside (fork-only, `data/git/cli/operations/Autostashes.kt`):** Leaf's merges, rebases and
pulls run git without `--no-autostash`, so the user's `merge.autoStash` and `rebase.autoStash` apply, as in a
terminal: git sets local changes aside (a stash commit) and puts them back when the operation ends. Findings from git
2.54 are in the tests.
- A rebase's (`rebase-merge/autostash`) is git's to the end: Leaf's Continue, Skip and Abort run git for a rebase that
  git started.
- A merge's waits in `MERGE_AUTOSTASH` until the merge is committed or aborted, even after a clean `--no-commit` or
  `--squash` merge (the worktree merge dialog). `git commit` puts it back after any commit, and `git merge --abort`
  after the reset; `git reset --hard`, `git reset --merge` and `git merge --quit` store it in the stash list instead.
  Leaf commits with JGit and aborts with JGit's hard reset or `git reset --merge`, so it puts it back itself:
  - `PutBackMergeAutostashGitAction`, after every Leaf commit (`DoCommitUseCase`) and after Abort of a merge,
    cherry-pick or revert (`ResetRepositoryStateUseCase`): `git stash apply <id>`, else
    `git stash store -m autostash <id>`, then `git update-ref -d MERGE_AUTOSTASH <id>`, as git's
    `apply_save_autostash_ref`. A failure leaves the ref, so nothing is lost, and is only logged.
  - `AbortSquashMergeGitAction` takes the ref out first, as `git merge --abort` does, then runs `git reset --merge` and
    puts it back. When git refuses, the ref goes back, and the squash merge waits as before.
  - Left behind, the next `git commit` in a terminal put the changes back without a word, maybe days later and on
    another branch; `git reset --hard` or the next `git merge` stored them. Leaf left it behind until 2026-10-16.
  - git keeps it per worktree, and with the reftable backend it isn't a file, so Leaf asks git
    (`git rev-parse -q --verify MERGE_AUTOSTASH`).
- **When they don't go back** (they conflict with the result, changes made since are in the way, or an untracked file
  is where a staged new file of the user's was, which a `git rebase --abort` meets too), git stores them in
  the stash list as "autostash", and still exits with 0: after a merge or a rebase, Leaf says "Merge completed" while
  files have conflicts. So `GitCliOperations.run` compares the stash list's newest entry before and after a merge or
  rebase that exits with 0 (`noticeIfKept`: a new one named "autostash"), and the put-back reports its own.
  - Both add an `AutostashNotice` (what set them aside, when they were put back, and the files with conflicts, empty
    when the apply was refused) to `RepositoryStateRepository.autostashNotices`. The tab shows each in
    `AutostashNoticeDialog` (`Screen.ChangesInStash`), with the setting, the files and "autostash" in the monospace
    font, until OK. It isn't a toast, which would be gone before it's read, nor an `ErrorDialog`, as the commit or
    abort succeeded.
- Tests: `AutostashesTest` (each case of the put-back against `git commit` in a twin repository, a linked worktree, a
  reftable repository when git has the backend, and another tool's stash made meanwhile), `MergingWithAutostashTest`
  (Merge, Leaf's commit and Abort, the squash Abort and commit, and the backup, in a `TestTab`),
  `GitCliOperationsTest` (a rebase's notice, after Continue and Abort too, and none when the changes go back),
  `AutostashNoticeDialogTest`.

**A rebase that git started (fork-only, `data/git/rebase/GitCliRebase.kt`):** Continue, Skip and Abort, in the status
pane and the banner, run `git rebase --continue`, `--skip` or `--abort` for a rebase that git started: Rebase in the
branch menu (see above), "Rebase onto", a terminal or an agent. A rebase that JGit started (Rebase when git can't run
it, or an interactive one that a Leaf before 2026-10-26 started) stays with JGit.
- `isRebaseStartedByGit`: a `rebase-apply` folder (git's apply backend), or a `rebase-merge` folder without JGit's
  `onto_name` file, which git 2.54 doesn't write. The `Selecting…RebaseGitAction`s are bound to the domain
  interfaces, and use JGit when git can't run (`GitCliOperations.useGitCli()`).
- Neither can go on with the other's (probed on git 2.54 and JGit 7.7): JGit's continue committed git's `message` file
  as it was, with its `# Conflicts:` lines, and its continue, skip and abort left `MERGE_MSG` (the stopped commit's
  message, which a commit from a terminal would take) and `REBASE_HEAD`. JGit doesn't know git's other todo commands
  either (`exec`, `update-ref`, `label`). git refuses to continue JGit's ("could not commit staged changes").
- git runs through `GitCliOperations.run`, with `GIT_EDITOR=:`, so it keeps the stopped commit's message, without its
  comment lines, and with no time limit, as it runs hooks. A user's own `GIT_EDITOR` would otherwise open, or fail
  without a terminal.
- Continue and Skip return whether the rebase stopped again at a later commit's conflicts (exit code 1 with unmerged
  paths for git, `STOPPED` for JGit), which the toast then says.
- **Unstaged files** (probed 2026-10-19, `RebaseWithUnstagedFilesTest`): git's Continue refuses unstaged changes to
  tracked files, modified or deleted, a staged file changed again and a resolved file edited again ("You must edit all
  merge conflicts and then mark them as resolved using git add"), in the merge and the apply backend, and goes on with
  untracked files. JGit's continues with all of them. With nothing staged, git's merge backend drops the commit, its
  apply backend refuses, and JGit does nothing (`NOTHING_TO_COMMIT`). Skip keeps untracked files and discards changes
  to tracked ones, staged or not, in all three. The status pane's rules for them are in the commit field (see What
  disables the primary button).
- A rebase that git started writes `rebase-merge/interactive` even when it isn't interactive, so JGit reads it as
  `REBASING_INTERACTIVE`. Leaf shows it as processing commits, as any rebase with a `rebase-merge` folder (see The
  commit editor, Upstream's list removed).
- git signs the commits that it makes during a rebase as `commit.gpgSign` says, with its own gpg or ssh-keygen rather
  than Leaf's signers. ssh-keygen asks for a key's passphrase in Leaf's dialog, through the askpass helper (checked
  with a merge, as above). Until 2026-10-15 Continue and Skip ran without it.

**Skipping a rebase's commit with conflicts (fork-only, 2026-10-22, `domain/rebase/RebaseSkip.kt`,
`data/git/rebase/GetRebaseStopGitAction.kt`, `ui/dialogs/SkippedCommitsDialog.kt`):** at a commit that a rebase stopped at,
conflicts open or resolved, the status pane's buttons are Abort, Skip and Continue (`StoppedOperationButtons`, as for a
cherry-pick of several commits). Skip was offered only where the commit had come out empty. Asked for by the user after the
cherry-pick's, with the five guards that the discussion proposed:
- **Only where nothing outside the commit is lost** (`rebaseSkipOtherChanges`): git's `rebase --skip` and JGit's skip reset
  every tracked file, so an edit to another file, in no commit, went too (both probed: git 2.54, JGit 7.7; untracked files
  are kept). While such files have unstaged changes, Skip is disabled, and its tooltip says "Stash or discard the changes to
  2 other files first". A file of the commit, staged or with conflicts, edited again, is the commit's and doesn't block it.
  A file added with `git add -N` blocks it, as `git rebase --skip` deletes it (see Intent-to-add files).
  `SkippingRebaseCommitsTest` pins both engines' reset, so the block can go if either stops.
- **The confirmation names the commit** (`ConfirmableAction.SkipRebaseCommit`, now with the commit, subject, branch and
  files): "Leave a4880d1 "Show the unread bar" out of fix/unread-bar?", and with changes "Its changes in 2 files are
  discarded, resolved conflicts included. Abort before the rebase ends to bring everything back." The empty commit's Skip
  gets the same dialog, naming it, without the warning.
- **The stopped commit** (`RebaseStop`, `RepositoryDataRepository.rebaseStop`, refreshed with REPO_STATE): `REBASE_HEAD`,
  which git writes at each stop of both backends, or `rebase-merge/stopped-sha`, which JGit writes; `head-name` for the
  branch; an edit stop (`rebase-merge/amend`) gets no Skip (`canSkipRebaseCommit`), as it already applied the commit.
- **Both engines:** JGit's skip at a conflict leaves the commit out and goes on, as git's does (probed), so JGit's
  rebases get it too; the guard above applies to both.
- **A lasting note** (`SkippedRebaseCommits`, tab-scoped, by git dir; `ReportSkippedRebaseCommitsUseCase`): Skip of a commit
  with changes records it (`SkipRebaseUseCase(skipped)`, `StatusAction.SkipRebase(skipped)`). The refresh of the repository
  state reports, once the worktree isn't rebasing, the recorded commits that HEAD doesn't contain
  (`GetCommitsOnHeadGitAction`): an abort put the branch back with them, so it says nothing. They go to
  `RepositoryStateRepository.skippedCommitsNotices`, which the tab shows in `SkippedCommitsDialog`
  (`Screen.SkippedCommits`): "Commits left out of fix/unread-bar", the hashes and subjects (selectable), "Cherry-pick them
  back" (`RepositoryTabViewModel.cherryPickBack`, `CherryPickCommitsUseCase`, oldest first) and OK. However the rebase
  ended, in Leaf or a terminal. In memory: a restart in the middle of a rebase forgets them; the reflog has them.
- Tests: `SkippingRebaseCommitsTest` (data, a `TestTab`: the stop that git and JGit leave, an edit stop, Skip with conflicts
  open and the notice, an abort with none, an empty commit not listed, both engines' reset of other files),
  `RebaseSkipStatusTest` (the rule, the block, the buttons and the notice rendered), the dialog in
  `ConfirmActionDialogTest`. 8 mutations, each caught by a named test.

**Squashing, fixing up and rewording a branch's commits (fork-only, upstream issue 73, 2026-10-23,
`docs/fork/squash-and-rebase.md`, `domain/rewrite/`, `data/git/rewrite/`):** part A of the plan, quick actions that
rebuild a branch's commits from git's own trees, so nothing is replayed, nothing stops at conflicts, and the working
tree stays as it is. Part B, the commit editor, is the next section. Chosen with the user from a working mockup
(Claude Design, "Leaf squash and interactive rebase"): A then B, Shift-click for a range, newest first, onto the latest
main, and every new message edited before anything is applied.
- **The items** (`ui/context_menu/RewriteContextMenu.kt`, `CommitRewrite`, given to the log as `LocalCommitRewrite`): a
  commit row has "Edit message…", "Squash into parent…" and "Fixup into parent" before Checkout; a Shift range's menu
  (`SelectedCommitsMenu`) "Squash N commits…" first; a local branch's (side panel, log chip, worktree row) "Squash branch
  into one commit…" in a group of its own. "Fixup into parent" runs at once, keeping the parent's message, with Undo.
  - An item that can't be used stays in the menu, faded, with why at its right (`rewriteRefusalText`): "On main", "Its
    parent is on main", "Includes a merge", "Not one after another", "On 2 branches", "In a rebase". A small change to
    upstream's `ContextMenu.kt`: `ContextTextEntry.isEnabled`, which `TextEntry` fades (45%) and doesn't click.
  - "Fixup into parent" is faded with "Names “Add the parser”" (cut after a word within 24 characters) on a commit
    whose subject is `fixup! X`, `squash! X` or `amend! X` and names another of the line's commits than its parent
    (`BranchLine.commitToFixUp`, `RewriteRefusal.NamesAnotherCommit`): the fix would go into the wrong commit, and
    moving it is part B's. The commit named is the one that `git rebase --autosquash` puts it under (`autosquashTarget`,
    `SquashMessage.kt`): past the prefixes, repeated too, the oldest commit with that subject (git's `%s`: the first
    paragraph's lines joined), else the one whose hash starts with it (4 hex digits on), else the oldest whose subject
    starts with it. A parent with that subject counts as named though an older commit has it too, and a subject that
    names nothing on the line fixes up into the parent. "Squash into parent…" stays: its dialog shows both messages.
    Chosen with the user on 2026-10-23, after a demo with a `fixup!` commit above another commit, keeping git's name.
- **What the menus read** (`BranchLines`, `BranchLine`, `domain/rewrite/`; `GetBranchLinesGitAction`): every local
  branch's own commits, refreshed with the branch counts (`RepositoryDataRepository.branchLines`, after ALL, a ref change
  or LOG). One `RevWalk`: a branch's own commits are those that its base (`WorktreeBaseBranch.effective`) doesn't reach,
  and its line is the first-parent chain among them, newest first, up to `MAX_LINE_COMMITS` (2,000; past it the line's
  oldest commits can't be joined, `TooManyCommits`). `pushed` is the line's commits that its upstream has. A commit on
  several lines is the current branch's (a branch made at another's commit shares its line), or refused. A worktree in
  the middle of a merge, rebase, cherry-pick, revert, bisect or `git am` with the branch disables them
  (`RepositoryOpenViewModel.rewriteBusyWith`), and the engine refuses it too (`branchPlace`).
- **The engine** (`RewriteBranchGitAction`, `BranchRewrite`, `RewriteGroup`, `BranchRewriteResult`): each new commit is
  `git commit-tree <tree of the group's newest commit> -p <new parent> -F -`, with the author, email and date of the
  group's oldest commit (`GIT_AUTHOR_*`), git's committer and `-S` when `commit.gpgSign` says so (`commit-tree` ignores
  it), through `GitCliRemoteCommand` (ssh-keygen's passphrase dialog, Cancel). The commits after the groups are made again
  with their own trees, messages, authors and other parents. A commit made again keeps its message's bytes and its
  `encoding` header (`-c i18n.commitEncoding`), where `git rebase` makes UTF-8 of them. A new message is cleaned as
  `git commit` cleans an edited one (`cleanCommitMessage`).
  - Then one `git update-ref -m "squash: <subject>" <branch> <new> <old>`, which refuses a branch that moved
    (`BranchMoved`), run in the worktree that has the branch checked out (`BranchPlace`), or in the tab's: git then writes
    that worktree's HEAD reflog too, as after `git rebase`. Then `git hook run --ignore-missing --to-stdin=<list>
    post-rewrite -- rebase`, with what `git rebase -i` gives for the same todo.
  - Refused before anything moves: a commit not on the branch's line (`NotOnLine`), a group that joins a merge
    (`JoinsMerge`), a merge after the rewritten commits whose other parent has them, from a branch that started on this
    one, which would bring the old commits back (`MergedAgain`), an empty message.
- **The dialog** (`ui/dialogs/RewriteCommitsDialog.kt`, `Screen.RewriteCommits`): the commits newest first, the message
  focused with the caret after its subject, "Start from" for a squash (`SquashMessageStart`: "Subjects as a list", the
  default, starts from the first subject that says something, not `wip`, `fixup!` or `squash!`, with a list of the
  others; "All messages"; "Oldest message"), and the pushed commits that a force push has to replace ("3 commits that
  this rewrites are on origin/x…", the range's and every commit after it). ⌘↵ confirms. Disabled while git's clean-up
  leaves the message empty, and while a reword's message, as the clean-up reads it, is the commit's own: it would only
  make new commits.
  - The message field is the dialog's own (`MessageField`), with the outlined fields' look: the shared
    `AdjustableOutlinedTextField` centres one line in its border. Its request for the focus comes after the field, inside
    the dialog: one before `IconBasedDialog` lost to `MaterialDialog`'s own.
- **The strip and Undo** (`ui/RewriteStrip.kt`, `repositoryopen/RewriteNotice.kt`; `TaskType.RewriteBranch` and
  `UndoBranchRewrite`, no toast): "Squashed 2 commits into one on claude/parser-cache." in the `successStrip` style under
  the toolbar, with "origin/x still has the old commits…" and "Push with force…" (the force push's confirmation, for the
  tab's own branch) when pushed commits changed, Undo and ×. It stays until closed or the next rewrite. The log selects
  the commit that the rewrite made once the refresh has it (`selectOnceLogged`), and after Undo the old tip. Undo
  (`UndoBranchRewriteGitAction`) is the `update-ref` back, expecting the new tip; then "Undone: x is back at 223cba0.".
- **On top of the latest main** (A4; `OntoBase`, `OntoBaseCheck`, `GetOntoBaseCheckGitAction`, `data/git/rewrite/OntoBase.kt`):
  "Squash branch into one commit…" has "On top of the latest main · 001cd3e, 1 new commit", checked when the dialog opens
  with `git merge-tree --write-tree --name-only --no-messages <base tip> <branch>` (git 2.38 and later): checked when
  clean, off and disabled with "Conflicts with main in parser.kt" or "Your changes to NOTES.md are in the way" (three
  names, then "and N more"), not there when the branch has the base's tip, there's no base, or git is older. Squash waits
  for the check. The one commit has the merge's tree and the checked base commit as its parent.
  - A checked-out branch's files move with `git read-tree -m -u <old> <new>`, then the `update-ref`; when that's refused
    the files go back the same way (`moveBranchWithFiles`). Probed on git 2.54: `reset --keep`, the plan's first choice,
    refuses in the same cases but unstages every staged change, where `read-tree` keeps them staged. Undo moves back the
    same way. The reflog says `squash onto main: <subject>`.
  - **In the way** (`filesInTheWay`, in the dialog's check and again just before the move): tracked files that the move
    changes and that have uncommitted changes, and anything on disk where it adds a file or a folder, untracked or
    ignored. `read-tree` overwrites an ignored file there without a word, as git counts ignored files as expendable,
    and it may be a local `.env`. Refusals at run time are `ConflictsWithBase` and `ChangesInTheWay`, in `ErrorDialog`.
- Dropping, moving and editing commits, which can stop, are the commit editor's (next section).
- Tests: `BranchLineTest`, `BranchLinesTest`, `SquashMessageTest`, `FixupTargetTest` (domain); `AutosquashTargetTest`
  (the commit each `fixup!`, `squash!` and `amend!` subject names, against the todo of `git rebase -i --autosquash`,
  read by a sequence editor that exits 1, which leaves the branch as it was); `RewriteBranchGitActionTest` (a squash, a fixup
  and a reword give commit for commit what `git rebase -i` gives for the same todo with the same committer date, in a
  twin repository; `post-rewrite`, the three places a branch can be, the refusals, merges after the range, signing, a
  message's bytes, Undo), `SquashOntoBaseTest` (the tree that `git rebase main` ends with, local changes kept or in the
  way, an ignored file, conflicts, another worktree, Undo, the check), `GetBranchLinesGitActionTest`,
  `RewritingBranchesTest` (a `TestTab`); `RewriteMenusTest`, `RewriteCommitsDialogTest`, `RewriteStripTest` (app). 47
  mutations across A1 to A4 were each caught by a named test; one more survived, as the code it changed (a special case
  for HEAD) wasn't needed, and that code went. Six of the fixup rule were each caught too, one after a test was added
  (a subject read as its first line only). The menus, the dialogs, the strip and Undo ran in the real
  tab through the Dagger graph in a temporary harness, in both themes, against a branch pushed to a bare `origin`.

**The commit editor: a plan-first interactive rebase (fork-only, upstream issue 73 part B, 2026-10-23 to 2026-10-26,
`docs/fork/commit-editor.md`, `domain/rewrite/`, `data/git/rewrite/`, `ui/commiteditor/`):** an editor that plans a
branch's rebase before anything runs, checks the plan while it's edited, and says before Start whether and where it
stops. It replaced upstream's interactive rebase list, which JGit started before the list was edited. Decided with the
user from round 3 of a working mockup (Claude Design, "Leaf squash and interactive rebase", `Commit Editor.dc.html`):
1a, 2a, 3a, 4a, and yes to 5, 6 and 7 (the doc's section 3).
- **The items** (`RewriteContextMenu.kt`, `CommitRewrite`'s `onEditor` and `onDrop`): "Interactive rebase…" on a local
  branch (side panel, log chip, worktree row), "Interactive rebase from here…" on a commit row (that commit included,
  as IntelliJ does), "Interactive rebase of these 3 commits…" on a Shift range, and "Drop commit…" on a commit row,
  faded with part A's reasons. The mockup's "Edit branch commits…" and "Edit these in the rebase editor…" were renamed
  with the user (2026-10-26) to match the editor's title.
- **The plan** (`RebasePlan`): rows oldest first (shown newest first), each a commit of the branch's line (part A's
  `BranchLine`) and an action (pick, reword, squash, fixup, edit, drop); the groups they make; the first kept row can't
  join; a message per group, from `SquashMessageStart`; onto the latest base or where the branch started (`withOnto`).
  "Put them there" puts `fixup!`, `squash!` and `amend!` commits under the commits they name, as
  `git rebase --autosquash` does (`withFixupsPlaced`, `autosquashTarget`).
- **The check** (`CheckRebasePlanGitAction`, `PlanCheck`): the plan replayed without a working tree. Per group, a tree
  chain from the new parent's tree: the commit's own tree where nothing before it changed, else
  `git merge-tree --write-tree --merge-base=<c>^ <tree> <c>` (git 2.40 and later). Each group gives a tree, is left out
  empty, conflicts with its files (the plan stops there), or stops to be edited. Results are kept by (parent tree,
  commit). A partial clone checks with `GIT_NO_LAZY_FETCH=1`, and a blob it lacks makes the plan "may stop". It also
  gives the files in the way (`PlanCheck.inTheWay`) for a plan that runs through on a checked-out branch. On 40 random
  plans, `git rebase -i` with the same todo stopped where the check said, with the same files, and gave its trees
  otherwise.
- **A plan that doesn't stop** (`RunRebasePlanGitAction`), "Rewrite 7 commits", is applied at once from any tab, as
  part A's rewrites: `commit-tree` per group (its first commit's author and date, git's committer, `-S` per
  `commit.gpgSign`), one `update-ref` that expects the old tip, `moveBranchWithFiles` for a checked-out branch, and
  `post-rewrite` with git's list. Its commits are byte for byte what `git rebase -i` makes from the same todo. Undo as
  in part A; the reflog says `rebase: <subject>` or `rebase onto main: <subject>`.
- **A plan that stops** (`StartRebasePlanGitAction`), "Start rebase", runs `git rebase -i --empty=drop --force-rebase
  --autostash|--no-autostash --onto <onto> <upstream> <branch>` in the worktree that has the branch, else in the tab's,
  where git checks it out first (choice 2a), through `GitCliOperations.run`.
  - Leaf's todo (`rebaseTodo`) replaces git's whole: `GIT_SEQUENCE_EDITOR` copies it, so `rebase.autoSquash`,
    `rebase.updateRefs` and the cherry-picks git leaves out never reach the rebase, and it lists every commit, as
    `rebase.missingCommitsCheck=error` asks.
  - New messages ride in twins: `commit-tree` of a group's first tree, its new message and its author, picked in its
    place, with `GIT_EDITOR=:`. git opens an editor for `reword`, `squash` and a Continue after a conflict, so a
    terminal's Continue would have shown the old message.
  - `rebase-merge/leaf-plan` (`PlanRecord`) keeps the plan and each twin's original, for "Back to the plan" after a
    restart. The tab switches to the worktree where it stopped.
  - Where Leaf's LFS filter applies, the LFS objects that the rebase checks out are downloaded before git starts
    (`LfsCheckout.Replay`, from the todo's `replayed`, see Downloaded first under Remote operations), so a download
    that fails changes nothing.
- **Uncommitted changes where a plan stops** (choice 3a): in the tab's worktree, the box "Set my 2 uncommitted changes
  aside, and put them back after the rebase" (`--autostash`), which Start waits for; in another worktree, refused
  ("leaf-wt has 2 uncommitted changes."), with an agent's change of the last 5 minutes said too. A plan that doesn't
  stop keeps them, unless the files it changes have them.
- **The editor** (`ui/commiteditor/`: `CommitEditor`, `CommitEditorPanel`, `PlanNotes`; state in
  `repositoryopen/CommitEditorController.kt`) takes the centre pane, folds the branches pane (its width kept) and holds
  the changes pane open for its panel (`ChangesPaneNeed.CommitEditor`).
  - Rows with an action pill, whose menu shows each key at its right (`SortMenuItem.Option.shortcut`), and tags:
    "Stops · cache.txt" on the first stop only, "In main" for a group that comes out empty, "moved" (outside a longest
    run in the original order), "+2" and "picked". The panel: the commit that the row becomes, its message, Start from,
    the files, "conflicts".
  - The footer (`PlanFooter.kt`: `planFooter`, `PlanNote`, `PlanPlace` from `GetPlanPlaceUseCase`, `planRowMarks`):
    "5 commits → 4 · 1 joined · reordered", then only lines to act on (where it stops, where it runs, "Checks out
    claude/parser-cache here first.", what is in the way, the pushed commits), Reset the plan, Cancel and Start.
  - Keys: ↑↓, P R S F E D, ⌥↑↓ and dragging (upstream's `RowDragSorting`) move a row, ⌘↵ (Ctrl+Enter) starts, Esc
    (`CloseableView.COMMIT_EDITOR`) cancels. The buttons don't show the keys, as no other button does.
  - The check runs 150 ms after each change, through a shared flow that replays the last plan to a `collectLatest`:
    without the replay, a plan sent before the collector had started was never checked. An answer counts only for the
    plan it was asked about; a failed check is `PlanStop.Unknown`, which replays with git.
  - A plan closed with Cancel opens again as it was while the branch's tip and commits stay (choice 6, per tab and
    branch); Reset the plan starts over. The message field keeps its own text while typed in, and takes the plan's when
    anything else changed it (`CommitEditorState.messageVersion`): the state reaches the view a frame after a key.
  - The `fixup!` strip is the notices' strip (`warningStrip`) with a "Put them there" button right after its text: in
    the selection's blue (1.06 : 1 against a selected row), with a link at its far end, the user couldn't find it.
    Reset the plan and Cancel have no fill and a line in the secondary text's colour: a role made them red in Classic,
    and without a line Reset read as text.
- **Drop commit…** (`ui/dialogs/DropCommitDialog.kt`, `Screen.DropCommit`, choice 4a): the commit, its files, the
  check's notes, then "Drop commit" (red, with Undo after) or "Drop and rebase".
- **A stop:** while the tab's worktree rebases a plan (`planRecord`), the banner has "Back to the plan" before Abort,
  which asks first (`ConfirmableAction.BackToRebasePlan`), aborts, waits for the branch to be back at the plan's tip and
  opens the editor with `PlanRecord.planOn`. When such a rebase ends and the branch moved, from Leaf or a terminal, the
  strip says what the plan did ("Rebased claude/parser-cache: 5 commits → 4.", `RewriteNotice.ofPlan`, or `ofRecord`
  after a restart), with Undo. An abort says nothing.
- **main's own unpushed commits** (decision 5): the base branch's line is the commits that its upstream lacks, so part
  A's items and the editor work on them, and a commit that the upstream has says "On origin/main".
- **Upstream's list removed** (decision 7: deleted, not left unreachable): `ui/RebaseInteractive.kt` and its view model
  code, the commit menu's "Rebase interactive", JGit's interactive start and resume (`StartRebaseInteractiveGitAction`,
  `ResumeRebaseInteractiveGitAction`), reading the todo, `RebaseLine` and three task types; 23 files. A sync shows
  modify/delete for them: keep the deletion. `RebaseInteractiveState` keeps `None` and `ProcessingCommits` (an edit
  stop's Amend). A rebase whose todo hasn't started (`rebase-merge` without `done`, as `git rebase -i` in a terminal
  leaves while its editor is open) shows as any rebase in progress, where the list took it and offered to finish it
  with JGit.
- **Not as `git rebase -i`:** a plan that doesn't stop runs no `pre-rebase`, `prepare-commit-msg` or `post-commit`, as
  part A's rewrites don't; a stopping plan's `post-rewrite` list names twins. Not built: merges among the commits that
  a plan replays (refused, as replaying one means merging again), branches stacked on this one (`--update-refs`),
  `exec` lines.
- Tests: `RebasePlanTest`, `RebaseTodoTest`, `PlanRecordTest`, `PlanFooterTest`, `GetPlanPlaceUseCaseTest`,
  `BranchLinesTest` (domain); `CheckRebasePlanGitActionTest`, `RunRebasePlanGitActionTest`,
  `StartRebasePlanGitActionTest`, `GetBranchLinesGitActionTest` (data, against git 2.54 in twin repositories: random
  plans, Continue from Leaf and from a terminal, `rebase.missingCommitsCheck`, `rebase.updateRefs`, `rebase.autoSquash`,
  `rebase.autoStash`, a branch checked out nowhere, here and in another worktree); `CommitEditorControllerTest`,
  `CommitEditorViewTest`, `DropCommitDialogTest`, `RewriteMenusTest`, `RewriteStripTest` (app). The real tab ran through
  the Dagger graph in a temporary harness against `/tmp/leaf-commit-editor-demo.sh`'s repository, and the user ran it by
  hand (2026-10-26). 22 mutations of B5 were each caught by a named test.

**Remote operations (fork-only, `data/git/cli/remote/`, `data/git/cli/askpass/`):** push, fetch, pull, clone, and
adding and updating submodules run the git CLI, and git-lfs downloads LFS files when it's installed (stages 1 to 5 of
`docs/fork/remote-operations.md`).
- Push and remote branch deletion run `git push --porcelain --progress` (`GitCliPushBranchGitAction`,
  `GitCliDeleteRemoteBranchGitAction`). JGit's deletion, the fallback, returns the push's failure and keeps the
  remote-tracking branch; it used to delete that branch and report success.
  - Since 2026-10-23 a remote branch is deleted with `--force-with-lease=<branch>:<commit>`, the commit Leaf showed
    (JGit: `RefLeaseSpec`), so one that someone pushed to since the last fetch stays (`RemoteBranchChangedError`). git
    refuses an already deleted branch the same way (`stale info`), so the server is asked then (`serverTips`,
    `ServerBranches.kt`, one `git ls-remote`): a branch it doesn't have only loses its remote-tracking branch, as
    before. JGit reports that case as `NON_EXISTING`, not a refusal. The error carries the server's commit (`now`, from
    `ls-remote`, or JGit's advertised ref) and the one shown (`was`), and `ErrorDialog` then asks instead of only saying
    it ("Delete origin/x anyway?", Cancel or Delete anyway, `onDeleteRemoteBranchAnyway`): "anyway" deletes with that
    commit as the lease (`RepositoryTabViewModel.deleteRemoteBranch`), so a further push still stops it. Leaf doesn't
    overrule an explicit choice: it says what changed, and the user decides. The branch's name on the server comes from
    the fetch refspec (`serverRefOf`, shared with the batch delete); it used to be `refs/heads/` plus the tracking name.
    `serverTips` asks the server that the remote pushes to (`git remote get-url --push --all`): `git ls-remote <remote>`
    asks its fetch URL, a fork or a mirror when `pushurl` points elsewhere. It asks by the remote's name when both are
    the same, so that the remote's own settings apply, and a remote with several push URLs gets `SeveralPushUrlsError`;
    the single delete then reports git's refusal.
- Fetch runs `git fetch --progress --prune <remote>` for each remote in turn (`GitCliFetchAllRemotesGitAction`), so
  one that fails doesn't stop the others. The failures come back together as `FetchRemotesError`. A remote whose
  dialog the user closed isn't reported, as with JGit ("Cancelled authentication").
  - Fetch all (the toolbar's Fetch, `FetchAllBranchUseCase`) refreshes the remote branches, the tags and the log
    (fork-only, 2026-10-23). Upstream's refreshes only the log, which walks from the refs on disk, so new commits
    showed while their labels and the side panel's Remotes, which come from the remote branches, stayed where the
    branches were before. The file watcher can't make up for it: it ignores changes during a task and for 1.5 s after.
    Test: `FetchingAllRemotesTest`.
- Pull runs `git pull` (`GitPullGitAction`) through `GitCliOperations.run`, as Merge runs `git merge`: git fetches,
  then merges or rebases with its own engine (ort, which follows renames), its messages (`Merge branch 'main' of
  <url>`, and ` into feat` off `main` and `master`), its hooks and git-lfs's filter. A rebase starts from the fork
  point, so the commits that a force-pushed upstream replaced are left out; JGit's rebase onto the fetched commit
  replayed them, and could stop at their conflicts. JGit pulled until 2026-10-16.
  - Merging or rebasing is Leaf's choice, passed as `--no-rebase` or `--rebase`, so `pull.rebase` and
    `branch.<name>.rebase` don't apply, as with JGit. An explicit `--no-rebase` merges even with `pull.ff=only`, and
    Leaf's Pull button passes one too, so Leaf reads `pull.ff` with `git config` (for `includeIf`) and adds
    `--ff-only` when it's `only`, as JGit refused. `--rebase` ignores `pull.ff`, as JGit's rebase did.
  - What is pulled is what JGit's `PullCommand` pulls (`pullSource`, which refuses a detached HEAD, or a merge or
    rebase in progress, before git runs): with an upstream, git gets no remote and no branch, so it fetches the whole
    remote, or fetches nothing for a local upstream (remote `.`); otherwise Leaf names the chosen remote branch, or the
    branch of the same name on `origin`. A branch without commits takes the pulled commit.
  - `merge.autoStash` and `rebase.autoStash` apply (see Changes that git sets aside). When the changes that git set
    aside don't go back, git exits with 0 and the tab shows `AutostashNoticeDialog`: `GitCliOperations.run` counts
    `git pull` as a merge or a rebase by its flag.
  - Stopped at conflicts is exit code 1 with unmerged paths. git also exits with 1 for a fetch that fails and for
    local changes in the way of a fast-forward, with 2 for local changes in the way of a merge, and with 128 for a
    rebase with unstaged changes: those are `RemoteOperationError`s (`remoteOperationError`), with git's message, which
    names the files, in place of Leaf's own ("The pull didn't merge, as it would overwrite your changes to …").
  - Before a merge pull, Leaf takes its backup snapshot ("Automatically stash uncommitted changes before merge"), and
    deletes it after a pull that completed, or that failed without changing anything (`IsUnchangedSinceGitAction`, as
    Merge does). It's kept after conflicts, and after a hook that refuses with `MERGE_HEAD` left. A rebase pull takes
    none: git refuses uncommitted changes before it fetches, unless `rebase.autoStash` sets them aside.
- A repository that uses LFS pulls with `git pull` too: where git-lfs isn't set up, git checks its LFS files out through
  Leaf's filter (see Leaf's LFS client as git's filter). A download that fails stops git halfway, with the files it
  wrote left in the working tree, as git-lfs does: Leaf downloads first only for a merge, cherry-pick, revert and
  rebase. Until 2026-10-27 (stage 3 of `docs/fork/lfs-filter.md`), such a repository fetched with git and merged or
  rebased with JGit and Leaf's built-in LFS (`GitCliPullBranchGitAction`, removed), as `git pull` checked out pointer
  files without a word, or failed with `filter.lfs.required` (which `git lfs install` sets), a rebase halfway.
- JGit's pull, the fallback (`PullBranchGitAction`):
  - `mergeHasConflicts` and `rebaseHasConflicts` (`remote_operations/PullOutcome.kt`) tell it what happened. A merge
    that would overwrite local changes throws `PullWouldOverwriteException` (JGit returns `FAILED`, or throws
    `CheckoutConflictException` for a fast-forward); it used to count as a pull without conflicts. A rebase's
    `CONFLICTS` and `FAILED` throw it too (local files stopped it, and the branch is as it was); `CONFLICTS` used to
    count as conflicts.
  - JGit's merge, rebase and checkout run inside `useBuiltinLfs` (JGit's pull and JGit's clone). It turns on
    `filter.lfs.useJGitBuiltin` in the cached repository's in-memory config, and puts it back in `finally`: an
    action's `config.save()`, such as saving the author, writes that config to `.git/config`. It forces Leaf's filters
    even where git-lfs is set up, so that they download with Leaf's client and dialogs; without git-lfs they're on for
    everything anyway (see One LFS store).
- Clone (`GitCliCloneRepositoryGitAction`) runs `git clone --progress -- <url> <folder>` from the folder's parent, and
  git checks the files out: through git-lfs's filter where git-lfs is set up, and through Leaf's elsewhere (see Leaf's
  LFS client as git's filter), so git-lfs isn't needed. With "Clone submodules", `git submodule update --init
  --recursive` follows; without it, submodules aren't initialized, as with a plain `git clone`.
  - Until 2026-10-28 (stage 5 of `docs/fork/lfs-filter.md`) it cloned with `--no-checkout`, then JGit checked HEAD out
    with Leaf's built-in LFS, one download at a time, after `git lfs fetch` where git-lfs worked (`GitLfsFetch`, gone).
  - Its progress goes into `CloneState.Cloning` (`GitCliRemoteCommand.run`'s `onProgress`), not to the tab's
    processing screen: the clone dialog shows it and has its own Cancel.
  - A clone that fails or is cancelled is removed: the folder, or what's in it when the user chose an empty folder.
    git removes its own on failure and on SIGTERM, but not once its checkout started. A folder with files is refused
    by git and left alone. The removal uses JGit's `FileUtils.delete`, which doesn't follow symbolic links; Kotlin's
    `File.deleteRecursively` does, and would empty the folder that a link in the clone points to.
  - **A failed checkout** (git 2.54 exits with 128 and says `Clone succeeded, but checkout failed.`, `checkoutFailed`),
    as when an LFS file can't be downloaded: git keeps the clone, and Leaf removes it too. The error is
    `CloneCheckoutError`, around Leaf's filter's `LfsFilterError` (the files, as paths from the clone's parent folder,
    and why) or git-lfs's output, without the lines that point into the removed folder: git's advice to `git status`
    and `git restore`, and where git-lfs logged its errors (`withoutRemovedCloneHints`).
  - Before removing a clone, `JGit.forgetRepositoriesIn` closes and drops the repositories that Leaf's filter opened
    in it (its sessions open them through `JGit.provide`, which caches), so that a clone made again in the same folder
    doesn't get the removed one's.
  - Only a clone whose submodules failed is kept, as with `git clone --recurse-submodules`: `CloneSubmodulesError`
    names its folder. The clone dialog's error box scrolls once it's 200 dp tall, as git's output can be long.
  - `CloneViewModel` no longer creates the folder first, so a failed clone leaves none. JGit's clone, the fallback,
    removes the folder too when it created it.
  - The dialog's Directory is created when it's missing, with any missing folders above it. A clone that fails or is
    cancelled removes them again, innermost first, while they're empty (`missingFolders`, `removeEmptyFolders`, run
    from `CloneViewModel`'s `onCompletion`, after the clone removed its own folder). A kept clone, or anything else
    put there meanwhile, keeps them. Until 2026-10-30 an empty folder was left behind (found in stage 5's manual run).
  - **A chosen branch or tag (fork-only, upstream issue 209, 2026-10-19):** the dialog's "Branch or tag (optional)"
    field and "Only this branch" box reach `ICloneRepositoryGitAction` as `branch` (trimmed, blank is none) and
    `singleBranch`. The box needs a branch to be checked, though the action takes `--single-branch` alone too (the
    remote's default branch only). git gets `--branch=<name>`, in the `=` form so that a name that starts with `-` is a
    value, and `--single-branch` (`cloneArguments`).
    - What git 2.54 does: HEAD is `refs/heads/<branch>`, git checks that branch out, and the `.gitmodules` check
      follows it. A tag leaves HEAD detached at the tag's commit (annotated tags too). `--single-branch` sets
      `remote.origin.fetch` to the branch alone
      (`+refs/heads/x:refs/remotes/origin/x`; for a tag `+refs/tags/v1:refs/tags/v1` and no branch at all), so a later
      fetch, Leaf's too, brings only that. The dialog says so under the box. It limits the superproject only:
      `git submodule update` clones the submodules whole.
    - **A branch the remote lacks:** git exits with 128 and `fatal: Remote branch X not found in upstream origin`,
      having made no folder. `remoteOperationError` turns it into `RemoteOperationError.BranchNotFound` (`branchNotFound`,
      which JGit's `Remote branch 'X' not found in upstream origin` also matches), whose text says the repository has no
      branch or tag named X, then git's line. The existing cleanup leaves a chosen empty folder empty.
    - **JGit (the fallback):** `setBranch(name)` finds a branch, then a tag, and leaves HEAD detached for a tag. For
      one branch, `setCloneAllBranches(false)` alone still clones every branch: it needs `setBranchesToClone` with a
      full ref, and a list with both `refs/heads/x` and `refs/tags/x` fails when one is missing. So with
      `singleBranch`, one `Git.lsRemoteRepository()` call inside the clone's own transport block (the same credentials)
      picks the branch, else the tag, else the remote's HEAD target; a name that is neither fails as JGit's own clone
      does, as `BranchNotFound`.
    - Tests: `GitCliCloneTest` (a branch, trimming, tags, only this branch, only a tag, the default branch alone, a
      missing branch, a name starting with `-`, submodules of the branch, the clone the app runs for git and for JGit),
      `CloneRepositoryGitActionBranchTest` (the same for JGit), `GitCliLfsTest` (git-lfs checks out the branch's LFS
      files) and `CloneDialogTest` (the field and the box, rendered).
  - **Choose… (fork-only, 2026-10-19, follows upstream issue 209):** a button beside the Branch field lists the remote's
    branches and tags in a popup under it. It is the only thing that asks the remote: typing in the field, opening the
    dialog and changing the URL never do, and a click asks once.
    - **git** (`GitCliListRemoteRefsGitAction`): `git ls-remote --symref -- <url> HEAD refs/heads/* refs/tags/*`
      through `GitCliRemoteCommand`, so the credential, host key and passphrase dialogs are a clone's, and cancelling
      the coroutine kills git (`GitCliHttpsTest` checks that no git is left). `--heads --tags` would drop the
      `ref: refs/heads/main<TAB>HEAD` line that names the default branch, and sends the `refs/pull/*` that GitHub has
      many of; the patterns do neither. It runs in the temp folder, which is no repository, so the user's config
      (`url.<base>.insteadOf`) applies and a repository's doesn't, and it reports no progress, so nothing reaches a
      tab's processing screen. A URL that looks like an option is a URL (`--`). Failures are `remoteOperationError`'s.
    - **JGit** (`ListRemoteRefsGitAction`, the fallback): one `Git.lsRemoteRepository()` through the transport handler.
      JGit reads HEAD's target from the server's advertisement (checked over `file://`), so the default branch is the
      same as git's. `SelectingListRemoteRefsGitAction` picks like the clone's (the setting, a usable git, the helper).
    - **Model** (`domain/models/RemoteRefs.kt`, `domain/clone/BranchChoices.kt`): `RemoteRefs(defaultBranch, branches,
      tags)` as short names in natural order; the `^{}` lines of annotated tags and every other namespace are left
      out, and the default branch only when the remote has it. `choicesFor(text)` filters what the remote sent, locally:
      trimmed, case-insensitive, anywhere in the name, the default branch first, with where the text matched.
      `remoteHostOf(url)` names who is asked ("Asking github.com…").
    - **View model** (`CloneViewModel.branchChoices`: `Closed`, `Loading(host)`, `Loaded`, `Failed`): `chooseBranch(url)`
      cancels the previous request, and a blank URL is `CloneUiError.EmptyUrl` with no request. `closeBranchChoices`
      cancels the request. Starting a clone, or a URL whose text changed (not a caret move), closes the list, which
      was of the old URL. `pickBranch(name)` fills the field with the caret at its end.
    - **The popup** (layout A of two, decided 2026-10-19; `ui/dialogs/CloneBranchChoices.kt`): a `Popup` under the row
      of the field and its button (`TextInput`'s `end` slot), as wide as the row and at most 280 dp tall. While it asks
      it says "Asking <host> for its branches and tags…" with Cancel. Then it lists BRANCHES and TAGS, the default
      branch marked, with what was typed in bold and "N of M match" under it. A failure is in the dialog's red error
      box with Try again.
      - **The field keeps the focus**, so what is typed filters the list. Hence a non-focusable popup, and rows and
        buttons that pick on a tap (`detectTapGestures`), not a `clickable`, which would take the focus. ↓ and ↑ move
        through the rows, starting from none, and Enter picks the highlighted row only: what was typed may be the whole
        name. Choose… puts the focus in the Branch field (the URL's when it's blank). Tab goes Folder, Branch,
        Choose…, Clone.
      - **Closing:** Esc closes the list before the dialog (`MaterialDialog`'s `onCloseRequested`, which sees Esc
        first), and a press anywhere in the dialog but the Branch row does too: a non-focusable popup gets no
        outside-press events, so an `Initial`-pass `pointerInput` on the dialog's column looks (the list is a layer of
        its own, so presses on it don't come there). Closing the dialog closes the list, which stops git
        (`DisposableEffect`: the view model is the tab's and outlives the dialog).
    - Tests (56): `RemoteRefsTest`, `BranchChoicesTest`, `GitCliListRemoteRefsGitActionTest` (local repositories, the
      default branch, an empty one, a HEAD that points nowhere, 3,000 tags, JGit's list equal to git's, the backend
      that the setting picks, shown by an `insteadOf` that only git reads), `GitCliHttpsTest` (the dialog, the cache,
      a wrong password, a closed dialog, Cancel), `CloneViewModelTest`, `CloneDialogTest` (nothing asks before the
      click, one request per click, the list, the filter, a pick with a real press, the keys, Esc, a press elsewhere,
      Try again, closing the dialog) and `CloneBranchChoicesTest` (the keys and the list's items). 59 mutations of the
      list action, the filter, the view model and the dialog were each caught by a named test.
- **LFS with git-lfs:** where git-lfs is set up, git runs its filter (`git-lfs filter-process`) for the commands that
  Leaf runs, a clone's and `git pull`'s checkouts included, and Leaf adds none (see Leaf's LFS client as git's
  filter). git-lfs uses the same store as Leaf (`<common git dir>/lfs/objects`).
  - The commands go through `GitCliRemoteCommand`, so git-lfs asks for credentials through git's helpers and Leaf's
    dialogs, reaches SSH remotes with the system's ssh (`git-lfs-authenticate`), and can be cancelled.
  - During a clone, git-lfs installs its hooks as it checks the files out (probed with git-lfs 3.8), `pre-push` among
    them, so pushes upload with git-lfs rather than JGit's upload.
  - Other checkouts (switching branches, reset, stash) are unchanged where git-lfs is set up: JGit runs the configured
    `filter.lfs.smudge` (`git-lfs smudge`) once per file, without Leaf's dialogs. Where it isn't, Leaf's own filters
    smudge and clean for JGit (see One LFS store).
- **The built-in LFS client's server (fork-only `GetLfsUrlSettingGitAction`, `data/git/lfs/`):** `GetLfsUrlGitAction`
  finds it as git-lfs 3.8 does, for a download or an upload (`IGetLfsUrlGitAction`'s `operation`: the JGit push's
  pre-push hook uploads, everything else downloads).
  - The server: `lfs.pushurl` (uploads), then `lfs.url`, then the remote's `remote.<name>.lfspushurl` (uploads), then
    its `remote.<name>.lfsurl`, then its URL (its `pushurl` for an upload) as `<url>.git/info/lfs`, or
    `<url>/info/lfs` when it ends with `.git`. An SSH URL stays as it is, for `git-lfs-authenticate`. A remote with
    none of them, such as `.` (a local upstream) or one that doesn't exist, gets `origin`'s server.
  - Each setting comes from git's config first, the repository's over the user's, then from `.lfsconfig` in the
    working tree, so an `lfs.url` in `.lfsconfig` beats a `remote.<name>.lfsurl` in `.git/config`, and an
    `lfs.pushurl` there beats an `lfs.url` in `.git/config`. Like git-lfs, Leaf ignores `remote.<name>.lfspushurl`
    and `branch.<name>.remote` in `.lfsconfig`.
  - git reads them (`git config --get`, for `includeIf`), and its answer stands: exit code 1 is "not set". JGit's
    config is read only when git can't run, or can't read its config.
  - The remote is the one asked for, or else git-lfs's pick: the current branch's `branch.<name>.remote` (without
    `.merge`, which git-lfs doesn't need), then `remote.lfsdefault`, then the only remote, then `origin`. A detached
    HEAD, as in a rebase, has no branch, even at a branch's commit, where upstream's `GetCurrentBranchGitAction` finds
    that branch. So the conflict cards ask once (`DownloadLfsVersionGitAction`, which had its own `origin` fallback),
    and checkouts without git-lfs find a server with several remotes and no upstream.
  - Credential helpers are asked about that remote's URL (its push URL for an upload), as git-lfs's
    `getCredURLForAPI` does, or about the server when the remote has none.
  - **An empty value counts as not set** (decided 2026-10-15), as git-lfs's documentation has it ("Default blank
    (derive from clone URL)"), so a value in `.lfsconfig` or below it counts. git-lfs 3.8 takes it as the server: an
    empty `lfs.url` leaves it without one, and an empty `remote.<name>.lfsurl` sends it to `origin`'s.
    `GetLfsUrlSettingGitActionTest` checks git-lfs's side too, so it fails if git-lfs changes.
  - Not as git-lfs does: `url.<base>.insteadOf` on `lfs.url` and `remote.<name>.lfsurl`; `FETCH_HEAD`'s URL when
    `origin` has none; `.lfsconfig` from the index or `HEAD` when the working tree has none; the last of several
    `remote.<name>.url` values (JGit takes the first). git-lfs also counts a two-part key such as `remote.pushDefault`
    as a remote named "", so one remote and `remote.pushDefault` leave it without a server; Leaf takes the remote.
  - Until 2026-10-15 a remote asked by name (pushes, the cards' fallback, the tracked remote) got `<url>/info/lfs`,
    uploads read no push setting, and the upstream was looked up by the branch's full ref.
  - Tests: `GetLfsUrlSettingGitActionTest` compares the settings with `git lfs env`. `GetLfsUrlGitActionTest` sets up
    remotes and settings one after another and compares each step with the server git-lfs asks: `git lfs env` for a
    download from each remote, `git lfs push <remote> main` for an upload, `git lfs fetch` for the remote it picks.
    Their URLs point at a port where nothing listens, so git-lfs names the server in its error at once. Both are
    skipped without git-lfs. `LfsPrePushHookTest` runs the pre-push hook of a push through JGit against a JDK
    `HttpServer` that answers 404, and checks which server it asked.
- **One LFS store, and Leaf's filters for JGit (fork-only, 2026-10-26, stage 0 of `docs/fork/lfs-filter.md`,
  `data/git/lfs/LfsStore.kt`, `GitLfsSetup.kt`):**
  - **The store** (`LfsStore`, `Repository.lfsStore()`): `<common git dir>/lfs/objects/aa/bb/<oid>` and `lfs/tmp`,
    git-lfs's layout, for every worktree. JGit's `Lfs(repository)` took the worktree's own git dir, so the built-in
    client kept a linked worktree's objects where git-lfs and the other worktrees don't look, and `git worktree remove`
    deleted them. Every user goes through it: `LfsSmudgeFilter`, `LfsCleanFilter`, `AppLfsFactory`'s smudge and clean
    (JGit's diffs, blame, merges and patches), the pre-push upload, the downloads, the choice cards and "Open in the
    default app". `find(oid, size)` moves an object that an older Leaf left in a linked worktree's git dir.
  - **Leaf's filters where git-lfs isn't set up:** `JGit.provide` turns `filter.lfs.usejgitbuiltin` on in an in-memory
    layer of `IncludedConfigRepository` (`useBuiltinLfs`; under the repository's own file, which `config.save()`
    writes, so the switch is never saved and the file still wins), unless `GitLfsSetup.jgitRunsGitLfs`: git's config
    (`includeIf` included) has `filter.lfs.smudge` and `clean`, and `git lfs version` works (asked again after a
    minute). JGit's checkouts (switching branches, reset, stash, discard), staging and status then smudge and clean
    with Leaf's client. Before, without git-lfs, checkouts wrote pointers, staging stored the files' raw bytes once the
    working tree had the real content (as Leaf's clone and pull leave it), and with `git lfs install`'s config left
    behind, checkouts failed and left a temporary file in the working tree.
  - A checkout downloads what the store lacks, one object per request, without progress or Cancel, as a clone's does.
    A download that fails fails the checkout, as git-lfs's does, and the files written before stay.
  - **Pointers** (`parseLfsPointer`) as git-lfs reads them: at most 1,024 bytes, white space around them trimmed but
    none inside a line, `version`, `oid` (lower case) and `size` in that order, blank and extension lines between,
    nothing after. JGit's parser takes comment lines, and a pointer that a merge's conflict markers broke, which it
    reads as the side last in the file.
  - **Clean** (`LfsStore.clean`, git-lfs's rules): an empty file stays empty; a pointer stays as it is (the old filter
    wrapped it in another pointer, so every pointer file showed as modified once JGit compared its content); anything
    else goes into the store, and its pointer is
    `version https://git-lfs.github.com/spec/v1\noid sha256:<oid>\nsize <n>\n`. A file up to 4 MB stays in memory:
    JGit's status cleans a touched file at every refresh, as it doesn't refresh the index as git does.
  - **Smudge** (`LfsSmudgeFilter`): anything but a pointer goes out byte for byte, a pointer with extension lines too,
    as Leaf doesn't run git-lfs's extension programs. `GIT_LFS_SKIP_SMUDGE` writes the pointer, and
    `lfs.skipdownloaderrors` or `GIT_LFS_SKIP_DOWNLOAD_ERRORS` writes the pointer of an object that can't be downloaded
    (`LfsSmudgeSettings`: true is `1`, `t`, `true`, `on` or `yes`, in any case, with no spaces, as git-lfs 3.8 reads it).
  - **Diffs, blame and JGit's merges** (`lfsContentOf`) read the object from the store and download nothing, as decided
    on 2026-10-15; the pointer shows when the store lacks it. JGit's `LfsBlobFilter` downloaded it with JGit's own LFS
    client, outside Leaf's credentials and TLS checks.
  - Tests: `LfsStoreTest` (clean against git-lfs's, byte for byte, and what counts as a pointer, case by case),
    `GitLfsSetupTest`, `BuiltinLfsLayerTest`, `LfsSmudgeSettingsTest` (data), `BuiltinLfsFiltersTest` (app: JGit with
    Leaf's own filters, in a main and a linked worktree).
- **Leaf's LFS client as git's filter (fork-only, 2026-10-26, stage 1 of `docs/fork/lfs-filter.md`,
  `data/git/lfs/filter/`):** where git-lfs isn't set up, every command that `GitCliRemoteCommand` runs gets
  `-c filter.lfs.process='<helper>' lfs-filter -c filter.lfs.required=true`, so git checks LFS files out and stages them
  through Leaf: merges, cherry-picks, reverts, rebases (Continue and Skip too), `git pull`, a clone, submodule updates,
  file history's restore, and the local commands that may check out or stage files (stage 4, below). Before, git wrote
  pointer files without a word (no filter in git's config), or failed with exit 128 (`git lfs install`'s config left
  behind, git-lfs missing).
  - **The rule** (`GitLfsSetup.gitRunsGitLfs`, one `git config -z --get-regexp` in the command's folder, about 10 ms,
    so `includeIf` and the global config count as git counts them): git-lfs does the work when the config sets
    `filter.lfs.process`, or `smudge` and `clean`, none blank, and `git lfs version` works (cached for a minute). The
    plan had it read JGit's config, but the command has a folder, not a repository, and a clone has none yet.
  - **`-c`** applies after every config file and reaches the gits that the command starts (`GIT_CONFIG_PARAMETERS`),
    a submodule's too; `process` wins over git-lfs's `smudge` and `clean`. git starts the filter only for a file whose
    attributes name it, so a repository without LFS never starts it, and a pull that brings LFS in for the first time
    gets it.
  - **The relay** (`leaf-askpass lfs-filter`, in `rs/leaf-askpass.rs`): git runs the helper at the top of the working
    tree; it sends the token, `lfs-filter` and that folder to Leaf's askpass server, waits for `1`, then copies stdin to
    the socket and the socket to stdout, flushing each write, until either ends. `AskpassServer` hands such a
    connection to `AskpassFilter.serve` for as long as it lasts, and refuses it (`0`) to a command without a filter. A
    blocking read doesn't see a cancellation, so cancelling the command closes the connection, from a coroutine
    started `UNDISPATCHED`: one cancelled before it starts runs no `finally`, and 18 of 20 cancellations right after
    the filter started hung that way (`AskpassServerTest`).
  - **The session** (`LfsFilterSession`, `PktLine.kt`, git's long-running filter protocol, version 2): the
    handshake offers `clean`, `smudge` and `delay`. Clean is `LfsStore.clean`. Smudge streams the object from the
    store, and anything but a pointer back as it came (a conflict's markers in a pointer too); a file whose object the
    store lacks is `status=delayed` when git sends `can-delay=1` (every checkout does), else downloaded at once. At
    `list_available_blobs` it downloads every delayed object in one batch, then lists every delayed file, failed or not,
    so that git asks for each again (with no content) and gets the object or `status=error`. git sends a request's
    whole content before it reads the answer, so the session reads it all first (in memory up to 4 MB, then a temporary
    file): answering while git still writes would block both. `GIT_LFS_SKIP_SMUDGE` and `lfs.skipdownloaderrors` as in
    stage 0.
  - **Each session** (`LfsFilter`, `LfsFilterRun`, one per git that starts the filter) opens the repository at the
    helper's folder (a submodule's too) through `JGit.provide`, and downloads with `FetchLfsObjectsGitAction`: one
    `git-lfs-authenticate` for SSH, one batch request, then each object, checked (`FetchLfsObjectGitAction`, the choice
    cards' and JGit's, is now a batch of one). The server is `IGetLfsUrlGitAction`'s for no remote, as git-lfs picks
    it. Credentials through `ProvideLfsCredentialsGitAction` and Leaf's dialog. Progress: "Downloading LFS objects
    (3 of 10)", with the bytes as the percentage.
  - **A failure:** with `required`, git stops (`smudge filter lfs failed`, exit 128), HEAD and the index as they were,
    and the files it wrote before left in the working tree, as with git-lfs. `GitCliRemoteCommand.run` then returns
    `LfsFilterError` (the files by path from the command's folder, each with its `LfsError`), whose text groups the
    files by why and says to discard what git wrote before trying again. Merges, cherry-picks, reverts and rebases
    download first, so that they don't stop halfway (below).
  - **Downloaded first (stage 2, 2026-10-27, `LfsDownloadFirst`, `data/git/lfs/filter/LfsDownloadFirst.kt`):** before
    git merges (`GitCliMergeBranchGitAction`), cherry-picks one commit or several, reverts or rebases, where Leaf's
    filter applies, `GitCliOperations.run` gets the operation's `LfsCheckout` and downloads the LFS objects that its
    checkout will smudge, in one batch, with the processing screen's progress ("Downloading LFS objects (1 of 2)") and
    Cancel. One that fails stops the operation before git starts, with nothing changed: `LfsDownloadFirstError`, "Leaf
    couldn't download the Git LFS files that this needs, so it didn't start, and nothing changed.", then the files by
    why. `git pull`, a clone and a submodule update aren't covered, as their commits come from their own fetch; nor are
    a rebase's Continue and Skip.
    - A commit editor's plan that stops (`StartRebasePlanGitAction`, since 2026-11-02) downloads first too
      (`LfsCheckout.Replay`): its `git rebase -i` checks out its onto, from the HEAD of the worktree it runs in, then
      replays the commits that its todo picks, edits or fixes up (`RebaseTodo.replayed`, twins included), not the ones
      that git would list. Before, it ran with the filter only, and a download that failed stopped it halfway.
    - Which objects (`lfsFilesToDownload`): the files that the operation's trees don't all have alike, the sets that a
      partial clone downloads first too (`mergeTrees`, `cherryPickTrees`, `rebaseTreeSets` in `PartialCloneFetch.kt`,
      shared since, and `replayTreeSets` for the commit editor, which `rebaseTreeSets` now builds on), that are LFS
      pointers by git-lfs's rules without extension lines (the filter passes those through), at a path that the
      attributes of the pointer's own tree give the LFS filter, whose objects the store lacks. JGit's
      `TreeWalk.getAttributes(index)` reads one tree's `.gitattributes` and `info/attributes`, and agrees with
      `git check-attr --source` (a test). So a test fixture that only looks like a pointer doesn't block a merge. A blob
      that a partial clone lacks is left out (git downloads it, the filter its object), and a lookup that fails (a tree
      that a treeless clone lacks) downloads nothing first.
    - Where git-lfs is set up, nothing is downloaded first: git-lfs does it, with its own settings (`lfs.storage`).
    - Tests: `LfsDownloadFirstTest` (git with the built helper and `FakeLfsServer`: a merge in one batch, a refused
      object changing nothing for a merge, a cherry-pick, several cherry-picks, a revert and a rebase, a commit editor's
      plan onto main from another branch, a pointer at a path without the filter, objects already in the store, two
      paths of one object, git-lfs left alone, progress and Cancel before git, the attributes against
      `git check-attr`, a missing blob), `LfsErrorTextTest` (both errors' texts), `RebaseTodoTest` (`replayed`). 16
      mutations were each caught by a named test, and 6 more of the commit editor's.
  - **Local commands (stage 4, 2026-10-27):** the git commands that talk to no remote but may check out or stage files
    run through `GitCliRemoteCommand.executeLocal` and `runLocal` (stdout, or `CommandFailed`, as `GitCli.run`), so they
    get the filter, Leaf's dialogs, and the processing screen's progress and Cancel. Without the askpass helper, git runs
    as `GitCli.execute` runs it, as before. Without the filter, git wrote pointers into the working tree, and `git add`
    staged an LFS file's content in place of its pointer.
    - The worktree steps (`RunGitCommandGitAction`) whose command `checksOutOrStages`: `add`, `am`, `checkout`,
      `checkout-index`, `cherry-pick`, `commit`, `merge`, `mergetool`, `pull`, `read-tree`, `rebase`, `reset`,
      `restore`, `revert`, `stash`, `switch`, `worktree add`, and `sparse-checkout` but `list`, after git's own options
      (`-c`, `-C`, `--literal-pathspecs`). The others (`worktree remove`, `branch -D`, `rev-parse`) stay on `GitCli`,
      without Cancel, which would stop a removal halfway.
    - Use ours, Use theirs and Keep (`ResolveConflictGitAction`) and a renamed file's resolution
      (`ResolveRenamedFileGitAction`): their `git checkout` and `git add`.
    - The merge tool (`OpenMergeToolGitAction`): `git mergetool`, whose `checkout-index --temp` gives the tool the
      files' content and whose `git add` stages the pointer. The processing screen keeps the tool's label, and shows a
      download's progress while it runs.
    - Putting autostashed changes back (`Autostashes.putBack`, `git stash apply`; a download that fails leaves
      `MERGE_AUTOSTASH`) and undoing a squash merge (`AbortSquashMergeGitAction`, `git reset --merge`).
    - A squash onto the latest main, a commit editor's plan that doesn't stop, and their Undo (`moveBranchWithFiles`,
      `git read-tree -m -u`), without progress on the processing screen, whose Cancel would leave the files half moved.
    - Not downloaded first: a download that fails stops git halfway, with `LfsFilterError`.
    - Not covered: the read-only commands that compare the working tree with the index (`git status` for the worktree
      list and `filesInTheWay`, the restore's plan) run without the filter, so a touched LFS file counts as changed
      there in case A; and `git apply` for hunks.
    - Tests: `LfsFilterLocalCommandsTest` (each command with the built helper and `FakeLfsServer`, the working files
      and the index against what git-lfs leaves, without the helper, a refused command's error, no progress while
      read-tree downloads, the merge tool's label around a download), `ChecksOutOrStagesTest`. 20 mutations were each
      caught by a named test.
  - **Clones (stage 5, 2026-10-28):** `git clone` checks the files out itself, through the filter, which downloads the
    LFS files in one batch (see Clone, under Remote operations). With `GIT_PROGRESS_DELAY=0` (`CHECKOUT_PROGRESS`), git
    shows its checkout's progress from the start: "Updating files", and "Filtering content" while a filter downloads,
    which is the only progress where git-lfs is the filter, as git-lfs's filter shows none (git-lfs 3.8). The rule
    reads git's config in the clone's parent folder, as there is no repository yet.
    - Not downloaded first: a download that fails stops the checkout, and Leaf removes the clone (`CloneCheckoutError`).
    - Tests: `LfsFilterCloneTest` (one batch, the pointers staged, a clean status through the filter, the dialog's
      progress and none on the tab, a failed download that names the files and removes the clone, a chosen empty folder
      left empty and cloned into again, Cancel while a download waits, the JGit cache), `GitCliLfsTest` (git-lfs's
      filter and its hooks, Leaf's filter over git-lfs's in the config, git-lfs's failure), `GitCliCloneTest`,
      `ForgetRepositoriesTest`, `LfsErrorTextTest`, `CloneViewModelTest` (the folders that the dialog created). 17
      mutations were each caught by a named test.
  - **git outside Leaf** has no filter in case A: a terminal's or an agent's `git status` shows every file that Leaf
    wrote as modified, and `git add` stores its bytes. In case B it fails on them. The tests met it (`LfsFilterTest`
    changes the working tree only through Leaf). The strip below says so.
  - **The strip (`GitLfsNoticeStrip`, `ui/`, 2026-10-27, option A of three, chosen with the user from a mockup; open
    question 2):** under the toolbar, after the other strips, in the `warningStrip` style, while a repository with a
    working tree uses LFS (`usesLfs`: an `lfs` folder in the common git dir, or `filter=lfs` in the root
    `.gitattributes`) and git there doesn't run git-lfs. `GetGitLfsNoticeGitAction` (`data/git/lfs/GitLfsNoticeGitActions.kt`)
    tells which (`GitLfsNotice`, `domain/lfs/`), with `GitLfsSetup`'s rule: `NOT_INSTALLED` (git-lfs doesn't work and
    git's config doesn't name it: "…would commit them whole"), `MISSING` (named but not working: "…fails on them"),
    `NOT_SET_UP` (works, not named). It's read with the repository state (`RepositoryDataRepository.gitLfsNotice`,
    REPO_STATE, reset on a worktree switch), so a pull that brings LFS in shows it, and a terminal's `git lfs install`
    hides it at the next change.
    - The button, right after the text: "Install git-lfs…" opens git-lfs.com (`GIT_LFS_URL`); "Set up git-lfs" runs
      `git lfs install` in the working tree (`SetUpGitLfsGitAction`, `TaskType.SetUpGitLfs`, toast "git-lfs set up"),
      which writes git-lfs's filter in the user's global config and its hooks where the repository's hooks are
      (`core.hooksPath`, a linked worktree's common git dir). A hook of another tool in the way: git-lfs writes the
      filter, skips the hooks and exits with 2, and its message, which says how to merge them, is in `ErrorDialog`. A
      push from a terminal wouldn't upload LFS objects without the hook. The notice is read again either way
      (`refreshEvenIfFailed`), and the cached `git lfs version` answer forgotten (`forgetGitLfsCheck`).
    - × ("Don't show again for this repository") stores the notice in `<common git dir>/leaf` (`lfs.dismissedNotice`,
      `GitLfsNoticeConfig`), for every worktree. Another notice, as after installing git-lfs without setting it up,
      shows again.
    - Tests: `GitLfsNoticeTest` (data: each notice with a fake git-lfs, the LFS folder and the attributes, a bare
      repository, a linked worktree, a dismissal in every worktree, Set up asking git-lfs again, and with the real
      git-lfs in a home of the test's own the filter and hooks written, and a hook in the way), `GitLfsNoticeInTabTest`
      (a `TestTab`: the refresh reads it, × and Set up hide it, a failed Set up too), `GitLfsNoticeStripTest` (app,
      rendered: each text and button, what they do, ×, the button after the text in a wide window). 18 mutations were
      each caught by a named test.
  - Tests: `PktLineTest`, `LfsFilterSessionTest` (scripted conversations), the rule in `GitLfsSetupTest`, the relay and
    a cancellation in `AskpassServerTest`, and `LfsFilterTest` (git with the built helper and `FakeLfsServer`: merge,
    fast-forward, cherry-pick, revert, a rebase that stops at a conflicted pointer and continues, `git pull` merging and
    rebasing, a submodule into its own store, a linked worktree into the common store, cases B and C, git-lfs left
    alone where it's set up, skipdownloaderrors, `GIT_LFS_SKIP_SMUDGE`, staging, credentials asked once and refused,
    progress, Cancel while a download waits, a touched file, and the working files, index and store byte for byte
    against git-lfs's). 24 mutations were each caught by a named test, a blank `process` once the rule's test set one.
    A broken conversation makes git wait rather than fail, so `LfsFilterTest` has a 60 s timeout per test, and the
    mutations that break the protocol are checked against the scripted conversations.
- **The built-in LFS client's downloads (fork-only checks):** `DownloadLfsObjectGitAction` downloads to
  `<oid>.<random>.tmp` next to the object in the store (see One LFS store), and renames it into place once its size
  and SHA-256 are the pointer's. Otherwise it returns `LfsError.CorruptDownload`, which fails the checkout. The temporary file is
  removed either way.
  - A dropped connection needs the check: Ktor's CIO engine ends the body without an error. The download used to be
    appended to the object's place, unchecked, and kept there truncated.
  - `LfsSmudgeFilter` downloads again when the object in place has another size than the pointer, as git-lfs does.
  - `LfsNetworkDataSource.downloadObject` streams to the file on `Dispatchers.IO` (`prepareGet().execute`): `get()`
    reads the whole body into memory first. It tells `onProgress` how many bytes it wrote, for the choice cards.
- **The built-in LFS client over SSH** (without git-lfs): `AuthenticateLfsServerWithSshGitAction` asks the host for
  the LFS server as git-lfs does, `ssh [-p <port>] [<user>@]<host> 'git-lfs-authenticate <path> <operation>'`, with
  the URL's path as git-lfs has it (JGit's `URIish` drops the `/` of `ssh://host/~/repo`, which git-lfs keeps).
  - The ssh is the one git-lfs picks: `GIT_SSH_COMMAND`, `core.sshCommand`, `GIT_SSH`, then `ssh`. A command line
    runs with `/bin/sh -c '<command> "$@"'` (Git Bash's on Windows, `GitBash.shellCommand`). `core.sshCommand` is read
    with `git config`, for `includeIf`, and from JGit's config when git can't.
  - It runs through `AskpassProcessRunner` (see Askpass). Success is ssh's exit code: ssh writes warnings to stderr
    when it succeeds too.
- **Leaf's own requests through a proxy (fork-only, 2026-11-12, item 15 of `docs/fork/upstream-sync-2026-11.md`,
  `domain/network/HttpProxy.kt`, `data/network/ProxySettings.kt`, `data/network/HttpClients.kt`):** the built-in LFS
  client's requests (the batch API, downloads, uploads and verify) and the update check take the proxy that git-lfs
  would use for their URL. The git commands that Leaf runs use git's own `http.proxy`, as before.
  - **The rules** (`proxyFor`), from git-lfs 3.8's `lfshttp/proxy.go`, and checked against git-lfs itself in 31 cases
    (`GitLfsProxyChoiceTest`, with two recording proxies):
    - an `https` request takes `HTTPS_PROXY`, else `https_proxy`, else what an `http` request takes: `HTTP_PROXY`,
      else `http_proxy`. A variable set to nothing counts as not set. `ALL_PROXY` doesn't count, as git-lfs reads it
      nowhere (git, through curl, does);
    - git's `http.<url>.proxy` for the URL that matches best, else `http.proxy`, comes before both, unless it's empty.
      An empty `http.<url>.proxy` also hides `http.proxy`;
    - the URL match is git-lfs's (`URLConfig.Get`): the scheme and the port are the request's, the host has as many
      labels, with `*` for one, the path is a start of the request's in whole segments (`repo` stands for `repo.git`
      before `info/lfs`), and a user name in the key wants the request's. Names compare with their case;
    - `NO_PROXY`, else `no_proxy`, as Go's `httpproxy` reads it: `*`; `example.com` for it and its subdomains;
      `.example.com` and `*.example.com` for subdomains only; addresses and CIDR ranges; a `:port`. It applies to git's
      proxy too. `localhost` and loopback addresses always go directly.
  - **Where they come from** (`ProxySettings`): `forRequest(config, url)` reads the repository's config as JGit opens
    it in Leaf (`IncludedConfigRepository`, so `includeIf` counts), `http.proxy` and each `http.<url>.proxy`, with
    `getNames` for an entry with an empty value, which JGit reads as having none. `forRequestWithoutRepository`, for
    the update check, reads the user's and the system's config with `git config --list` and a git dir that doesn't
    exist, as `CredentialHelpers` does, else JGit's user config. The variables are Leaf's with the login shell's on
    top (`LoginShellEnvironment`), as an app opened from the Finder lacks the shell's. Read again for each request.
  - **What Leaf can use:** an HTTP proxy (`http://`, or a bare `host:port`; port 80 by default), with a user name and
    password from its URL, `%`-decoded, sent as Basic of their UTF-8 bytes; a SOCKS5 proxy (`socks5://`, `socks5h://`;
    port 1080), without a user name or password, which looks the server's name up. Anything else is
    `ProxyChoice.Unusable`: an HTTPS proxy, a SOCKS proxy with credentials (git-lfs can use both), another scheme, an
    address that can't be read. The LFS actions return `LfsError.UnusableProxy` before sending anything, whose text
    says why and that git-lfs can use it where it can, and the update check fails with the reason. Leaf never goes
    around a proxy that is set.
  - **On OkHttp** (`ProxiedHttpClients`, one client per proxy and `http.sslVerify`, kept while Leaf runs; requests
    without a proxy stay on CIO, unchanged): Ktor's CIO engine (3.3.2, and Ktor's `main` as of 2026-11-12) writes the
    request's `Proxy-Authorization` to the server too, inside the tunnel of an HTTPS request, and goes around a SOCKS
    proxy without a word (both probed). The JDK's `HttpClient` drops a Basic `Proxy-Authorization` from a `CONNECT`
    unless `jdk.http.auth.tunneling.disabledSchemes` is changed for the whole JVM. OkHttp sends the credentials to the
    proxy alone: before each `CONNECT` (its `proxyAuthenticator`, asked first), and with each plain HTTP request (a
    network interceptor). A proxy that refuses them gets no second try: a plain HTTP request gives the 407, a tunnel an
    `IOException`. Reads and writes wait 30 s. `ktor-client-okhttp` raised the OkHttp that Leaf ships, Coil's for the
    avatars included, from 4.12 to 5.2.1 (`AvatarDownloadTest`).
  - Uploads give their body's length (`LfsNetworkDataSource.uploadObject`): OkHttp drops a `Content-Length` header
    and would send the file in chunks, which servers such as S3 refuse.
  - **No password in a log or an error:** `ProxyCredentials.toString` hides them, `ProxyChoice.Unusable` names the
    proxy without its user name or password, and the one log line, when a client is made, says the proxy's kind,
    address and source, and whether it has credentials.
  - **Not done:** a redirect is followed with the same client, so one to a host that `NO_PROXY` lists still goes
    through the proxy; proxy authentication other than Basic (NTLM, Kerberos), which git-lfs doesn't do either; the
    system's proxy settings (macOS, Windows), which git and git-lfs don't read; avatars (Coil) go directly.
  - Tests: `HttpProxyTest` (domain: the rules, case by case), `GitLfsProxyChoiceTest` (skipped without git-lfs),
    `ProxySettingsTest` (the repository's config and the user's under it, an empty entry, `includeIf`, the user's
    config through git and through JGit, the login shell's variables), `ProxiedLfsRequestsTest` (end to end, to names
    that nothing resolves, through `TestProxy`, an HTTP proxy that forwards and tunnels, and `TestSocksServer`: a
    download, credentials on plain HTTP, a tunnel whose `CONNECT` alone has them and whose server gets the request in
    origin form, a refused password, an upload's length, SOCKS5, loopback and `NO_PROXY` going directly, git's
    proxy, a proxy per request URL, unusable proxies, no password in an error), and in the app `UpdatesRepositoryTest`
    (a check through a proxy by name, an unusable proxy's reason, the injected settings) and `AvatarDownloadTest`.
- Submodules: "Initialize" and "Update" run `git submodule update --init --recursive --progress -- <path>`
  (`GitCliUpdateSubmoduleGitAction`), so nested submodules are cloned too, which JGit didn't do. Adding one runs
  `git submodule add --progress --name <name> -- <url> <path>` (`GitCliAddSubmoduleGitAction`). git checks submodules
  out itself, with git-lfs when it's installed. Since git 2.38.1 a submodule from a local path or `file://` URL is
  refused unless `protocol.file.allow=always`, as in a terminal. Sync, deinit and delete stay on JGit, as they don't
  touch the network.
- **Choice:** the `Selecting…GitAction`s are bound to the domain interfaces. `RemoteOperationsBackend` picks the git CLI
  unless:
  - the "Use git for remote operations" setting (`AppConfig.RemoteOperationsWithGit`, on by default) is off;
  - no usable git was found, or the build has no helper;
  - a push of an LFS repository (an `lfs` folder in the common git dir, or `filter=lfs` in the root `.gitattributes`)
    wouldn't upload its objects: its `pre-push` hook doesn't run git-lfs, or `git lfs version` fails. JGit uploads
    them itself.

  It decides before git starts, never after a failure, which could push twice. The LFS condition applies only to
  push: a fetch doesn't involve git-lfs, JGit does a clone's checkout either way, and git checks LFS files out through
  Leaf's filter where git-lfs isn't set up. A clone has no repository yet, so it asks `useGitCli()` without one.
- **JGit and SSH:** JGit can't reach SSH remotes. `HandleTransportGitAction` gives an `SshTransport` (so after
  `insteadOf`) the `NoSshSessionFactory`, which fails before connecting with `SshNeedsGitError`. Its reason is
  `RemoteOperationsBackend.whyNotGitCli()` (the setting off, no usable git, no helper), or else an LFS push that git
  wouldn't upload, and its text says what makes git run. HTTPS, `file://` and local remotes keep JGit's fallback.
  JGit's fetch of all remotes reports each remote that failed, the SSH ones with `SshNeedsGitError.describe()`; it
  used to drop every failure, as `HandleTransportGitAction` returns them instead of throwing.
- **Running:** `GitCliRemoteCommand` runs git with no timeout, the askpass variables, Leaf's in-memory cache as git's
  last credential helper (`-c credential.helper=!'<helper>' credential`, only with "Cache credentials in
  memory"), and git's progress in `RepositoryStateRepository.taskProgress`. Never set `GIT_SSH_COMMAND`: the user's
  `core.sshCommand` must apply. `GitCli` hides a URL's password (`redactUrlPassword`) in the command it logs and puts in
  errors, as a clone's URL may hold one.
  - `GIT_LFS_FORCE_PROGRESS=1` is set, as git-lfs only shows progress on a terminal otherwise. git-lfs writes it to
    stdout, also from the `pre-push` hook, where it lands among `git push --porcelain`'s refs, so both streams go to a
    `GitProgressParser`. When stdout isn't a terminal, git-lfs ends each update with `\n`, not `\r`.
- **Askpass:** `GIT_ASKPASS` and `SSH_ASKPASS` are the helper, with `SSH_ASKPASS_REQUIRE=force` (OpenSSH 8.4+), so
  ssh never prompts on a terminal. The helper reaches `withAskpassServer` through a Unix socket in a new 0700 temp
  folder (a loopback port on Windows), named by `LEAF_ASKPASS_SOCKET`, with a random `LEAF_ASKPASS_TOKEN`.
  `AskpassAnswers` (one per command) answers with Leaf's dialogs, from the prompt (`parseAskpassPrompt`):
  - git's `Username for` and `Password for`: one `HttpCredentialsDialog` for both, or for the password alone when the
    prompt names the user. git-lfs asks the same way through `git credential`, but when no credential helper applies
    to the URL (the cache setting off, no helper of the user's) it asks itself: `Username for "https://host"`, with
    double quotes and no colon;
  - ssh's host key question: `SshHostKeyDialog`, answered `yes`, and ssh adds the key to known_hosts;
  - `Enter passphrase for key`: `SshPasswordDialog`. The passphrase is kept per key file until Leaf quits once the
    command authenticated, and dropped when ssh asks for it again. ssh-keygen asks `Enter passphrase for "<path>": `
    (OpenSSH 10) or `Enter passphrase: ` (before), which is about the key that `AskpassAnswers` was given;
  - anything else: `AskpassPromptDialog`, and `AskpassConfirmDialog` for `SSH_ASKPASS_PROMPT=confirm`. Notices
    (`SSH_ASKPASS_PROMPT=none`, such as touching a security key) aren't shown.

  git's prompts are in English (`LC_ALL=C`) and ssh doesn't translate its own. OpenSSH 10 writes `key fingerprint
  is: SHA256:...`, older versions `is SHA256:....`.
- **Caching credentials (fork-only, 2026-11-12, upstream review item 11):** Settings → Authentication's switch, "Cache
  credentials in memory" (`AppConfig.CacheCredentialsInMemory`, still `cache_credentials_in_memory` in
  `user_prefs.json`; "Cache HTTP credentials in memory" until 2026-11-12, chosen with the user), covers SSH key
  passphrases as well as HTTPS credentials. Until then, passphrases were kept until Leaf quit whatever it said.
  - Every passphrase goes through `AskpassAnswers`: git's ssh (`GitCliRemoteCommand`), ssh-keygen when it signs
    (`SshProgramSigner`) and the built-in LFS client's ssh (`AuthenticateLfsServerWithSshGitAction`), the last two
    through `AskpassProcessRunner.answers`. Its `cachesCredentials` reads the setting each time it matters: off, no
    passphrase is taken from the cache or kept, and its credential helper gives and stores nothing (for a command that
    started with the helper). So each command asks; a second ask within one command still says the passphrase was
    wrong, as before.
  - Turning it off forgets everything kept, passphrases and HTTPS credentials alike
    (`ForgetCredentialsWhenCachingStops`, started in `App.start`, through
    `CredentialsRepository.removeAllCachedCredentials`), so that turning it on again doesn't bring back what was typed
    before. gpg's passphrases are gpg-agent's, and ssh-agent's keys its own.
  - Tests: `AskpassAnswersTest`, `ForgettingCachedCredentialsTest`, the cases with the setting off in `GitCliSshTest`
    (sshd: git's ssh and the LFS client's) and `SshProgramSignerTest`, and `CredentialsCacheRowTest`. 10 mutations were
    each caught by a named test. Not covered by a kept test: `App.start` starting the watch, which needs the Dagger
    graph.
- **Errors:** `RemoteOperationError` (`domain/errors/`), from the porcelain's `!` lines (`RefsRejected`) or classified
  from stderr (`remoteOperationError`), always with git's output (`readableGitOutput`). ssh ends its stderr lines
  with `\r\n`, which isn't a progress rewrite. When the user closed one of the dialogs, git's failure is
  `PromptRefused`: git itself only says "terminal prompts disabled".
- **Cancel:** a task that reports progress gets a Cancel button on `ProcessingScreen`.
  `RepositoryStateRepository.cancelCurrentTask` cancels its job, `ProcessRunner` kills git and the programs it
  started, and `UseCaseExecutor` records nothing for a cancelled task, even if its code turned the cancellation into
  an error. `CredentialsStateManager` goes back to `None` when the coroutine waiting for a dialog is cancelled, and
  `AppTab` then closes the dialog.
- **Stop waiting, for a push or a remote branch's delete (fork-only, 2026-10-23, `domain/remote/`):** killing git
  doesn't stop a server that has what git handed it. Probed with git 2.54 against `git daemon` (a server outside git's
  process tree, as ssh and https servers are; a remote on disk dies with git): a push killed while it wrote its objects,
  or in the pre-push hook where git-lfs uploads, left the server as it was, as a server takes a push only with its whole
  pack; one killed after git's `Total` line, while the server's pre-receive hook ran, was taken. git, killed, then left
  `origin/<branch>` where it was and set no upstream.
  - **The hand-off:** `GitCliPushBranchGitAction` and `GitCliDeleteRemoteBranchGitAction` pass `GitCliRemoteCommand.run`
    a `ServerHandOff` (the remote, the branch on the server, the remote-tracking branch from the fetch refspec,
    `trackingRefOf`, the commit pushed or none for a delete, the commit before, and the branch whose upstream `-u`
    sets). The run reports it in `TaskProgress.handOff` and `handedOverAt` at stderr's first `Writing objects: 100%` or
    `Total N` line (`isHandOffLine`; `Total 0` for a push with no new objects), or at once for a delete, which sends
    only its command and doesn't say when. After it, only the server's progress (`remote: …`, `GitProgress.fromServer`)
    shows, and the screen says "Waiting for origin". A push over HTTPS may print `Total` before git has sent all of it;
    the check below then says what happened.
  - **The button** (`processingButton`): Cancel until the hand-off, none for `STOP_WAITING_AFTER` (10 s, shared with the
    batch delete dialog), then Stop waiting. The screen keeps the button's place meanwhile (`BUTTON_PLACE_HEIGHT`).
  - **After Stop waiting:** `cancelCurrentTask` returns the hand-off, and `RepositoryTabViewModel.cancelOngoingTask`
    starts the tab-scoped `StoppedWaitingCheck`, which runs in the tab's scope, as the task was cancelled.
    `CheckHandOffGitAction` asks the server (`serverTips`), every `CHECK_AGAIN_EVERY` (2 s) while it hasn't done it,
    `CHECK_ROUNDS` (15) times at most. Once it has, it does what git would have: moves the remote-tracking branch to
    the pushed commit while it's still at the one before (a fetch since keeps its own), sets the upstream unless the
    branch has one by then, or removes a deleted branch's remote-tracking branch, then refreshes the remote branches,
    the branches and the log.
  - **A check that another replaced writes nothing:** `start` and `dismiss` replace the check under way, and every write
    of a check (`show`) takes the same lock and writes only while its check is the one under way. Until 2026-11-10 a
    check that `start` cancelled could still write "Unknown" for the old push over the new check's "Asking"
    (`StoppedWaitingCheckTest` failed on CI once).
  - **The strip** (`StoppedWaitingStrip`, under the toolbar after the unsupported index banner, until closed):
    "Stopped waiting. Asking origin whether it took the push of main…" with Stop checking; "origin took the push: main
    is at 7b6ee23." (success); "origin hasn't taken the push of main: it's still at 8180de8." with Fetch; Fetch when
    nothing tells (several push URLs, or checking stopped before an answer); "Couldn't ask origin about main: …" with
    Try again. A first answer that fails is the last; a later one leaves the answer before it. A real Cancel shows
    nothing, as nothing changed. Pushed tags aren't checked: pushing them changes no local ref.
  - Tests: `PushHandOffTest` (the hand-off line for each kind of push and a delete, a Cancel before it, a stop after it
    over `git daemon` taken or refused by the server's hook, what the check sets and keeps, the push URL),
    `StoppingPushesTest` (a `TestTab` through the use cases), `StopWaitingTest` and `StoppedWaitingCheckTest` (domain),
    `ProcessingScreenTest` and `StoppedWaitingStripTest` (rendered). The view models' two lines ran through the Dagger
    graph in a temporary harness against the notes folder's `push-cancel-demo.sh`.

**Index formats that JGit can't read (fork-only, `data/git/repository/IndexExtensions.kt`,
`domain/index/UnsupportedIndex.kt`):** git writes the index split (`git update-index --split-index`,
`core.splitIndex`) or sparse (`index.sparse` with a cone-mode sparse checkout) for large repositories. JGit 7.7 fails
at the first entry it can't read: a split index has entries without a path (`Invalid path: `), a sparse one has folders
(`Invalid path: b/`). So whatever reads the index fails: status, staging, uncommitted diffs, blame, commits,
checkouts, stashes, merges. JGit reads the index before it changes anything, so nothing is left half done. A sparse
checkout with a full index, and `feature.manyFiles` (version 4 without a checksum), are fine to read (what JGit writes
into the sparse one is in Sparse checkouts, below).
- `JGit.toGitError` turns a failure with a `CorruptObjectException` in its cause chain into `UnsupportedIndexError`
  when `unsupportedIndex` finds the reason in the index file. `indexExtensions` lists its extensions (gitformat-index
  versions 2 to 4: they come after the entries, so every entry is read past). `link` is split, `sdir` sparse, and
  another one whose signature isn't uppercase, which JGit refuses too, is `UnknownExtension`. The file is read only
  after a failure, so an index that JGit reads costs nothing. `sharedindex.*` files prove nothing: git leaves them
  after `--no-split-index`.
- Status fails with it, so `RepositoryOpenViewModel.unsupportedIndex` follows the status's `DataState.Error`, and
  `UnsupportedIndexBanner` (`ui/status/`) shows an amber strip under the toolbar, with the commands, until a status
  loads, as after converting. "Convert index…" opens `ConvertIndexDialog`, which shows the commands
  (`WorktreeCommands`) and runs them with `RunWorktreeStepsUseCase` (`TaskType.ConvertIndex`). Any other operation's
  `ErrorDialog` gives the same explanation, with the commands and their `cd` for a terminal.
- `conversionSteps`: split is `git update-index --no-split-index`, after `git config core.splitIndex false` when that
  is on (git only warns, and splits again at its next write); sparse is `git sparse-checkout reapply
  --no-sparse-index`, which keeps the patterns and sets `index.sparse=false` in the worktree's config. Both keep the
  staged changes. `UnknownExtension` has no command, and the strip no button.
- What doesn't read the index works: the log, branches, a commit's files and diffs, file history, worktree review.
  `GetDiffEntryFromDiffTypeGitAction` used to read the index for every diff, and `FormatDiffGitAction` goes on without
  submodules for a commit's diff when JGit can't list them, as it does from the index.
- Moving status and staging to the git CLI was the alternative, not built: JGit's commit, checkout, stash, merge and
  discard read the index too.
- Tests: `IndexExtensionsTest` (index files of every version that git 2.54 writes), `UnsupportedIndexTest` (Leaf's
  actions on split and sparse indexes, and the conversions), `UnsupportedIndexBannerTest`.

**Sparse checkouts (fork-only, upstream issue 336, 2026-11-02, `data/git/sparse/SparseCheckoutGit.kt`):** after `git
sparse-checkout set keep`, git leaves the files outside the patterns off the disk and gives their index entries the
skip-worktree bit. JGit's status honours the bit, but whatever makes JGit write the working tree or rebuild the index
doesn't: it writes the skipped files that a branch changes and clears their bit, so that `git status` stays clean and the
user's sparse set is wider with no word, or it forgets the bit and the skipped files show as deleted, or stages their
deletion. Probed on JGit 7.7 and git 2.54 against each action (the table is in `docs/fork/CHANGELOG.md`).
- **The rule:** the actions that did this ask `SparseCheckoutGit.applies(repository)` and run git where it says yes:
  `Repository.usesSparseCheckout()`, which is `core.sparseCheckout` in the config that JGit reads or in the worktree's
  own `config.worktree`, where `git sparse-checkout` writes it and JGit doesn't read it (a linked worktree of a sparse
  repository is sparse too, with its own file), and a usable git (`GitExecutableLocator`, which doesn't need the askpass
  helper). Otherwise JGit does it as before: a repository that isn't sparse, or no git, which is the rare case where
  Leaf can't find the git that set the sparse set up. A skip-worktree bit that `git update-index --skip-worktree` set
  alone is not a sparse checkout, and `git sparse-checkout disable` clears both. The commands go through
  `GitCliRemoteCommand.runLocal`, as the worktree steps do, so git writes LFS files through Leaf's filter, with Leaf's
  dialogs and the processing screen's progress and Cancel. `SparseCheckoutGit.read` runs a read-only command without
  them.
- **The actions** (each keeps its guards and `PartialCloneFetch` prefetch, and falls back to JGit): checkout of a branch
  and of a remote branch (`CheckoutBranchGitAction`, `CheckoutRemoteBranchGitAction`: `git switch`, `--track --create`
  for a new local branch, and `git merge --ff-only` for the current one, after reading the ancestry as before so that
  "can't fast-forward" is still `CannotFastForward`), `CreateBranchGitAction` (`git switch --create`, with the dialog's
  two errors raised first), `CheckoutCommitGitAction` (`git switch --detach`), `ResetToCommitGitAction` (`git reset
  --hard` and `--mixed`; soft changes no index), `ResetRepositoryStateGitAction` (`git reset --hard`, the abort of a
  merge, cherry-pick or revert), `StashChangesGitAction` (`git stash push --include-untracked`), `ApplyStashGitAction`
  and the pop that uses it (`git stash apply --index`, which restores the staged changes as JGit does), `UnstageAllGitAction`
  without a list (`git reset`), and `UnstageByDirectoryGitAction` and `StageByDirectoryGitAction` (`git reset` and
  `git add` with `--literal-pathspecs`, for a folder that is partly skipped: JGit staged the deletion of the files under
  it that aren't on disk, which a commit would have made real).
- **What changes:** reflog entries and messages are git's (`switch` writes `checkout: moving from a to b`, as the reflog
  parser expects), a refused checkout is `GitCliError.CommandFailed` with git's own message, and a stash that has a
  typed message is named as git names it, `On main: wip`, where JGit used the text as typed.
  The stash is whatever `git stash push` makes, with git's identity, which includeIf may set.
- **Already right** (probed, no change): JGit's commit, staging and unstaging of single paths, discard (paths are
  explicit), the merge backup snapshot (`SnapshotStashCreateCommand`), and every git CLI operation: merge, cherry-pick,
  revert, rebase, pull, `git read-tree -m -u` (a squash onto the latest main) and `git reset --merge`. JGit's own merge,
  cherry-pick, revert and rebase, which run only when git can't, still write the skipped files, and so does every
  action above where no usable git was found.
- **Not done:** managing the sparse set from Leaf (`git sparse-checkout set`, `add`, `disable`), a refusal where JGit
  would be the fallback, and telling the user that a new worktree of a sparse repository is sparse too (git copies the
  patterns into the worktree's own `config.worktree`).
- Tests: `SparseCheckoutActionsTest` (a sparse repository whose `keep/` and `mixed/a` stay, with `skip/` and `mixed/b`
  skipped: every action above runs on one of two alike repositories and what git does on the other, and the branch,
  files on disk, skip-worktree bits, index and status must agree; also a refused checkout, a linked worktree, the
  diverged fast-forward and a branch ahead of its remote branch, `--track` with `branch.autoSetupMerge` off, nothing
  to stash, the detection and the missing git). 25 mutations (each action's git route, `--index`, `--track`, the
  stash's message and its nothing-to-stash check, the ancestry before `--ff-only`, the config file, the missing git)
  were each caught by a named test, three of them after a test was added.

**Partial clones (fork-only, `data/git/cli/remote/PartialCloneFetch.kt`):** a partial clone (`git clone
--filter=blob:none`) has every commit and tree, but only the files that it checked out, and git downloads the others
from the promisor remote (`remote.<name>.promisor`, or `extensions.partialClone` from older git: `promisorRemotes`)
when it first needs them. JGit can't: it throws `MissingObjectException`, which `JGit.toGitError` turns into
`MissingObjectError`.
- `PartialCloneFetch` runs what git runs to fetch from its promisor remote (`promisor-remote.c`):
  `git -c fetch.negotiationAlgorithm=noop fetch <remote> --no-tags --no-write-fetch-head --recurse-submodules=no
  --filter=blob:none --stdin`, with the objects' ids on stdin (`GitCliRemoteCommand.run`'s `input`), so Leaf's
  credential dialogs apply. JGit's cached `Git` sees git's new pack when it next misses an object. A download that
  fails is `PartialCloneFetchError`, with git's error: offline, git says why ("Could not resolve host").
- Reading (`retryingMissing`): the diff pane (`FormatDiffGitAction`), a commit's files, worktree review, blame, the
  conflict resolver's loading and "Open in the default app" run again after downloading what they missed, up to 10
  times, each for a new object. The first download also takes what the operation reads next: both versions of a
  commit's file (`DiffType.blobIds`), and the versions of a blamed file, with, where it was added, the files that blame
  compares to find a rename (`fileVersions`). Queries show no progress.
- Changing: JGit's checkout deletes files before it writes the new ones, and a missing blob stopped it halfway, with
  HEAD where it was; a hard reset had moved HEAD. So the checkouts (branch, remote branch, commit), a hard reset, and
  JGit's merge, cherry-pick, revert and rebase
  (when git can't run them; git downloads what its own need, `git pull`'s too) download first
  (`prefetchCheckout`, `prefetchForMerge`, `prefetchForCherryPick`, `prefetchForRebase`): the blobs where the trees
  involved differ (`blobsThatDiffer`), with the processing screen's progress and Cancel. A failed download is
  `PartialCloneFetchError(nothingChanged = true)`, and nothing changes. Stashes and discards read what was checked out,
  so they aren't covered; nor is JGit's pull, the fallback (see Remote operations, Choice).
- Lists don't read blobs: `GetDiffEntryFromStatusEntryGitAction` and `unmergedDiffEntry` call `git.diff()` with
  `setShowNameAndStatusOnly(true)`. Without it, JGit formats every file's diff into a null stream: selecting a commit
  read all its changed files, in every repository. `GetCommitDiffEntriesGitAction` and `GetComparisonGitAction`
  scan with a `DiffFormatter` that formats nothing, and find renames (`diffWithRenames`): exact ones read no blob, and
  the stages that compare content only look at the blobs that the clone has (see Renames in file lists).
- The diff pane (`ViewDiffResult.Failed`, `DiffLoadFailure`) and file history show a missing object's error in place,
  with Try again (`RepositoryOpenViewModel.retryDiff`); the pane used to close. A commit's file list shows it above the
  list, and a blame that fails opens `ErrorDialog`, where it used to say nothing.
- A treeless clone (`--filter=tree:0`) lacks trees too, which are downloaded one per try, so an operation can give up.
- Tests: `PartialCloneTest` (clones with `--filter=blob:none` over `file://`, from a source with
  `uploadpack.allowFilter`), `DiffLoadFailureTest`.

**Login shell environment (fork-only, `data/shell/LoginShellEnvironment.kt`):** an app opened from the Finder, the
Dock or a Linux desktop launcher inherits a minimal PATH, so hooks can't find node, npx or other Homebrew and nvm tools
(upstream issue 236).
- At startup, `App.start` calls `prewarm()`. On macOS and Linux, this runs `$SHELL -i -l -c` once in the background,
  with a 10 s timeout, and reads `env -0` printed between random markers (startup files may print, for example
  iTerm's escape codes).
- Only new or changed variables are kept. Shell-process variables (`PWD`, `SHLVL`, `TERM`, …) and the `GIT_DIR`
  family are dropped. Only the count is logged, as values can hold secrets.
- Skipped when `TERM` is set: Leaf was started from a terminal and already has the user's environment. Dev runs
  through Gradle in a terminal skip it too.
- On failure or timeout the inherited environment is kept and the reason is logged. Startup files can check
  `LEAF_RESOLVING_SHELL_ENVIRONMENT=1` to skip slow work.
- Used by `PosixFs`, which overrides `FS.runInShell`. That covers hooks, clean and smudge filters, and diff and merge
  tools, and JGit sets `GIT_DIR` and its other variables after it. Also used by `GitCli`, as `git worktree add` runs
  post-checkout hooks and LFS filters.
- Also used by HTTPS credential helpers, which `CredentialHelpers` (`data/.../credentials/`) finds and runs for
  `HttpCredentialsProvider` and for LFS (`ProvideLfsCredentialsGitAction`). On macOS and Linux they run the way git
  runs them (`posixCredentialHelperCommand`): `!command` as a shell command, an absolute path as it is, and a name
  such as `osxkeychain` or `manager` as `git credential-<name>`, with the `git` on the shell's PATH. The command runs
  through `/bin/sh -c`, with the shell's variables passed to `IShellManager.runCommandProcess(environment = ...)`.
  - The shell is needed: Java looks a program name up on the PATH Leaf started with, not the PATH given to the
    process.
  - `git credential-<name>` is part of the helper protocol, not a git operation, so it doesn't go through `GitCli`.
  - `store` and `cache` run as `git credential-store` and `git credential-cache`, like any other name.
  - Windows is unchanged: the helper runs directly, `WindowsGitCredentialsManagerProvider` finds `manager`, and
    `store` and `cache` are refused. `NixGitCredentialsManagerProvider` is no longer called.
  - After a 401, JGit calls `reset` and then `get` again, up to 3 attempts. `HttpCredentialsProvider.reset` runs the
    helper's `erase` with the credentials it last gave, from the helper or typed by the user, like git's
    `credential_reject`. Like git, Leaf stores credentials only once a request succeeds with them (see `approve`
    below), so rejected ones were never stored.
  - Without a helper, `get` gives credentials from Leaf's in-memory cache (`CredentialsCacheRepository`, app singleton)
    or asks. With "Cache credentials in memory" off, it always asks and caches nothing, and so does LFS without a
    helper, as git's remote operations do without Leaf's cache helper. `reset` removes the ones it took from the cache, but only while they are still the URL's cached ones,
    like `git credential-store erase`. Typed credentials are cached, replacing the URL's entry, once a request
    succeeds with them (`credentialsAccepted`, see `approve` below), and `reset` removes them if a later request
    rejects them.
  - LFS (`ProvideLfsCredentialsGitAction`) first sends a request without credentials, and only after a 401 looks
    for some, like git-lfs (lfsapi/auth.go):
    - With helpers, it asks them about the remote's URL when the LFS server has the remote's scheme, host and port
      (`lfsCredentialsUri`, `getCredURLForAPI` in git-lfs), and about the server's URL otherwise. `GetLfsUrlGitAction`
      gives both, as `LfsServer`. The helpers' credentials are tried once, and erased if the server rejects them.
      Then Leaf asks until the server takes them, and stores those with the helpers.
    - Without one, it uses Leaf's cache with `isLfs = true`, keyed by the LFS server's URL: rejected entries are
      removed, typed credentials are cached once the server takes them.
    - Only a request that succeeds stores or caches anything, as in git-lfs. With helpers, whatever the server took
      is stored with every helper (`approve`), as git-lfs does with `git credential approve`: the helpers' own
      credentials too. Unlike git-lfs, Leaf asks about the LFS server even for object URLs on other hosts (git-lfs
      asks about those URLs).
  - What a helper reads comes from `credentialHelperInput` (fork-only `CredentialUrl.kt`), shared by `get`, `store`
    and `erase` on every OS. It matches git's `credential_from_url`, so Leaf and the git CLI find each other's
    credentials: `host` has the port when the URL has one (`example.com:8443`), and the `useHttpPath` path comes
    from `URIish.rawPath`, without its leading and trailing slashes, decoded like git's `url_decode`
    (`team/project.git`). Never use `URIish.path`, which JGit decodes its own way.
  - Like git, Leaf runs no helper for a URL with a newline, or for a value to send with a newline or a carriage return,
    and `get` gives no credentials. Such a value could add a second `host` line.
  - `CredentialHelpers.find` applies the config the way git's `credential_apply_config` does
    (`credentialSettings`), to every `credential.*` entry in the order git reads them. It always returns the settings,
    with no helpers when none applies, so `credential.username` counts without a helper too:
    - `credential.<url>.*` applies as in git's urlmatch.c (`credentialUrlApplies`). The scheme, host and port must
      match, ignoring case and the default port, and `*` stands for one host label. The key's path must be the
      remote's or a folder above it, and a user name in the key must be the remote's. A key that isn't a URL, such as
      `example.com:8443`, is a partial URL whose parts must equal the remote's.
    - Each `helper` joins the list and an empty one clears it. The last `useHttpPath` and `username` win, and the URL's
      user name beats `credential.username`. A setting without a value is skipped (git refuses it).
  - The entries come from `git config --list -z` through `GitCli`, which also follows `includeIf` (JGit doesn't).
    It runs with `--git-dir=<repository's git dir>`. Without a repository (cloning), it runs with a git dir that
    doesn't exist, so git reads only the global and system config.
    - If git can't run, `jgitCredentialEntries` reads JGit's config instead. JGit doesn't keep the order of different
      subsections, so it lists `credential.*` first, then the matching subsections from the least specific to the
      most. JGit gives `null` for an empty value and `""` for a key without `=`, the other way round from git.
  - What git keeps between helpers is a `HelperCredential` (in `CredentialUrl.kt`, like git's `struct credential`).
    It holds the user name, the password, and what a helper may give besides: `oauth_refresh_token`, and
    `password_expiry_utc` (read like git's `parse_timestamp`, `gitExpiry`). Every helper call, `get`, `store` or
    `erase`, sends the parts that are known, so a helper gets back the refresh token and the expiry it gave.
  - `get` asks the helpers in turn, like `credential_fill`. Each helper is sent what the helpers before it gave,
    starting with the user name that git knows (the URL's or `credential.username`). It stops at the first one that
    completes the user name and the password, so a helper may answer with the password alone.
    - A password whose expiry has passed is dropped, with its expiry, and the next helpers are asked. The user name
      and the refresh token stay.
    - A helper that can't be started is skipped, and `quit=1` stops the search with no credentials.
    - Otherwise it returns `NotStored(credential)`, with at most one of the user name and the password. What the
      user then types is stored together with the rest, such as a refresh token.
  - `store` and `erase` go to every helper, and `erase` waits for each `store` it follows.
  - Once the server accepts credentials, `approve` stores them with every helper, like git's `credential_approve`,
    the helper that gave them included, and waits for them. Like git, it stores nothing without a user name and a
    password, or once the password has expired.
    - HTTPS approves at the first request that succeeds with the credentials, as git's `handle_curl_result` does,
      whether the helpers or the user gave them. JGit doesn't tell its `CredentialsProvider` when credentials work, so
      `HandleTransportGitAction` wraps each `TransportHttp`'s connection factory (`reportAcceptedCredentials`,
      fork-only `AcceptedCredentials.kt`).
    - A 2xx answer to a request with an `Authorization` header calls `HttpCredentialsProvider.credentialsAccepted`.
      That approves what `get` last gave, once per `get`, or caches typed credentials when there is no helper.
    - `cacheCredentialsIfNeeded`, which `HandleTransportGitAction` calls when the block returns, does the same in
      case no request reported it. Each remote of a fetch-all has its own provider.
    - The wrapper keeps a factory's `HttpConnectionFactory2` sessions working: they get the connection that the
      factory created, as JGit's JDK session refuses any other class. A plain factory stays plain, so JGit applies
      `http.sslVerify` itself.
  - Leaf asks only for what git doesn't know, like git's `credential_getpass`, for HTTPS and LFS alike:
    - When it knows the user name (with or without helpers), it asks only for the password.
      `HttpCredentialsRequest.user` and `LfsCredentialsRequest.user` carry the name, and `UserPasswordDialog` shows
      it in a disabled field and starts in the password field.
    - When a helper gave a password but no user name, it asks only for the user name (`askPassword = false`), and
      the dialog has no password field. The password stays out of `credentialsState`.
    - `requestHttpCredentials(user, password)` and `requestLfsCredentials(user, password)` answer with what git knew
      in place of what the dialog sends: the helpers store the credentials under that user name, and look them up by
      it.
    - HTTPS stores a typed user name with a helper's password once a request succeeds with them, like any
      credentials, and `reset` erases them. LFS tries them once, like a helper's credentials: they're stored with the
      helpers if the server takes them, and erased if not, and then Leaf asks for both.
    - After the server rejects a helper's credentials, LFS shows the user name from the settings, not the rejected
      one.
- Also used by `GpgProgramSigner` and `SshProgramSigner`, which run gpg and ssh-keygen (see Commit and tag signing),
  and by the built-in LFS client's ssh.
- Not used by terminals, which `ShellManager` also starts, or by `GitExecutableLocator`, which already searches the
  Homebrew locations.

**Identity and signing settings from git (fork-only, `data/.../author/GitIdentities.kt`,
`data/.../signers/GitSigningConfigs.kt`):** JGit reads no `includeIf` (its parser expands only a section named
`include`), so an identity or signing settings in a conditionally included file, such as a work identity for
`~/work/`, didn't apply to Leaf's commits (upstream issue 186). Leaf's own commits, tags and stashes ask git instead.
- `GitIdentities.of(gitDir)` runs `git --git-dir=<git dir> -c user.useConfigOnly=true var GIT_AUTHOR_IDENT` and
  `GIT_COMMITTER_IDENT` side by side (about 13 ms each). That's git's own answer: `includeIf` (`gitdir:`, and
  `onbranch:` per worktree), `author.*` and `committer.*`, and `GIT_AUTHOR_NAME` and the like from the login shell.
  `useConfigOnly` makes git refuse rather than make an identity up from the account and the host's name: a refusal
  (`CommandFailed`) means none, and Leaf's dialog asks. Without a usable git, it's null and JGit's identity stays.
- `DoCommitGitAction` sets git's committer, and git's author unless it amends (`withIdentities`), at the same time.
  The identity typed in `CommitAuthorDialog` is the author and the committer: the committer used to be JGit's guess,
  `<user> <<user>@localhost>`. `CreateTagGitAction` takes git's committer as the tagger, `StashChangesGitAction` as
  the stash's person.
  - A resolved cherry-pick keeps the picked commit's author and author date (`cherryPickedAuthor`, from
    `CHERRY_PICK_HEAD`), as `git commit` does, unless it amends. JGit's `CommitCommand` took the committer.
- `LoadAuthorGitAction` puts git's author in `AuthorInfo.gitIdentity`. `identityToUse()` prefers it (the bottom bar,
  the sign-off line), and `isIdentityMissing()`, which decides the dialog (`StatusViewModelExtender.getIdentity`), is
  false whenever git has one. Without it, a name or email that neither config sets, or sets empty (git refuses that
  too), stays null, so that the bottom bar says "Name not set"; it read as `""` until 2026-11-09.
- The identity dialog (`CommitAuthorDialog`) is `Screen.CommitIdentity`, opened by `RepositoryOpenPage` when a commit
  waits for an answer (see Dialogs, under DI, coroutines, state).
- `GitSigningConfigs.of(gitDir)` reads `git config --list -z` into a JGit `Config` (`configOf`), wrapped in
  `GitGpgConfig`. `DoCommitGitAction` and `CreateTagGitAction` pass it to JGit's commands (`setGpgConfig`), so
  `commit.gpgSign`, `tag.gpgSign`, `user.signingKey`, `gpg.format` and `gpg.program` come from git's view, and
  `SshProgramSigner` reads `gpg.ssh.*` from `GitGpgConfig.config` (`configOr`).
  - `configOf` writes the entries as config text, so that a key without `=` stays one, which JGit reads as true. It
    leaves out `include` and `includeIf`, whose files git has read.
  - JGit reads an empty value (`key =`) as null, where git reads "", from its own files too.
- Merge in the branch menu, cherry-pick, revert, Rebase and Pull run git (see Merge, cherry-pick, revert and rebase
  with git, and Remote operations). The commits that JGit makes itself, whose commands take no committer (pull's
  merge and rebase, and those four when git can't run them), its reflog entries and
  every other setting that JGit reads see the
  files that `includeIf` names through `IncludedConfigRepository`, and hooks are found where git finds them (see
  `JGit.provide`).
- Tests: `CommitIdentityTest`, `GitSigningConfigsTest`, the `includeIf` tests in `CreateTagGitActionTest` and
  `SshProgramSignerRealSshKeygenTest`, and `AuthorInfoTest`. git and JGit read the same user config
  (`IsolatedSystemReader.userConfigFile` as `GIT_CONFIG_GLOBAL`), and Leaf's commit is compared with `git commit`'s.
  `includeIf "gitdir:"` matches the real path, which on macOS starts with `/private` (`canonicalFile`).

**Commit and tag signing (fork-only `data/.../signers/GpgProgramSigner.kt`):** `App.start` registers the signers with
JGit's `Signers`: `GpgProgramSigner` for `openpgp`, the default `gpg.format`, and `SshProgramSigner` for `ssh`. Commits,
merges, rebases and tags all find them through `gpg.format`, and `CreateTagGitAction` leaves `tag.gpgSign` and
`tag.forceSignAnnotated` to JGit's `TagCommand`. Leaf's own commits and tags read these settings through git (see
above).
- `GpgProgramSigner` runs gpg as git does (`sign_buffer_gpg` in gpg-interface.c):
  - the program is `gpg.openpgp.program` or `gpg.program`, by default `gpg`;
  - it runs with `--status-fd=2 -bsau <key>`, the data on stdin (`ProcessRunner`'s `input`) and the armored signature
    on stdout;
  - it must exit with 0 and print `[GNUPG:] SIG_CREATED` at the start of a status line;
  - the key is `user.signingKey`, or else the committer's `Name <email>`. JGit's `TagCommand` passes no key, so signers
    read `config.signingKey` themselves; `SshProgramSigner` does too.
- gpg gets `LoginShellEnvironment`'s variables. A program name is looked up on that PATH, then on macOS in the Homebrew
  and GPG Suite folders, since Java's `ProcessBuilder` would search the PATH Leaf started with. `locateProgram`
  (`cli/ProgramLookup.kt`) does it, for ssh-keygen and ssh too.
- On Windows, a program name is looked up as Git for Windows' git does: first in the `ucrt64\bin` (`mingw64\bin`
  before 2.56) and `usr\bin` of the Git install that `findGitForWindows` (`GitBash.kt`) picks for hooks, then on PATH,
  as `<name>.exe` and then the name as it is. So the gpg bundled with Git wins over Gpg4win's, as with
  `git commit -S`, unless `gpg.program` names a path. Not run on Windows yet.
- gpg-agent's pinentry asks for passphrases; Leaf has no prompt of its own for gpg. Without a terminal,
  `pinentry-curses` (Homebrew's default) fails with "Inappropriate ioctl for device". The `FAILURE` status codes show
  it, and it becomes `GpgSigningError.PinentryUnavailable`, which suggests pinentry-mac.
- Signing times out after 2 minutes, as nothing can cancel a commit while it runs.
- Failures throw `GpgSigningException`, a `CanceledException`, because JGit wraps a signer's other exceptions into
  "Exception caught during execution of commit command". `JGit.provide` finds it in the cause chain and returns its
  `GpgSigningError` before the operation's own `errorHandle` runs.
- JGit's BouncyCastle signer (Leaf's old `AppGpgSigner`) is gone: it couldn't find keys kept by keyboxd
  (`use-keyboxd`, GnuPG 2.4's default), and its ED25519 signatures failed to verify (upstream issues 194 and 293).
- BouncyCastle is gone too. `jgit-gpg`, `bcpg` and the JCE provider that `main.kt` registered were only there for that
  signer:
  - Leaf's own JCE calls (AES, SHA-256) and the TLS of JGit, Ktor and OkHttp use the JDK's providers.
  - SSH and SSH signing run OpenSSH's programs.
  - Leaf never verifies signatures. Without `jgit-gpg`, JGit has no OpenPGP verifier for `Git.verifySignature()`;
    verifying would mean running gpg, as signing does.
- `SshProgramSigner` (fork-only, `data/.../signers/`) runs ssh-keygen as git does (`sign_buffer_ssh`):
  - the program is `gpg.ssh.program`, by default `ssh-keygen`, read from the config itself: JGit's `GpgConfig.program`
    falls back to `gpg.program`, which git uses only for OpenPGP;
  - it runs `-Y sign -n git -f <key> [-U] <file>` on a temp file, and the signature is `<file>.sig`, without carriage
    returns. Not stdin, so that stand-ins such as 1Password's `op-ssh-sign` get git's arguments;
  - the key is `user.signingKey`, or else the first line that `gpg.ssh.defaultKeyCommand` prints, if it's a public
    key (the command is split like git's `split_cmdline` and runs without a shell). A public key (`key::ssh-…`, or the
    deprecated `ssh-…`) goes into a temp file with `-U`, so the agent signs. Anything else is a path: `~/` is expanded
    and a relative one is in the working tree;
  - ssh-keygen asks for a passphrase through `AskpassProcessRunner`, which is given the private key's path. ssh-keygen
    asks once, so Leaf runs it again (three times at most) when it says `incorrect passphrase supplied`;
  - failures are `SshSigningError`, thrown as `SshSigningException`, like gpg's. It times out after 2 minutes.

**External processes (upstream code):** upstream never invokes the `git` CLI. `ProcessBuilder` is only used in `domain/.../ShellManager.kt`
(credential helpers, terminals, opening a file manager) and in `FileExtensions.kt`. Leaf's `WindowsFs` runs Windows
hooks with JGit's `FS.runProcess` instead.

Worktree operations will go through a fork-only git CLI adapter in its own package (Phase 1.1).

## DI, coroutines, state

**Dagger (KSP):**
- `AppComponent` (`@Singleton`) has a subcomponent `TabComponent` (`@TabScope`), created per tab by
  `AppViewModel.newAppTab2` and held by `RepositoryTabViewModel`.
- Tab-scoped: `TabCoroutineScope`, `InMemoryRepositoryDataRepository`, `InMemoryRepositoryStateRepository`, all git
  actions, and the fork-only `@TabScope` on `ObserveRepositoryToRefreshUseCase` (see Refresh). `FileChangesWatcher`
  isn't: each watch gets its own.
- App-scoped: the `JGit` cache, `AppStateManager` (recent repos), settings.

**Scopes:** `TabCoroutineScope` and `TabViewModel.viewModelScope` are both `SupervisorJob() + Dispatchers.Default`.
- Never block their threads: `Dispatchers.Default` has one per core, shared by every tab. Blocking calls go to
  `Dispatchers.IO`, and a loop that blocks for as long as it runs, like the file watcher's (see Refresh), to a view of
  its own, `Dispatchers.IO.limitedParallelism(1)`, which doesn't count against IO's 64 threads.
- Wait for a state with `first { ... }` on its flow, never a loop that reads `.value`: the commit identity dialog's
  loop (`StatusViewModelExtender.getIdentity`, now `awaitAnswer`) kept a core busy while the dialog was open
  (fork-only fix).
- **Tear-down (fork-only):** closing a tab (`AppViewModel.closeTab`) or replacing it (`replaceTab`) calls
  `RepositoryTabViewModel.dispose()`. That clears every view model in `viewModelsMap` and its own (`onClear`, which
  cancels the children of `viewModelScope`), cancels `TabCoroutineScope`, which ends the file watcher's watch and
  closes its watcher, and clears the data.
  Before, only `TabCoroutineScope` was cancelled, and a replaced tab wasn't disposed at all.
  - A view model collects in its own `viewModelScope`, not `TabCoroutineScope`, so that clearing it stops what it
    started. `HistoryViewModel` collected the diff setting in the tab's scope, once more per file history opened.
  - `RepositoryOpenViewModel.onClear` clears its `historyViewModel` and calls `super`; upstream had left it empty,
    so its pipelines outlived it. It also runs when the `RepositoryOpen` entry leaves the tab's back stack
    (`removeViewModel`), as when the tab opens a repository in place.

**ViewModels:**
- They extend `TabViewModel`. Child view models come from `tabViewModel(key) { component -> ... }`, with assisted
  factories when they take parameters.
- State is exposed as `StateFlow`s built with `combine(...)` and the context-parameter helpers `stateIn(initial)`
  (Lazily) and `toUiDataState()` (300 ms Loading debounce).
- Newer code uses explicit backing fields: `val x: StateFlow<T>` + `field = MutableStateFlow(...)`. Older code uses
  `_x` / `asStateFlow()`.
- Newer screens take `onAction(SealedAction)`.
- **Compose state made off the UI thread (fork-only, `viewmodels/ScrollStates.kt`):** a `LazyListState` that a view
  model makes on `Dispatchers.Default` is in the global snapshot, and a frame whose snapshot began earlier can't read
  it ("Reading a state that was created after the snapshot was taken"). A `StateFlow` can hand it to such a frame, and
  the diff pane crashed that way. Make them with `newLazyListState()`, which makes the state inside
  `Snapshot.withMutableSnapshot`, so every snapshot can read it. Any other Compose state that a view model makes off
  the UI thread needs the same. The crash didn't reproduce offscreen, only in a window; `ScrollStatesTest` checks it
  with an older snapshot.

**Data state:** each piece of repository data is a `Flow<DataState<T>>` (Loading/Loaded/Error) in
`InMemoryRepositoryDataRepository`. `RefreshDataUseCase` refreshes it per `DataToRefresh` value. A step that throws
ends as `DataState.Error`, logged (fork-only); it used to stay Loading, without a log line.
- Fork-only: each `update…(repositoryPath) { … }` gets the git dir its block reads, and the result is dropped when
  the tab switched to another worktree before the block ran or while it ran (`writeIfStillShown`, under the same
  lock as `switchWorktree`). Without it, a status refresh that ended after a switch showed the old worktree's files.
- `toUiDataState` keeps the previous data while Loading, so a view shows the old worktree until the new one loads.

**Dialogs** are Navigation3 destinations:
- `sealed interface Screen` in `App.kt`, `entry<Screen.X>` in `ui/AppTab.kt`.
- Opened with `backStack.add(...)`, through an `onNavigate` lambda.
- The Actions list (`QuickActionsDialog`) opens from the toolbar's Actions button and ⌘K (Ctrl+K elsewhere,
  `KeybindingOption.QUICK_ACTIONS`, fork-only). It closes itself before it runs an action, so an action that opens a
  dialog only adds it. Closing afterwards would remove the new dialog, the top of the back stack. Upstream fixed the
  same bug the other way (1cac7a00: its `AppTab` callbacks remove the list, then add theirs). Leaf keeps its own, so its
  callbacks only add: both together close the screen under the list, the tab's repository.
- Settings opens from the toolbar, upstream's Ctrl+Alt+S (⌘+Alt+S), and Ctrl+, (⌘, on macOS, fork-only,
  2026-11-06), the first of `KeybindingOption.SETTINGS`' keys, so that tooltips show it. GNOME's guidelines and most
  cross-platform apps use Ctrl+,; Windows has no standard. On macOS the app menu's Settings item has ⌘, too: `App.kt`
  turns it on with `Desktop.setPreferencesHandler` (without a handler it's greyed out). A menu item's key can reach the
  tab's keys too, so both go through `RepositoryTabViewModel.showSettings`, which adds Settings only when it isn't on
  the back stack. Test: `SettingsKeybindingTest`.
- `ui/dialogs/base/IconBasedDialog.kt` is the base for confirm-style dialogs.
- Every dialog renders through `ui/dialogs/base/MaterialDialog.kt`. `DialogSceneStrategy` uses Compose's common
  `Dialog`, which on desktop draws on the main window's canvas, not in an OS window, and only takes clicks inside its
  content's bounds. So `MaterialDialog` fills the space it's given and places the dialog itself, centered plus the drag
  offset. Its top 16 dp are a drag strip, so keep controls out of them; `Modifier.dialogDragHandle()` (from
  `MaterialDialogScope`) adds more handles, like the Settings title.
- **A dialog is a back stack entry** (fork-only, 2026-11-09): one that a pane's composable draws itself is laid out in
  that pane's bounds, without the scrim, and the rest of the window still takes clicks. The identity dialog was drawn in
  `StatusPane`, cut to the 330 dp changes pane, and About in the Welcome page's layout. Now:
  - `Screen.AppInfo`, which the Welcome page's "Additional information" adds;
  - `Screen.CommitIdentity`, which carries its answers as callbacks, as `Screen.ConfirmAction` does. `RepositoryOpenPage`
    opens it when the status state's `committerDataRequestState` becomes `WaitingInput`, and `AppTab`'s `onNavigate`
    adds it only while none is on the back stack, as the page asks again when it comes back while one waits.
  - Each closes with `backStack.remove(entry)` rather than `removeLastOrNull`, which would close another dialog opened
    over it.
- **Confirmations (fork-only):** actions that can lose work open a dialog first.
  - Deleting a branch or a tag goes through `DeleteRefDialog`: without force first, then "Delete anyway" once git
    refuses. A branch that a worktree uses is refused even with force (`DeleteBranchError`, see Delete and rename
    guard), and the dialog then disables Delete.
  - Deleting several branches has its own `DeleteBranchesDialog` (see Deleting several branches): a list with a
    checkbox and what deleting loses for each branch, and a result that stays on screen.
  - The others go through `Screen.ConfirmAction(action, onConfirm, onStopAsking)` and `ConfirmActionDialog`.
    `ConfirmableAction` says what the dialog shows, and `onConfirm` is what the button used to run, so the action's
    own code is unchanged. Callers get an `onConfirmAction` lambda. Used for deleting a submodule, a file, a remote
    branch or a remote, dropping a stash, aborting a merge, rebase, cherry-pick or revert, skipping a rebase commit,
    force push, discarding a file or a selection (the Staged and Unstaged menus), a hunk or a line (the diff),
    resolving conflicts with ours or theirs, restoring a file's version from file history, deleting a style, and
    closing the style editor with changes that aren't saved.
    Discarding a folder has its own `DiscardChangesDialog`. The reset dialog warns when Hard would discard
    uncommitted changes.
  - Discards show what they act on: a hunk's header, the line. A file or a selection in the Staged list loses its
    unstaged changes too, as `DiscardEntriesGitAction` resets the index entry and then checks the file out, and its
    dialog says so. Since 2026-11-13 a discard can be undone (see Undo of a discard), so the discard dialogs no longer
    say that the changes can't be restored.
  - **Delete file on a folder that holds another repository (fork-only, 2026-10-20):** JGit lists such an untracked
    folder as one row (a linked worktree inside the repository, a nested clone). `GetStatusGitAction` sets
    `StatusEntry.nestedRepository` (`nestedRepositoryOf`: a `.git` folder or file in the folder; a `.git` file that
    points into `<common git dir>/worktrees/` is `LINKED_WORKTREE`, anything else `REPOSITORY`). A linked worktree is
    refused: `StatusPane` skips the confirmation and `DeleteFileGitAction` returns `DeleteFileError.LinkedWorktree`
    (checked again from the disk, so a stale selection is refused too), whose `ErrorDialog` points to Remove in the
    Worktrees section. Deleting the folder would leave `.git/worktrees/<id>` behind. Another repository still deletes,
    in a dialog titled "Delete repository" ("Delete repository" button). Tests: `DeleteFileGitActionTest`.
  - Discarding never touches a file with conflicts (`StatusEntry.hasConflicts`), as `git restore` refuses one ("path
    is unmerged"): resetting it took HEAD's version, ours, without saying so, and left a file that ours deleted as an
    untracked file. Its menu has no "Discard file changes", as "Use ours" and "Use theirs" name the side they take.
    A selection's and a folder's discard leave such files as they are, and their dialogs say how many
    (`DiscardedFiles`, from `selectionDiscard` and `folderDiscard`). "Discard N files" counts the files it discards
    (`discardCount`), as every count in these menus counts the files the item acts on. A selection of conflicted files
    only gets no Discard. `DiscardEntriesGitAction` reads the index first and refuses an unmerged path with
    `ConflictError.CantDiscard`, changing nothing, for a status that was stale.
  - Only hunks and lines can stop asking. The diff passes `onStopAsking`, which adds "Don't ask again for hunks and
    lines"; confirming with it checked turns off `AppConfig.ConfirmHunkAndLineDiscards` (`user_prefs.json` key
    `confirm_hunk_and_line_discards`, on by default, Settings → Layout). `DiffPane` reads it through
    `RepositoryOpenViewModel.confirmHunkAndLineDiscards`, which is true until the settings file is read. Discarding
    files always asks. A file that changes while the dialog is open is refused like any stale hunk (`StaleHunkError`,
    see Hunk and line actions).
  - `onStopAsking` is `Screen.ConfirmAction`'s last parameter, so pass `onConfirm` in the parentheses: a trailing
    lambda would be `onStopAsking`, and fail to compile without `onConfirm`.
- **Stage all and Unstage all follow the search (fork-only, 2026-10-20, `ui/status/BulkTarget.kt`):** the header button
  of Staged and Unstaged acts on what the pane shows, as a folder row does. It used to pass `null` entries unless two
  or more files were selected, and `StageAllGitAction` reads `null` as every file, so a search for "parser" staged the
  files that it hid, and one that matched nothing staged everything. Chosen from options with the user.
  - **The rule** (`StatusState.bulkTarget(entryType, selected)`, which `StatusViewModelExtender.applyToAll` and the
    header's label both use): two or more selected files win, hidden ones included (`Selected`, "Stage selected");
    otherwise no search, or a search that matches every file, is `All` ("Stage all"); a search that narrows the list is
    `Matches` ("Stage 3 matches", "Stage 1 match", "Unstage 3 matches"); a search with no match is `NoMatches`: the
    button is greyed ("Stage 0 matches", `allActionEnabled = false` in `FilesChangedHeader`) and does nothing, as
    `null` would mean every file. One selected file counts as no selection, as before.
  - Each pane has its own search. Text in a closed search box narrows nothing (`activeSearchOf`).
  - `StatusStageAllUseCase` now returns its `Job`, so a test can join it.
  - Tests: `BulkTargetTest`, `StageAllHeaderTest` (label and click, rendered), `StagingShownFilesTest` (a `TestTab`:
    `null` stages every file, the shown files stage only those).
- **Discard all (fork-only, 2026-10-19, upstream issue 224, `domain/sorting/DiscardAll.kt`, `DiscardAllGitAction`):**
  "Discard all changes…" is the only item of a "⋯" menu in the Unstaged header (`HeaderMenuButton`, between the search
  button and Stage all, through `FilesChangedHeader.moreItems`; the Staged header has none). It sits in a menu, not
  beside Stage all, so that a click on the most used button can't reach it, and it always asks. Chosen from three
  placements (a second header button, this menu, a split button), with the user, on 2026-10-19.
  - **It never deleted a new file before, and still doesn't by default.** `DiscardEntriesGitAction` checks paths out,
    which does nothing for an untracked file (probed 2026-10-19: a selection with new files left them, and discarding a
    staged new file only unstaged it), and the folder discard says "N new files are kept". Deleting is "Delete file".
    A file added with `git add -N` is a new file here too (see Intent-to-add files).
    So the dialog's box "Also delete N new files" is the one new way to lose files. It starts unticked every time
    (`ConfirmOption`, never remembered), changes the button ("Discard and delete"), and with only new files and the box
    unticked the button is disabled. Its warning that nothing could be restored went with Undo (2026-11-13): the new
    files are moved into the discard's record (see Undo of a discard).
  - **What it acts on:** the files that the list shows (`StatusState.entriesShown`): all of them, or only the search
    matches while the box is open and not blank, and the dialog says so ("…to 3 files matching "parser""). Stage all
    follows the search too since 2026-10-20 (see Stage all and Unstage all follow the search). The selection is
    ignored here, as it has its own "Discard N files".
  - **The plan** (`allDiscard()`, `DiscardAllPlan`): `restored` (tracked files changed or deleted), `newFiles`,
    `keptConflicted` and `keptSubmodules`. Every entry is in exactly one list. The menu says "Nothing to discard"
    when `hasWork` is false.
  - **The dialog** is `ConfirmActionDialog` with `ConfirmableAction.DiscardAll(plan, search, deleteNewFiles)`. The
    box is a `ConfirmOption`, a state holder inside the action, so that its value reaches the confirm lambda without
    changing `Screen.ConfirmAction`'s callers: `StatusPane` reads `action.deleteNewFiles.isChecked` when it confirms.
    It counts the files, names the files with conflicts in the monospace font (five, then "and N more") and counts the
    submodules that are left. No "don't ask again": only hunks and lines get that.
  - **The action** is one task (`TaskType.DiscardAllFiles`, one refresh, also after a failure). It reads the status
    again and acts only on the entries that it still lists as the dialog counted them, as `StageAllGitAction` does,
    because an agent may work in the worktree while the dialog is open. A file that was staged, committed, changed
    kind or conflicted since is left alone, and so is every file that appeared after. It restores by explicit paths
    (never `checkout .` or `reset --hard`) through `DiscardEntriesGitAction`, which refuses files with conflicts, and
    deletes the new files only after that went well.
  - **Deleting a new file** (`deleteNewFile`): a plain file or a link, deleted as a link, never a folder. An untracked
    entry that is a folder holds another repository, such as a linked worktree inside this one (agents' tools make
    them), and the files of a folder with new files in it are listed one by one. Then it removes the folders that
    this leaves empty, as `git clean -fd` does, and stops at one that has anything else in it, an ignored file
    included. Ignored files are never listed, so never deleted. The check that a file's folder is inside the working
    tree is defence only: the fresh status never lists a file behind a link.
  - **Submodules** (found by the tests): JGit's checkout of a submodule whose commit moved throws `MissingObject`
    ("Missing unknown …"), and it failed the whole discard, folder and selection discards included. git's own
    `checkout -- .` leaves submodules alone. `DiscardEntriesGitAction` skips gitlinks now, and the status flags them
    (`StatusEntry.isSubmodule`, from `gitlinkPaths`, which reads the index only when a `.gitmodules` file exists), so
    "Discard all" counts them as left ("1 submodule that moved on is left as it is").
  - Tests: `DiscardAllTest` (domain), `DiscardAllGitActionTest` (temp repos, with the result compared with `git
    checkout -- .` and `git clean -fd` on a twin), `DiscardingAllTest` (a `TestTab`), `DiscardAllMenuTest` (the
    header, rendered and clicked), the dialog cases in `ConfirmActionDialogTest`, and two in
    `DiscardEntriesGitActionTest`.
- **Undo of a discard (fork-only, upstream issue 39, 2026-11-13, `domain/discards/`, `data/git/discards/`,
  `ui/DiscardStrip.kt`, `ui/dialogs/RecentlyDiscardedDialog.kt`):** every discard keeps what it throws away; a strip under
  the toolbar offers Undo, and "Recently discarded…" lists the last two weeks. Option B of three (an Undo strip alone;
  this; each discard as a stash entry), chosen with the user from offscreen mockups, together with Leaf's own folder over
  git objects and merging a file that changed since.
  - **What is kept** (`DiscardStore`, `PendingDiscard`, `keepingDiscarded`): before a discard runs, copies of its files
    (`COPY_ATTRIBUTES`: the mode, and a link as a link) and, for a Staged discard, their index entries with the blobs,
    which git's gc may remove once the index no longer has them. They go into `<git dir>/leaf-discarded/<time>-<random>/files`.
    A file or folder that the discard deletes (Discard all's new files, Delete file) is moved there, which is the
    deletion, at no cost on one file system. `finish`, in a `finally` as a discard that fails half way changed files
    too, writes `record.json` with each path whose file or index entry changed, before and after, keeps a copy of what
    the discard left (up to `MAX_MERGE_BASE_SIZE`, 8 MB) as a merge base, and sets the tab's `DiscardNotices`. A discard
    that changed nothing keeps no record. A copy that fails stops the discard before it runs
    (`DiscardRecordError.NotKept`).
  - **Where it hooks in:** `DiscardEntriesGitAction` (a file, a selection, a folder; an unstaged discard doesn't copy
    untracked files, which it leaves alone; "Undo the move" of a staged move keeps both its paths, and the new file that
    it deletes is the copy's), `DiscardAllGitAction` (one record for the restored files and the deleted
    new files: a `keepingDiscarded` inside another joins its record, through the coroutine context's `OuterDiscard`),
    `ApplyHunkGitAction` for `HunkAction.Discard` (`DiscardKind.HUNK` or
    `LINE`), and `DeleteFileGitAction`. A folder that can't be moved, as into a git dir on another file system, is
    deleted as before and can't be undone.
  - **Why a folder of Leaf's:** unreferenced objects go at git's next gc after `gc.pruneExpire`, or at once with
    `git gc --prune=now`, JGit doesn't freshen an object that exists, and a big file would be compressed into the object
    database. A ref shows in `git log --all`, and the stash list is shared by every worktree, where an agent's
    `git stash pop` could apply a discard. The folder is invisible to git, and the file watcher ignores it and doesn't
    watch it (found in a dev run: as git doesn't ignore what's in the git dir, the folder got a recursive watch of its own).
  - **How long:** `DISCARD_KEPT_DAYS` (14), pruned when a discard is kept and when the list is read; past
    `MAX_DISCARDED_BYTES` (1 GiB) the oldest go, never the newest. A folder without `record.json`, a discard that never
    finished, goes after a day. Record times only go up (`lastTime`), so the folders sort as they were made. A linked
    worktree's records go with its git dir.
  - **Undo** (`DiscardRestorer`, `PlanDiscardRestoreGitAction`, `RestoreDiscardGitAction`), path by path
    (`RestoreWay`): a file and its index entry that are as the discard left them go back as they were (`AS_IT_WAS`: the
    copy is moved back, and the index entry gets no stat data, so git and JGit compare the content). Its blob is written
    again with `git hash-object -w`: JGit caches the loose objects it has seen, so after git's gc removed the blob, JGit
    still said it was there and its inserter wrote nothing (found by a test). Without git, JGit's inserter writes it. A
    file that changed
    since gets the discarded lines back by `git merge-file` of the file, the discard's result and the discarded version
    (`MERGED`), when the merge is clean, and the executable bit that the discard changed (found by the harness: a
    discarded `chmod +x` was lost when the file had been edited since). One that is as it was before the discard is `ALREADY_BACK`. Anything else
    (overlapping edits, a binary file, a file made where a deleted one was, an index entry changed since, a folder of the
    path that is a link out of the working tree) is `CHANGED_SINCE` and stays. The index is locked while it's compared and
    written. The paths that come back leave the record, which goes once none is left; the others wait for a later Undo.
    With nothing that can come back: `DiscardRecordError.ChangedSince`, and nothing changes.
  - **The strip** (`DiscardStrip`, `successStrip`, after the rewrite strip): "Discarded the changes to Parser.kt." (or
    N files, a hunk, a line, Delete file's "Deleted build.log.", Discard all's "…and deleted 3 new files."), Undo right
    after the text, and ×. It stays until it's closed, the next discard, or a worktree switch. After Undo: "Parser.kt is
    back.", "The 3 files are back.", "2 of the 3 files are back.". Undo (`undoDiscard`) plans first, and asks
    (`ConfirmableAction.RestoreDiscardPartly`: "Restore 3 of the 4 files?", naming those that stay) only when some files
    changed since and others can come back. Otherwise the task runs (`TaskType.RestoreDiscard`, `RestoreDiscardUseCase`),
    whose `ErrorDialog` names the files that changed. The discards' toasts ("File discarded" and the like) went, as the
    strip says it.
  - **Recently discarded** (`Screen.RecentlyDiscarded`, `RecentlyDiscardedViewModel`), in Unstaged's ⋯ menu and the
    Actions list: the worktree's records, newest first, each with its file's name or count, its kind and folder, its age
    and Restore, which goes through `undoDiscard`.
  - **Not covered:** a hard reset, Abort, Skip, dropping a stash, Use ours and Use theirs, and file history's Restore,
    which keep their warnings. A file added with `git add -N` that Delete file or Discard all deleted comes back as an
    untracked file: its intent-to-add entry, which they drop, isn't kept, and JGit can't write one.
  - Tests: `UndoDiscardTest` (data: each discard path and its Undo against a snapshot of the working tree, the index and
    `git status`, CRLF with `core.autocrlf`, a binary file, the executable bit, a link, a deleted file, a staged change, a
    staged new file and deletion, an undone move, a submodule's commit, Discard all's new files and folders, a hunk and a line, two hunks
    with the first merged back, an agent's edit kept, overlapping and binary edits refused, partial Undo, already back,
    Delete file of a file and a nested repository, a linked worktree, a copy that fails, retention, a blob that git's gc
    removed, with and without git, a link or a file in place of a folder, a stale status, an unstaged discard with a
    moved submodule, an unreadable untracked file, an index entry staged since, the stat data put back),
    `UndoingDiscardsTest` (a `TestTab`), `DiscardNoticesTest`, the watcher in `WatchedRepositoryTest` and `RefreshingOnChangesTest`,
    `DiscardStripTest`, `RecentlyDiscardedDialogTest`, the dialog in `ConfirmActionDialogTest`, the menu in
    `DiscardAllMenuTest`. 31 mutations: 30 were each caught by a named test, six of them after a test was added. The
    31st kept the old stat data in a restored index entry, and survived: git compares the inode, and JGit's racily
    clean check caught it in the test. The reset stays, as `git update-index --cacheinfo` writes none either. The real
    tab ran through the Dagger graph in a temporary harness against the demo's repository: a strip and its Undo,
    Discard all asking about the one file that changed, a nested repository back from "Recently discarded".

**Menus taller than the window (fork-only, 2026-11-03, `ui/components/menu/MenuFit.kt`):** a right-click menu
(`showPopup`, behind `ContextMenu` and `DropDownMenu`) and a header menu (`SortMenuPopup`: the ⋯, sort, columns, View and
style menus) stay 8 dp from the window's edges (`MENU_WINDOW_MARGIN`), and scroll when they're taller than that. Option A
of the Design canvas "Leaf long context menus", chosen with the user: a log chip's menu with its remote branch's items
(25 entries, about 880 dp) doesn't fit the default 1280 × 720 window's 692 dp.
- **Before:** a right-click menu taller than the window was pinned to its top and bottom and scrolled with the wheel,
  with nothing to say so (its edge often fell between two rows), and took no key but Esc. A header menu didn't scroll:
  its rows past the window's edge were measured at 0 dp and couldn't be reached.
- **Where it opens:** at the pointer when it fits, else moved left or up just enough (`menuPositionAt`, `fittedStart`);
  a header menu below its button, else above it, else moved up (`menuTopBelowOrAbove`, in
  `BelowRightAlignedPositionProvider`, which the log's branch filter list uses too). `fitsWindowHeight` cuts the menu to
  the window's height less the margins: a popup is measured with the window's size as its constraints.
- **Scrolling** (`MenuScrollColumn`): a 4 dp scrollbar 3 dp in from the right edge (`scrollbarNormal`, `scrollbarHover`
  while dragged) and a 16 dp fade at each end that has more entries, drawn over the viewport. Not Compose's
  `VerticalScrollbar`: the menus size to their widest entry (`IntrinsicSize.Max`), and it throws when asked for its
  intrinsic size. A press in the 10 dp strip at the right edge goes to the scrollbar (`PointerEventPass.Initial`), not
  to the entry under it: on the thumb it drags, on the track it pages.
- **Keys** (`movesInMenu`): ↑ and ↓ move the focus between entries, Home and End to the first and the last that can be
  picked (a `FocusRequester` per entry), Enter picks (the entry's `clickable`), Esc closes. The focused entry scrolls
  into view 16 dp clear of the fades (`ClearOfFades`, a `BringIntoViewSpec` given as `LocalBringIntoViewSpec`). The
  `clickable`'s own focus indication highlights a right-click menu's focused entry.
- **Not changed:** the text fields' Copy and Paste menu (`AppContextMenuRepresentation`), and the lists that have their
  own height (the worktree picker, the branch filter's list, the clone dialog's choices). No submenus (option B).
- Tests: `MenuFitTest` (placement, the thumb), `LongMenusTest` (rendered in a 400 × 300 window: a 30-entry right-click
  menu cut to 8 px from the edges with every entry whole, the wheel, ↑ ↓ through every entry clear of the fades, Home
  and End past disabled entries, the focused entry's highlight, Enter and Esc, a menu at the pointer and one moved to
  fit, the scrollbar's pixels, dragging it without picking, a real right-click, and a 30-option header menu). 13
  mutations: 12 caught by a named test; the 13th took out a focus highlight of Leaf's own, which the `clickable`'s
  indication already draws, and that code went.

## Repository tabs

**Opening a tab:**
- Paths in: `App.start` restores tabs from prefs (`AppViewModel.loadPersistedTabs`) and handles the CLI argument; the
  Welcome page (picker or recent repos) calls `RepositoryTabViewModel.openRepository`; the toolbar switcher's "Open a
  repository…" and its recent repositories replace the current tab (upstream's Open menu did); "Open in new tab" on a
  worktree (fork-only, see Identity) selects or adds one.
- `AppViewModel.addNewTabFromPath` only adds a tab. Replacing goes through `replaceTab(tab, path)` (fork-only), with the
  tab from `LocalTab`, and disposes the old one (see DI, coroutines, state). The tab used to be found by path, which
  matched any tab without one: the Welcome page, or a tab whose path nothing had collected yet (a lazy `stateIn`),
  such as one scrolled out of the tab bar. So adding a tab from the CLI, a submodule or a worktree switch could
  replace such a tab, which kept running.
- Tabs load lazily. `AppTab` calls `loadTab()` when a tab is first composed.
- Then `OpenRepositoryUseCase` → `OpenRepositoryGitAction`, which validates the path and returns the git dir. After
  that: `RepositorySelectionState.Open(gitDir)`, the working-tree path goes into recent repos, then
  `RefreshDataUseCase(ALL)` and `ObserveRepositoryToRefreshUseCase()`.
- Fork-only: a linked worktree doesn't go into recent repos (`isLinkedWorktreeGitDir`, a `commondir` file in the git
  dir), however it's opened. Its repository does, and agents' worktrees get deleted, which left dead entries.
- Fork-only: "Start a local repository" (`RepositoryTabViewModel.initLocalRepository`) opens the repository once
  `InitLocalRepositoryGitAction` made it, and shows its failure, such as a folder that can't be written, in
  `ErrorDialog` (`TaskType.RepositoryInit`). The failure used to be thrown and lost.
- Fork-only: a path that is a removed linked worktree's git dir opens its repository instead
  (`repositoryOfRemovedWorktree`): git pruned the git dir, or the worktree's folder is gone. It's found from the path
  alone, as git keeps those git dirs in `<common git dir>/worktrees/<id>`. That's how a tab restored on a worktree
  that an agent removed while Leaf was closed opens.

**State per tab:**
- `InMemoryRepositoryDataRepository`: status, local branches, current branch, tags, remotes, log, stashes,
  submodules, selection state, repo state, rebase state, author, persisted commit message.
- `InMemoryRepositoryStateRepository`: current task, completed tasks, last-operation timestamp, refresh trigger.
- UI state is mostly in one large `RepositoryOpenViewModel`: side panel, log, status, diff.

**Keys:** the tab's shortcuts are an `onPreviewKeyEvent` on `RepositoryOpenPage`'s column, which sees every key
before the views inside it and consumes the ones it matches. So a view's own Esc handler there never runs (upstream's
`FileHistory` and `Blame` have one), and a view that should close on Esc goes in the tab's EXIT branch.
- Fork-only: that branch first closes the find strip of the view that has the focus (`FindTargets.closeFocusedFind`,
  see Find, go to line and Select all), then leaves file history's two versions (`escapeHistory`) or closes file
  history, then an expanded blame, then the last closeable view (`CloseableView`:
  the diff, the searches, the commit field's co-author suggestions, the commit message in the centre pane, a
  comparison, its full view, a commit's changes in it and its list of refs, in the order they opened).
- Keys reach the tab's handler only while something in it has the focus. File history and an expanded blame take it
  while shown, so closing either, with Esc or its X (the `onClose` in `RepoContent` and `MainContentView`), gives it
  back to the tab (fork-only). Closing the diff gives it to the log's list instead, which stays visible beside it (see
  The diff above the log). Selecting a file's diff, which minimizes blame, needs nothing: the click focuses the file's row.
- Fork-only (2026-11-09): closing the Staged or the Unstaged search, with Esc or its ×, takes its field away, so one
  frame later the tab takes the focus if nothing in it has it (`takeFocusIfNothingHasIt`, which the panes' folds use
  too). `StatusPane` used to ask for the tab's focus when either search opened, which took it from the search field
  that had just asked for it, so typing went nowhere (upstream's code, reproduced in a harness).
- A view that covers others is checked there by what is shown, not added to `CloseableView`: the log search adds
  itself again whenever its results change, and would then come before it.
- Fork-only: folding the branches pane (Ctrl or Cmd+Shift+B) or the changes pane (Ctrl or Cmd+Shift+C) removes what had the focus
  when it was in the pane, so the tab takes the focus a frame later if nothing in it has (see The branches pane's fold toggle
  and The changes pane's fold toggle).

**Identity and persistence:**
- Tabs are identified by object, not by path. Opening a repository from the Welcome page or the CLI never looks for
  a tab that has it.
- **Switching worktrees (fork-only, Phase 2b, `docs/fork/worktree-switching.md`):** a tab stands for a repository
  and switches between its worktrees in place, as a checkout switches branches. `SwitchWorktreeUseCase(folder)` runs
  as a foreground task (`TaskType.SwitchWorktree`, no toast):
  1. opens the folder (`IOpenRepositoryGitAction`); a failure leaves the tab where it was, with `ErrorDialog`. The
     tab's own worktree changes nothing;
  2. stops the file watcher's watch (`ObserveRepositoryToRefreshUseCase.stop`);
  3. `RepositoryDataRepository.switchWorktree(gitDir)` sets what belongs to a worktree to Loading (status, current
     branch, repository state, interactive rebase, draft messages, submodules), then `Open(gitDir)`. The shared data
     (branches, tags, remotes, stashes, log) stays on screen until the refresh replaces it;
  4. marks the new worktree as the tab's in the worktree list (`withCurrentWorktree`), so the picker, the Worktrees
     section and the branch badges follow right away rather than after git listed every worktree again;
  5. watches the new worktree, refreshes ALL, and waits until the status and the repository state are loaded (10 s
     at most): until then the status pane shows the old worktree's files and merge or rebase buttons, and an action
     on them would run in the new worktree.

  The tab keeps its `TabComponent` and view models. Every git action reads the git dir from the selection state when
  it runs (`UseCaseExecutor.executeTask`), so they follow. What did keep the worktree:
  - the file watcher (see Refresh) and refreshes already running (see Data state);
  - the draft commit message: it's saved a second after typing, so `persistMessage` notes the git dir when typed and
    `PersistCommitMessageUseCase` takes it. A switch leaves the waiting save to finish for the old worktree;
  - view state, reset on `worktreeSwitches()` (`RepositorySelectionState.kt`, each `Open` that follows an `Open` of
    another git dir): `StatusViewModelExtender` loads the new worktree's messages into the fields, even when they
    weren't empty, turns amend off and clears Staged's and Unstaged's collapsed folders; `RepositoryOpenViewModel`
    closes the diff of an uncommitted file, blame and file history. The selected commit, the log's scroll position
    and search, and the side panel stay;
  - the tab: `RepositoryTabViewModel` calls `AppViewModel.worktreeSwitched`, which saves the tabs (the name may not
    change, and `App.kt` saves on a name change) and closes the old git dir's `Git` unless another tab has it open.

  Entry points: a double-click on a Worktrees row, on a local branch that another worktree uses (side panel and log),
  "Switch to worktree" in those menus, the checkout refusal's button (`RepositoryTabViewModel.switchToWorktree`), and
  the toolbar's switcher. A switch happens even when another tab shows that worktree.
- **A tab whose worktree was removed (fork-only):** `FollowRemovedWorktreeUseCase`, started by
  `RepositoryOpenViewModel`, checks each time the worktree list is read. When `repositoryOfRemovedWorktree` says that
  the tab's git dir or its folder is gone, the tab switches to the main worktree (`TaskType.FollowRemovedWorktree`,
  whose toast says why). The removal itself triggers the read: the file watcher watches the tab's git dir and
  `<common git dir>/worktrees`, and the list fails once the git dir is gone, or lists the worktree as prunable once
  its folder is. Another tab, a terminal or an agent may have removed it.
- **Opening a worktree in a new tab (fork-only):** "Open in new tab" in a worktree's menu always adds a tab at the end
  (`AppViewModel.openNewTab`), even when another tab shows that worktree: tabs have names of their own (next bullets),
  so two tabs of one worktree can be told apart. Before it, each tab that shows the worktree has an item of its own,
  "Go to tab “review”", in the tab bar's order, five at most, each naming its tab (cut after a word past 40 characters)
  and selecting it (`AppViewModel.selectTabIfOpen`). Until 2026-11-03 "Open in new tab" selected the first such tab,
  which the user found misleading.
  - Which tabs: `RepositoryOpenViewModel.worktreeTabs`, on `Dispatchers.IO`, from the worktree list and
    `AppViewModel.openTabs` (each tab with its path and its title as the tab bar shows it), through `tabsOfWorktrees`
    (`domain/worktrees/WorktreeTabs.kt`).
  - Tabs and worktrees are compared by the real paths of their git dirs: `gitDirOf`
    (`domain/worktrees/RepositoryPaths.kt`) turns a working tree into its `.git` folder or the git dir its `.git` file
    points to (absolute or relative), and keeps a git dir as it is. A tab gives `pathToPersist`, so an open tab gives
    its git dir and one that hasn't loaded the path it was created with.
  - Tests: `WorktreeTabsTest` (domain, folders laid out as git does), the menu in `WorktreesSectionTest`. The view model
    ran through the Dagger graph in a temporary harness: three more tabs of one worktree, two renamed, and each Go to
    tab selecting its own. 6 mutations were each caught by a named test.
- **Tab name and tooltip:** `RepositoryTabViewModel.repositoryPath` (the tooltip) is `workTreeOf` the git dir: for a
  linked worktree's git dir, the folder that its `gitdir` file names, not `<common git dir>/worktrees/<name>`;
  otherwise the git dir without `/.git`, as before. "Open another repository" compares this path with the working
  tree, so it replaces a linked worktree's tab too. The name comes from `tabNamesOf` (fork-only): a linked worktree's
  tab is named after its repository, the main worktree's folder (a bare repository's without `.git`), and
  `TabInformationProvider.worktreeName` is the worktree's folder, which the tab shows lighter after a `·`, as does the
  window title. Other tabs are named after their working tree's folder, as before. A name that the user gave the tab
  takes the place of both (next bullet).
- **A tab's name and colour (fork-only, upstream issue 242, 2026-11-03, `domain/tabs/`,
  `ui/components/TabLookParts.kt`):** a tab can have a name of the user's and a colour. Both belong to the tab: every
  tab of a repository opens with its folder's name, and a rename or a colour changes that tab only. Chosen with the user
  from mockups: a right-click menu, and a double-click that renames in place; a 3 dp stripe along the tab's top (over a
  tint and a dot); a renamed tab shows its name alone (B1, over keeping the worktree after it and a colour shared by the
  repository's tabs). The first version kept them per repository, in `<common git dir>/leaf`; the user found it strange
  that renaming one tab renamed the repository's other tabs (2026-11-03). On macOS the tabs are in the title bar since
  2026-11-05, where the fill marks the selected one (see The window).
  - **What a tab shows** (`titleWith`, `TabTitle`): the user's name alone, or else the repository's folder and the
    linked worktree after it. The tooltip stays the path, so it still says which worktree a renamed tab shows, and so
    does the toolbar's switcher. `tabName` and `worktreeName` give the shown title, so the window title and the quit
    dialog follow.
  - **Names** (`tabNameOf`): on one line, runs of white space as one space, trimmed, at most 100 characters. A blank
    name or the repository's folder name is no name, so typing the folder's name resets it.
  - **Colours:** a graph lane's number, 1 to 6, so a colour follows the style: Teal's lane 2 is orange, Tonal's red.
  - **The tab's state** (`RepositoryTabViewModel.look`, made from the factory's `initialLook`): kept through a worktree
    switch, lost when the tab closes or "Open another repository" replaces it. A change saves the tabs
    (`AppViewModel.tabLookChanged`). "Open in new tab" opens a tab without it. A rename reads the folder's name from the
    path when nothing has shown the tab's title yet (its flows start when collected), as for a tab scrolled out of the
    tab bar; it was dropped before (found by the harness).
  - **Saved** in the prefs node as `latestRepositoriesTabsLooks`, next to `latestRepositoriesTabsOpened`: a JSON list
    with each saved tab's path, name and colour, in the same order (`savedTabLooksJson`). At the start, a tab gets the
    look saved in its place for its path (`savedTabLooks`), so a tab list that an older Leaf saved again (it doesn't
    know the key) gives a tab its own look or none, never another tab's. A list or a value that can't be read is none.
    The list of paths keeps its format, which older versions read as before.
  - **The menu** (`tabContextMenuItems`, through `ContextMenu` around each tab in `TabsRow`): "Rename tab…" with the
    hint "Double-click", a row of colours (`TabColorsRow`: no colour, then the style's six lanes, with a ring on the one
    set), "Reset name" while the tab has a name of the user's, a separator, "Close tab". A Welcome page's tab has only
    Close tab, and a double-click on it does nothing. The colour row is the fork-only
    `ContextMenuElement.ContextCustomEntry`, a row of its own that gets the function that closes the menu.
  - **Renaming** (`TabNameField`, in place of the title, with the name selected): the field holds the whole title, with
    no worktree after it, as the renamed tab will show. Enter and a click elsewhere keep what was typed, Esc doesn't,
    and Tab and Ctrl+Tab do nothing (they moved the focus on, which ended it). While it shows, `App.AppTabs` leaves the
    tab bar's keys (the next and previous tab, Cmd+T, Cmd+W) to the field, and `AppChrome.isTabBeingRenamed` keeps the
    tab's content from taking the focus on its own: a tab that loads after the double-click that selected it would close
    the field. After Enter or Esc the current tab's content takes the focus
    (`RepositoryTabViewModel.contentFocusRequests`), as the tab's shortcuts need it.
  - Tests: `TabLookTest` and `SavedTabLooksTest` (domain: the names, the title, the saved list, an older Leaf's list,
    values that can't be read); `TabLookMenuTest` (app, the real `TabsRow` rendered: each kind of tab's menu, picking a
    colour, Reset name and Close tab, a double-click with Enter, Esc, a click elsewhere and Tab, a renamed worktree's
    tab, the menu's Rename, the stripe's pixels in three styles; PNGs of the tab bar, its menu and a rename in four
    styles and both themes with `LEAF_RENDER_DIR`). The view model ran through the Dagger graph in a temporary harness
    against `/tmp/leaf-tab-names-demo.sh`'s repositories: a rename and a colour, another tab of the repository opening
    with its folder's name, a worktree switch, Reset name, and the tabs saved and loaded again. Not covered by a kept
    test: the view model's look (it needs the Dagger graph), `App.AppTabs`' key guard and the content's focus, which
    need the window. 18 mutations of the names, the title, the saved list, the menu, the field and the stripe were each
    caught by a named test.
- Persisted keys in the prefs node (`LeafConfig`, see Name): `latestRepositoriesTabsOpened` (JSON),
  `latestRepositoryTabSelected`, and
  `lastOpenedRepositoriesList`. Fork-only: `latestRepositoriesTabsLooks`, the tabs' names and colours (above).
- What is saved: open tabs as their git dir (`Open.path`), and tabs that haven't loaded yet as the path they were
  created with (`RepositoryTabViewModel.initialPath`). Tabs on the welcome page (`None`) are skipped.
- Never save `repositoryPath.value`. It is started lazily and stays `null` until something collects it, which tabs
  scrolled out of the tab bar never do. `loadPersistedTabs` skips a `null` in the saved list (upstream's 2040386b), so
  that tab is lost; it used to throw at startup.

## The window

Fork-only, 2026-11-04 and 05, `docs/fork/window-chrome.md`: direction A of the Design artifact "Leaf window chrome
review" for every style, and C as the Leaf style (see Styles under Conventions). The decisions, chosen with the user,
are in section 8 of the doc. Windows came last (step 8), and hasn't been run on Windows yet. Linux has it as an option
since 2026-11-06 (section 10, and Leaf's own frame on Linux below).

**The title bar (macOS and Windows, `ui/window/WindowTitleBar.kt`):** the tabs are in the window's own title bar, which
Leaf draws through JetBrains Runtime's custom title bar (`JBR.getWindowDecorations()`, the API that IntelliJ and Jewel
use), behind the `WindowTitleBar` interface.
- `windowTitleBarOf(window)` gives one on macOS and Windows when the runtime has it
  (`JBR.isWindowDecorationsSupported()`), else null: a runtime other than JetBrains' keeps the system's bar, with the
  tab row under it in the new look, and so does Linux unless Leaf draws its own frame there (below). JBR's custom title
  bar is for Windows and macOS only (its `Window.CustomTitleBar` says so). `App.kt` takes the Linux bar when there's no
  JBR one (`windowTitleBarOf(window) ?: linuxFrame?.titleBar(window)`). `org.jetbrains.runtime:jbr-api` 1.9.0 is an
  `implementation` dependency of `app`, at the
  version that Compose's `foundation-desktop` already brings at runtime, so nothing new ships. Not Jewel, whose
  `DecoratedWindow` needs its own theme in place of Material.
- `TitleBar` (`App.AppTabs`) is 40 dp (`TITLE_BAR_HEIGHT`), and a line taller at a bigger text size (`withText`, as its
  28 dp tabs), given to JBR in points, and set again only when that, the text size or the display's scale changes.
  Setting it again as full screen started made JBR drop a resize event, so full screen only takes away the left padding,
  the window buttons' `leftInset` (80 pt, 0 in full screen).
- **Room for the window's buttons** (`titleBarPadding`): the content starts after `leftInset` (macOS's buttons), but at
  least 12 dp from the edge (`TITLE_BAR_EDGE_PADDING`, as the toolbar's, for Windows and macOS's full screen), and ends
  `TITLE_BAR_FREE_STRIP` before `rightInset` (Windows' buttons; 0 on macOS). Insets are in the window's units, points on
  macOS and pixels at 100% on Windows, so the scale converts them as it does the height.
- **Windows' buttons** are drawn by JBR over Leaf's bar: `setButtonsDark` sets JBR's `controls.dark` while the frame's
  text is lighter than the frame (`hasDarkBar`: dark themes and the Leaf style), and JBR sets the bar again when it
  changes. macOS's buttons follow the system's appearance, so it does nothing there.
- **Clicks:** the bar is the system's (a drag moves the window, a double-click zooms or maximizes it, edge snapping and
  tiling work), except where `Modifier.titleBarControl` marks a control: the whole tab row (`TabsRow`). At each pointer
  event, in `PointerEventPass.Initial`, `TitleBarPointer` decides and `TitleBar` calls `forceHitTest`: a press on a
  control and everything until its release are Leaf's, so dragging a tab never moves the window, and a drag from the
  empty bar stays the window's.
- **A full tab bar** (option 1 of 3, chosen with the user after the spike): the bar's last 110 dp
  (`TITLE_BAR_FREE_STRIP`) never hold a tab, so the window can always be moved from there. Tabs share the bar down to
  120 dp each (`titleBarTabWidth`, after the gaps and the + button), then scroll, with ‹ and › (`TabScrollArrow`) in
  place of the scrollbar that the row shows above itself elsewhere.
- **The selected tab shows whole** (fork-only, upstream issue 368, 2026-11-09, `ui/components/RevealInView.kt`), here and
  in the plain tab row, however it was selected: a click, Ctrl+Tab, a tab added, "Go to tab". `TabsRow` scrolls the
  least that shows it (`revealItem`, `revealScrollDelta`): one cut at an edge slides in, one out of sight jumps in at the
  edge it was beyond. It used to scroll only when a tab was added, to the end, so Ctrl+Tab could select a tab out of
  sight. Tests: `SelectedTabInViewTest`.
- **The tabs** (`TitleBarTab` in `ui/window/TitleBarTabs.kt`, which upstream's `Tab` hands over to with `inTitleBar`;
  `TabsRow`'s `titleBarWidth`): 28 dp tall, 168 dp when there's room, 4 dp apart, the repository's icon before the name
  (a Welcome page's tab has none). The selected tab is filled with `frame.control`, outlined with `frame.control.edge`,
  with a 1 dp shadow on a light frame, its name in `frame.text`, medium; the others are plain, in `frame.secondaryText`,
  half filled on hover. A tab's colour stays a stripe along its top; the selected tab's underline went. Renaming, the
  menu, reordering and the keys are as before.
- The conflict resolver's Focus hides the tabs, and the empty bar stays, as it holds the window's buttons. A
  `MaterialDialog`'s scrim covers the bar too. The window's title is still set, for macOS's Window menu, the Dock and
  Mission Control, but isn't drawn.
- Tests: `TitleBarPointerTest` (a press on a control or on the empty bar, a drag out of the tabs or onto them, no
  controls), `TitleBarInsetsTest` (the room for macOS's and Windows' buttons, the buttons' darkness for every built-in
  style, and a bar rendered with Windows' insets that follows a theme change; 5 mutations each caught),
  `TitleBarTabsTest` (the width rule, a few tabs, tabs that shrink, tabs that scroll with arrows; PNGs in five styles,
  light and dark, with `LEAF_RENDER_DIR`). The real window was tried in dev runs by the user: clicks, reordering,
  renaming, moving the window, full screen.

**Leaf's own frame on Linux (an option, `ui/window/linux/`, 2026-11-06, section 10 of the doc):** Settings → Appearance
→ "Tabs in the title bar", on Linux only and off by default (`AppConfig.LinuxTitleBar`, `linux_title_bar`), gives the
window an undecorated frame of Leaf's, with the tabs in its title bar as on macOS and Windows. Built as IntelliJ does
it behind an option. Everything Linux-only is in the package; the shared title bar has two hooks with defaults that do
nothing (`WindowTitleBar.pointerOnBar`, `startButtons` and `endButtons`), and `App.kt` about ten lines.
- **When Leaf starts** (`LinuxFrame.atStart`, before the window exists, as a frame can't come or go while it's open):
  with the setting on and `LinuxFrame.support` saying `Supported`, the `Window` is `undecorated`, `LinuxFrame` reads the
  desktop's button layout, and `LinuxFrame.isDrawn` is set. The row says "Restart Leaf to apply it." while the setting
  and the window differ.
- **Where it's allowed** (`linuxFrameSupport`, `LinuxFrameSupport.Reason`): JetBrains Runtime's `WindowMove`
  (`JBR.isWindowMoveSupported()`, which the Linux `.jar` run on another Java lacks), AWT's X11 or Wayland toolkit, not
  WSL, no tiling window manager (i3, Sway, Hyprland, Regolith and others, before the stacking ones: Regolith calls
  itself `Regolith:GNOME`), and a desktop it knows stacks windows (`XDG_CURRENT_DESKTOP`, `XDG_SESSION_DESKTOP`,
  `DESKTOP_SESSION`: GNOME, KDE, Xfce, Cinnamon, MATE, Budgie, Pantheon, LXQt and others). Elsewhere the system's frame
  stays, logged, and the row is greyed out with the reason.
- **The bar** (`LinuxWindowTitleBar`): a drag from the empty bar past 4 px asks the window manager to move the window
  (`JBR.getWindowMove().startMovingTogetherWithMouse`, `_NET_WM_MOVERESIZE` on X11), which keeps its snapping. Not on
  the press: the window manager takes the pointer then, and after a quick click, whose release came first, xfwm4 went on
  moving the window until the next click (found in the container). `TitleBar` passes the press, the moves and the
  release of a press that began off the controls. A second press within the desktop's double-click time
  (`awt.multiClickInterval`, 500 ms without one) maximizes or restores. The free strip and the controls are as on macOS.
- **The buttons** (`WindowButtons`, `WindowButtonLayout`): the desktop's own layout (`readWindowButtonLayout`): GNOME's,
  Cinnamon's and MATE's `button-layout` through `gsettings`, KDE's `ButtonsOnLeft` and `ButtonsOnRight` through
  `kreadconfig6` or `kreadconfig5`, Xfce's `button_layout` through `xfconf-query`, else minimize, maximize and close at
  the right. GNOME's default is close alone. 34 × 28 dp, a glyph in `frame.text` (`frame.secondaryText` while another
  window is active), filled as the tabs are on hover, close red (`#C42B1C`). Minimize sets `ICONIFIED`, maximize toggles
  `MAXIMIZED_BOTH`, close dispatches `WINDOW_CLOSING`, so quitting asks as before. In the bar's row, before and after
  the content (`TitleBar` is a `Row` now; without buttons it lays out as before).
- **The frame** (`LinuxWindowFrame`, around the window's content in `App.kt`): a 1 dp line in `frame.controlEdge`, none
  while maximized, and a smallest size of 640 × 400. Compose resizes an undecorated window from its edges itself
  (`UndecoratedWindowResizer`, a layer over the content), so Leaf has no resize code: its own handles, first built,
  were never reached. Without the smallest size, the bottom edge left the window 1 px tall.
- **Checked in a container** (Ubuntu 24.04 arm64, Xvfb, JBR 25.0.4.1 for Linux, Leaf's jars with skiko's Linux runtime;
  driven with xdotool): xfwm4 and Mutter on X11, and KWin (see section 10 of the doc). Not checked: a Wayland session
  (Leaf runs under XWayland), real scaling, how it feels.
- **Lost against the system's frame:** the window menu on a right-click on the bar, the desktop's own button look,
  rounded corners and the shadow.
- Tests: `LinuxFrameSupportTest`, `WindowButtonLayoutTest` (each desktop's values and tools, with a fake),
  `LinuxWindowTitleBarTest` (the drag rule, double-clicks, the buttons' places and clicks rendered, a press on a tab or
  with the secondary button; PNGs in Tonal, Classic and Leaf with `LEAF_RENDER_DIR`), `LinuxWindowFrameTest`,
  `LinuxTitleBarRowTest` (each reason, the restart note, Linux only), `LinuxTitleBarSettingTest` (data). The macOS and
  Windows title bar tests pass unchanged. 12 mutations were each caught by a named test.

**Where the window opens (fork-only, 2026-11-12, `domain/window/SavedWindow.kt`, `ui/window/WindowPlacements.kt`, item 10
of `docs/fork/upstream-sync-2026-11.md`):** Leaf opens as it was when it closed: maximized or floating, and a floating
window at its size and place. It always opened maximized before. Upstream keeps maximized or floating only; this was
written for Leaf from the problem.
- **Kept** in the prefs node, with the pane widths (`SavedWindowPreferences.kt`, `AppSettingsRepository.savedWindow`):
  `windowPlacement` (`floating` or `maximized`), and `windowX`, `windowY`, `windowWidth` and `windowHeight`, where the
  window last was while it floated, which a maximized window goes back to when it's restored. In AWT's units: points on
  macOS, pixels at 100% on Windows and Linux. A mode that this version doesn't know reads as maximized; bounds missing a
  value, or that can't be a window (`isPlausible`: 1 to 100,000 wide and tall, within a million of the origin), as none.
- **When** (`KeepWindowPlacement`, in `App.kt`'s window): 500 ms after Compose's `WindowState` last changed
  (`KEEP_WINDOW_DELAY_MS`: a drag and the system's animations change it many times a second), and once more as the window
  closes when Leaf quits, so a move just before Cmd+Q counts. The bounds are the AWT window's own. Until the window
  shows, its bounds are AWT's first ones (80 × 28 at the top left on macOS), so nothing is kept until it has been seen
  showing, and the closing save only after that: as Leaf quits, the window no longer counts as showing, but keeps its
  bounds. `WindowPlacements` (app singleton) writes only what changed, and reads the node once. The JVM writes the node
  to disk at exit.
- **What** (`after`): a floating window keeps its bounds, and a maximized one the bounds it had while it floated. A
  minimized window changes nothing (Windows moves it to -32,000), and neither does full screen.
- **macOS full screen isn't restored** (decided 2026-11-12, as the task left it open): Leaf opens as it was before it
  went full screen, maximized or floating at its bounds. A full-screen window opens in a Space of its own, with an
  animation, at every launch, and the title bar's room for the window's buttons changes as full screen starts (see The
  title bar). Restoring it would be a third mode in the model and in `windowStateOf`.
- **Where it opens** (`windowOpening`, `fittedToScreens`, on `usableScreenAreas()`: each screen's bounds less
  `Toolkit.getScreenInsets`, the menu bar, the Dock and the taskbar, the main screen first). The first run opens
  maximized, at 1280 × 720 at the system's place under it (`DEFAULT_WINDOW_SIZE`), as before. A saved floating rectangle
  goes on the screen that it overlaps most, the main one on a tie, no larger than that screen's usable area. Across and
  down apart, it keeps its place where it lies on that area, or within 16 points past its left, right or bottom edge
  (`EDGE_ALLOWANCE`: Windows counts its invisible resize borders, about 7 px at 100%, in a window's bounds, so a window
  flush against an edge is a little past it), and otherwise moves the least that puts it wholly on the area: never above
  its top, so the title bar is on the screen. On no screen, as after a monitor was unplugged, it's centred on the main
  screen. A window that spanned two screens opens on the one that had most of it. A maximized window opens maximized on
  the screen that its fitted rectangle is on, and goes back to that rectangle when it's restored (Compose sets a new
  window's size and position before it maximizes it).
- **A floating window as big as the screen's usable area counts as maximized** on macOS (AWT reports a window whose
  frame is the zoomed one as zoomed) and under Mutter (which maximizes it), so it's kept as maximized.
- **Checked on this Mac:** dev runs with keys seeded in `LeafDevConfig` (floating, on a screen that is gone, maximized,
  the first run), the window's bounds read with `CGWindowListCopyWindowInfo`; and a temporary harness that drove a real,
  unfocusable Compose window through maximize, restore, full screen and back, a move and a quit right after it, and a
  quit before the window showed, each start floating and maximized.
- **Checked on Linux** (the `leaf-x11` container: Ubuntu 24.04 arm64, Xvfb at 1600 × 1000, JBR for Linux, the fat jar
  with skiko's Linux runtime; xdotool, xwininfo, xprop, wmctrl). Leaf's own frame, under xfwm4 and Mutter on X11: the
  window opens at its bounds, the same across restarts; a move is kept; a maximized start restores to its rectangle with a
  double-click on the bar; a window too large is fitted. The system's frame: under Mutter, the same across restarts;
  under xfwm4 (Xfce) **the window grows 4 px taller at each restart**, as AWT sizes a new decorated window with its own
  guess of the frame's borders and reports the larger size once xfwm4 sets its own; it stops at the screen's height. A
  minimized window kept nothing. Not checked: a Wayland session (XWayland), KWin, real scaling.
- **Windows** (not run; from the code): the bounds of a minimized window (-32,000) change nothing, and would be moved
  onto a screen anyway; the invisible borders are in the edge allowance; a window snapped to half the screen reports
  floating at its snapped bounds, and opens there as a plain window; a maximized window that Win+Shift+arrow moved to
  another monitor opens maximized on the screen of its last floating rectangle, as AWT doesn't give Windows' restore
  bounds. The screens' and the window's bounds come from the same AWT coordinates, which weren't seen with screens of
  different scales.
- **Removed:** upstream's `AppWindowPlacement`, its conversions (`extensions/WindowPlacement.kt`) and the settings
  repository's stub, which always read maximized and wrote nothing. A sync shows modify/delete for the two files: keep
  the deletion.
- Tests: `SavedWindowTest` (domain: reading the stored values, what each placement keeps, where it opens, the edges and
  the allowance, two screens and ties, a gone and a broken screen, 5,000 random layouts), `SavedWindowPreferencesTest`
  (data, on a node in memory: the keys and values, taking keys out, values that aren't numbers, other keys left alone),
  `WindowPlacementsTest` (app: the state Compose opens with, keeping only changes and reading once, the usable areas,
  and the composable with a frame that never opens: a drag kept once it stops, a quit right after a change, full screen,
  a window that shows late, nothing before it shows). 35 mutations were each caught by a named test, one (opening
  without fitting to the screens) once the model's own test checked it. Not covered by a kept test: `App.kt` passing the
  state and calling `KeepWindowPlacement`, which the dev runs checked.

**The toolbar (`ui/toolbar/Toolbar.kt`):** one 48 dp row on the frame's colours, in place of upstream's `Menu`: the
repository switcher, a divider, Fetch | Pull ⌄ | Push ⌄ as one group, Branch, Stash ⌄ | Pop as one group, then Actions,
Terminal and Settings at the right.
- `Toolbar` reads the tab's state, and `ToolbarRow` draws it from a `ToolbarState` and `ToolbarActions`, which its tests
  render. Controls are 32 dp, the icon left of a 13 sp medium label; the row and its controls grow by a line at a bigger
  text size. Groups, Branch and Actions are filled with `frame.control` and outlined with `frame.control.edge`; Terminal
  and Settings are icons in `frame.secondaryText`, filled on hover; a disabled part is at 45%. A group's label and its ⌄
  are separate clicks. The row has a line in `separators` along its bottom.
- Labels go as the window narrows (`toolbarLabelsFor`): Branch, Stash and Pop show theirs from 1,150 dp, Fetch, Pull and
  Push from 1,000 dp. Their icons and tooltips stay. Actions keeps its label.
- **Fetch** (fork-only, 2026-12-08): the remote group's first segment, the `cloud_download` icon, fetches every remote
  (`FetchAllBranchUseCase`), as "Fetch all" in Pull's menu did, which went. ⌘⇧U (Ctrl+Shift+U elsewhere,
  `KeybindingOption.FETCH`: Pull's key with Shift, as Pop is Stash's) and the Actions list's "Fetch all remotes" (while
  the repository has a remote) do the same. Option A of three, chosen with the user: one click on any branch, also one
  that no remote has yet, where Pull has nothing to pull and fails, as git does. B turned Pull into Fetch on such a
  branch, C left the toolbar as it was.
- **Toolbar labels** (fork-only, 2026-11-06, Settings → Appearance after the font rows, `AppConfig.ToolbarLabels`,
  `toolbar_labels`, on by default): off, no button has a label at any width (`toolbarLabelsFor`'s `showsLabels`,
  `ToolbarLabels.showsActionsLabel`), and Actions is its bolt and its shortcut, as it's the way into everything else.
  The switcher keeps its text, and every button its tooltip. `RepositoryOpenViewModel.toolbarLabels` gives the setting
  to `ToolbarRow`. Option A of two, chosen with the user (B made Actions an icon too). Tests: `ToolbarTest` (the
  labels, the shortcut, the clicks, the fit with them off), `ToolbarLabelsRowTest`, `ToolbarLabelsSettingTest`. 8
  mutations were each caught by a named test.
- **Actions** (`ActionsButton`): a button as Branch is, with the bolt, "Actions" and the shortcut after it
  (`KeybindingHint`, in `frame.secondaryText`). ⌘K (Ctrl+K elsewhere, `KeybindingOption.QUICK_ACTIONS`) opens the
  Actions list from the tab's keys. It was built as the mockup had it, a button that looked like a search field
  ("Actions…" with the key in a chip), which read as a box to type in; the user picked the button from renders of three
  (2026-11-05).
- `ToolbarTooltip` puts each `InstantTooltip` in a box of its own: its popup takes a place of no size in the layout
  around it, which the row's spacing gave a gap that moved the controls after it while the tooltip showed.
- `Menu.kt` keeps only upstream's `KeybindingHint` and `getParts`, which the toolbar, the pane toggles' tooltips and the
  Actions list use. `Menu`, `MenuButton` and `ExtendedMenuButton` went: an upstream sync that changes them conflicts
  there, so keep them out and port what changed.
- `getParts` throws for a key that its `when` has no name for, and Compose catches that in the composition and leaves
  the view out without a word: find's strip never showed on Linux and Windows, whose tooltips name F3, until 2026-11-14.
  A key that the UI names needs a name there. `KeyNamesTest` checks every system's keys (`keybindingsOf`) on any
  system, for the options in its list: add an option there when the UI starts naming its key.
- Tests: `ToolbarTest` (the labels at 1,440, 1,100 and 800 dp, nothing overlapping or past the edge, each button's
  action, Stash without changes and Fetch, Pull and Push without a remote, Fetch before Pull in one group, Pull's menu,
  a hovered button's tooltip moving nothing, Actions' label and shortcut at the same width at any width; PNGs in five
  styles at 1,440 and 900 dp), `FetchKeybindingTest`, `QuickActionsFetchTest`.

**The repository switcher (`ui/toolbar/RepositorySwitcher.kt`):** "orbit-api / main ⌄", in place of upstream's Open
button and the worktree picker. It shows the repository and the linked worktree
(`RepositoryTabViewModel.repositoryNames`, so not a renamed tab's name), "/", then what is checked out
(`switcherBranchLabel`: the worktree list's words, as "rebasing x", else the branch, else "detached at 0123456").
- Its popup lists the worktrees while there are more than one (see Worktree picker, under Sidebar and branch list), then
  "Open a repository…" (a folder picker) and the recent repositories, whose search field has the focus. Picking a
  repository replaces the tab's, as upstream's Open did. ⌘O (`KeybindingOption.OPEN_REPOSITORY`) opens it.
- The recent repositories leave out the tab's own (`RepositoryOpenViewModel.recentRepositoriesElsewhere`,
  `recentRepositoriesOtherThan` in `domain/worktrees/RepositoryPaths.kt`, 2026-11-09): the one whose git dir is the
  tab's, or for a linked worktree the git dir that the worktrees share, as real paths. Picking it opened it again in
  place.
- Tests: `RepositorySwitcherTest` (the label's rule, the list, switching, a missing folder, New worktree, a repository
  with one worktree, Open, a recent repository; PNGs of the open popup).

**Surfaces and headers:**
- Tonal and Quiet, and so every built-in style but Classic: the panels are mockup A's #F7F8F9 (dark #18191C), and the
  headers have the panels' colour (`ColorsScheme.styled`; in a style, `sharedColourOf` in `StyleDerivation.kt` gives
  them the panels' worked-out colour unless they're set by hand), with a line in `separators` under them. Tonal's dark
  navy headers went. The dark background stays #0F0F0F: on mockup A's #121315 the code's annotation colour held 4.47 : 1
  on the added lines. Classic keeps its filled headers.
- `Modifier.headerBackground()` (`theme/HeaderBackground.kt`) fills a header, and draws the line when the headers'
  colour is the panels'. The status pane's headers and the commit message's title, the log's header, the diff's header
  and its conflict bar, the followed-file placeholder, blame's and file history's headers, the selected commits' header,
  the comparison's headers, and the conflict resolver's headers and legend use it.
- The branches pane is on the panels' colour. Its section headers (`SideMenuHeader`) are a 14 dp chevron, the label in
  capitals at 11 sp, semibold, 0.06 em apart, in the secondary text colour, and the count at 11 sp; the sections' icons
  went. A selected row (`insetSelection`, `ui/components/InsetSelection.kt`) is rounded, 6 dp, 4 dp in from the pane's
  sides and 1 dp from the rows around it, whatever the row's depth. The log keeps its full-width rows, and its column
  lines show only on hover (see Columns, under Log).
- Tests: `StyleDerivationTest` (the headers are the panels' in every built-in style but Classic and for 2,000 random
  seed sets per look and side), `CommitMessageFieldTest` (the line in Tonal, none in Classic), `BuiltInStylesTest`.

## Sidebar and branch list

**Side panel** (`app/.../ui/SidePanel.kt`): a filter field plus one `LazyColumn` with a `LazyListScope` extension per
section: `localBranches`, `worktrees` (fork-only, `ui/WorktreesSection.kt`), `remotes`, `tags`, `stashes`,
`submodules`.

**Section state:** lives in `RepositoryOpenViewModel` as one `isExpandedX` flow plus one combined `xState` flow per
section. The state classes are in `viewmodels/sidepanel/SidePaneStates.kt`. `SidePanelChildViewModel` is unused.

**Rows:**
- `ui/components/SideMenuEntry.kt` (`SideMenuHeader`) and `SideMenuSubentry.kt` (icon, text, `additionalInfo` slot,
  `onDoubleClick`, and the fork-only `textContent` slot, which replaces the text and `additionalInfo`).
  `additionalInfo` must stay the last parameter: upstream's calls pass it as a trailing lambda, which would otherwise
  bind to the parameter after it, without a compile error.
- Fork-only (2026-11-05, see The window): `SideMenuHeader` is a 14 dp chevron, the label in capitals at 11 sp and the
  count, without the section's icon, and `SideMenuSubentry` highlights a selected row with `insetSelection`, rounded and
  inset from the pane's sides.
- Tooltips: `ui/components/tooltip/DelayedTooltip.kt` and `InstantTooltip.kt`. Fork-only (`TooltipLayers.kt`): a
  tooltip shows only in the topmost layer, and a press, left or right, hides an element's tooltip until the pointer
  leaves it. `MaterialDialog` is a `TooltipLayer`: a dialog takes the pointer only inside its box, so the rows beneath
  it showed their tooltips. Menus need nothing: they're focusable popups, which keep the pointer from what's beneath
  them (`TooltipLayersTest` checks both). A view that covers the content without a focusable popup should be a layer.
- Context menus: `ui/context_menu/*ContextMenu.kt`. `branchContextMenuItems` is shared with the log's `BranchChip`.

**Branches:**
- Model: `domain/models/Branch.kt` (`hash`, full ref `name`, `isLocal`, `trackingBranch`). No ahead/behind fields.
  - `trackingBranch` is `branch.<name>.remote` and `.merge`, which `refreshBranches` reads for each local branch
    (`GetTrackingBranchUseCase`, upstream's 4bc8b17d). Elsewhere it's null, Leaf's default (upstream has none). It's
    part of a branch's equality, so compare branches from different sources with `isSameBranch` or by name.
- Loaded by `GetBranchesGitAction` (`git.branchList()`) via `RefreshDataUseCase.refreshBranches`.
- A remote's branches (`RemoteInfo.branchesList`, fork-only `remoteInfosOf`, 2026-12-11) are those under
  `refs/remotes/<remote>/`, each given to the remote with the longest matching name, so a branch is never listed under
  two remotes. Upstream matched without the slash: `origin` also took `origin-fork`'s branches, the log had them twice,
  and its chips crashed Leaf with a key used twice (`RemotesWithSharedPrefixTest`).
- Double-clicking a local branch checks it out immediately. When another worktree uses it, it switches the tab to that
  worktree instead (fork-only, `RepositoryOpenViewModel.checkoutBranch`), from the side panel and from the log's
  chips: `BranchWorktreeUsers.worktreeToSwitchTo`, which leaves out a worktree whose folder is missing
  (`Worktree.canSwitchTo`). Then, or when the worktree list is stale, the checkout guard refuses, and its
  `ErrorDialog` has a "Switch to worktree" button while the worktree's folder exists. That also covers double-clicking
  `origin/x` while another worktree has `x`.
- Double-clicking a remote branch (fork-only, `RepositoryOpenViewModel.checkoutRemoteBranch`) checks out the local
  branch with its name, or creates one that tracks it. `GetRemoteBranchCheckoutGitAction` compares the two first: a
  local branch that is behind with no commits of its own gets `FastForwardOnCheckoutDialog` (through
  `fastForwardOffers` and `Screen.FastForwardOnCheckout`), any other is checked out as it is.
  `CheckoutRemoteBranchGitAction` moves a branch that isn't checked out with a `RefUpdate` before the checkout, and
  the current branch with `merge --ff-only`.
- **Checkout guard (fork-only):** JGit checks out a branch that another worktree has, unlike git. So
  `CheckoutBranchGitAction`, and for an existing local branch `CheckoutRemoteBranchGitAction` (before its fast-forward)
  and `GetRemoteBranchCheckoutGitAction` (so nothing is offered), call `refuseIfUsedByOtherWorktree`. It raises
  `CheckoutBranchError.BranchUsedByWorktree` with the branch, the worktree's folder and a `WorktreeBranchUse`.
  - `findOtherWorktreeUsing` (`data/git/worktrees/BranchWorktrees.kt`) reads the worktrees' git dirs as git's
    `die_if_checked_out` does: the main one unless the repository is bare, then `<common git dir>/worktrees/*`. A
    worktree uses a branch when its `HEAD` file points to it, or when HEAD is detached while it rebases the branch
    (`rebase-merge` or `rebase-apply` `head-name`) or bisects from it (`BISECT_START`). A deleted folder still counts.
  - The branch that the tab's worktree has checked out is never refused, as in git.
  - It doesn't see worktrees whose refs are in a reftable: their `HEAD` file is a stub, and JGit 7.7 reads every
    linked worktree's HEAD from the shared reftable (the main worktree's branch).
- **Delete and rename guard (fork-only):** JGit deletes and renames a branch that another worktree has checked out,
  which leaves that worktree on a branch that doesn't exist.
  - `DeleteBranchGitAction` calls `refuseDeletingIfUsedByWorktree` before its merge check, so force doesn't get past
    it, as with git's `-D`. It raises `DeleteBranchError.BranchUsedByWorktree` when any worktree uses the branch, the
    tab's own included (`worktreesUsing`, which `findOtherWorktreeUsing` filters).
  - `RenameBranchGitAction` refuses while a worktree, the tab's own included, rebases the branch or bisects from it
    (`RenameBranchError`). After JGit's rename, it points the HEAD of every other worktree that had the branch to the
    new name (`RefUpdate.link` on that worktree's git dir), as git's `branch -m` does. That writes no reflog entry:
    JGit 7.7 would write it to the main worktree's `logs/HEAD` (`architecture-notes.md` §6). A HEAD it can't move is
    reported as `WorktreeHeadNotMoved`, with the branch renamed, as git leaves it.
  - `RenameBranchDialog` shows errors under the field, and disables Rename branch after a `RenameBranchError`.
  - The batch delete (below) applies the same rule to each branch (`worktreesUsing`, which sees a worktree that rebases
    the branch or bisects from it, and a missing folder), but doesn't go through `DeleteBranchGitAction`.
- **Deleting several branches (fork-only, upstream issue 116, 2026-10-22):** Cmd or Ctrl-click, and Shift-click, select
  local branches in the side panel; "Delete N branches" in the menu of a selected branch opens `DeleteBranchesDialog`,
  and "Delete merged branches…" opens it with every merged branch checked: in the Local branches header's own ⋯ menu
  (`LocalBranchesMenuButton`, as the Worktrees header has one) and on a right-click of that header
  (`localBranchesContextMenu`), since 2026-10-23; it was in the sort button's menu, which is about how branches are
  listed (moved at the user's request, option A of three). Chosen from
  mockups with the user: option A of two (one list, a status line per branch; the other grouped them in three).
  A remote's branches came on 2026-10-23 (below, A remote's branches), as deleting one is a push that affects everyone.
  - **Selection** (`domain/branches/BranchSelection.kt`, pure; `repositoryopen/BranchSelectionController.kt`): a set of
    full names plus an anchor, in `RepositoryOpenViewModel.branchSelection`. An empty set means no multi-selection, and
    the branch that the log has selected is the one highlighted, as before.
    - A plain click (`BranchClick.Plain`) empties the set and selects the branch's commit in the log, as it always did.
      Cmd on macOS or Ctrl elsewhere toggles a branch (`Toggle`), Shift takes the branches between the anchor and the
      click (`Range`, Shift wins over Ctrl). The first modifier click starts from the branch that the log has selected,
      so "click a, Ctrl-click b" is two. A modifier click doesn't select in the log. Ctrl-click is a right-click on
      macOS, which opens the menu.
    - A range covers the branches the list shows (`branchesState.rows`): a collapsed folder's branches and the ones the
      search hides aren't in it. Without an anchor in the list it takes only the branch clicked. A folder row's menu has
      "Select its N branches" (the branches the search shows with that prefix, `branchesInFolder`), which adds them. The
      current branch kept on top is outside its folder, so the count doesn't have it and it isn't selected with it.
    - It survives clicks in the log and in the other sections (the user may look at commits to decide), and releasing
      the key. It ends with Esc (`CloseableView.BRANCH_SELECTION`, added while the set isn't empty), a plain click on a
      branch, the chip's ✕ and "Clear selection". A refresh drops the branches that no longer exist (`pruned`), and
      keeps the others whatever their tips did.
    - The Local branches header shows a "4 selected ✕" chip (`BranchSelectionChip`) while two or more are selected.
      The rows use the selection fill, and say `selected` in their semantics (`SideMenuSubentry`).
    - The key is read when the click happens (`LocalWindowInfo.keyboardModifiers`, in `Branch`), not when the row was
      composed. A double-click checks the branch out only with no modifier held.
    - The menu on a selected branch of two or more is "Delete N branches" and "Clear selection"
      (`selectedBranchesContextMenuItems`) in place of the branch's own items. On a branch that isn't selected it is the
      branch's usual menu, with the selection untouched, as the status lists do. The request is built from the tab's
      whole branch list (`BranchSelectionController.deletionRequest`), not the search's, so a selected branch that a
      search hides is still in the dialog.
  - **What the dialog reads** (`GetBranchDeletionPlanUseCase` → `GetBranchDeletionInfoGitAction`, a query, no refresh):
    for each branch its tip as it is now, the worktree that uses it (`worktreeHeads().useOf`, read once; the tab's own
    is `isHere`), how it got into the base, and `commitsOnlyHere`.
    - **Merged into the base:** by ancestry with JGit in this process (`RevWalk.isMergedInto`), else by changes with
      `git merge-tree --write-tree` (`mergeChangesNothing`, 4 at a time), so a squash-merged branch counts. The base is
      `WorktreeBaseBranch.effective`, the same as the worktrees'. A branch of commits that change nothing counts as
      merged by changes, as in "Clean up merged worktrees".
    - **`commitsOnlyHere`** is counted against the refs outside the deletable branches (`countCommitsOnlyOn(name,
      alsoIgnoring)`), so two selected branches at one commit don't both look safe, and a branch below another selected
      one counts its commits. Branches that a worktree uses stay, so they count as refs. A branch merged by ancestry
      skips the walk.
    - **The kinds** (`BranchDeletionPlan.kindOf`): `Refused`, `Merged` (by commits, or by changes with the commits that go
      on no branch), `OnOtherRefs` (not merged, every commit on another branch or tag), `Unmerged`. The first three
      lose nothing, so they are checked at first (`checkedAtFirst`); Unmerged isn't. When the base's own branch can be
      deleted too, nothing counts as merged into it (`baseIsSelected`); a base that a worktree uses, the current branch
      included, stays, and what is merged into it is still merged. Without a base nothing is merged.
    - **Delete merged branches** (`BranchesDeletionRequest.mergedOnly`): the request has every local branch, the use
      case leaves out the base's local branch (`mergeTarget`), and the dialog lists the merged ones, with those a
      worktree uses dimmed, so the user sees why they stay.
  - **The delete** (`DeleteBranchesGitAction`, `DeleteBranchesUseCase`, one call, one refresh, no processing screen or
    toast): each branch in turn, never stopping the rest. Refused: a worktree that uses it (`UsedByWorktree`), gone
    (`NoLongerExists`), moved since the dialog read it (`Moved`, with the commit it is at now), or git's refusal
    (`Failed`). The delete is a forced `RefUpdate` with the expected old value (`setExpectedOldObjectId`), as JGit's
    `DeleteBranchCommand` does the ref (it also removes the reflog), so a branch that moves between the check and the
    delete gets `LOCK_FAILURE` and is re-read: never a different commit. The `branch.<name>` config sections of the ones
    that went are removed once (`removeSection`, as the command does), and the result is only an error when the
    repository couldn't be opened.
  - **The dialog** (`DeleteBranchesViewModel`, `DeleteBranchesDialogContent`): a checkbox, the name and one line per
    branch (green when merged, amber when commits would be on no branch, dimmed for a refused one), ending with the tip's
    short hash. "Check: all, safe, none". After Delete it stays and shows the result: the deleted ones with `was <hash>`
    and a hint that `git branch <name> <commit>` brings one back, the ones left with why, and "Copy list" (name and whole
    hash per line). Leaving is refused while it deletes, as that would stop it between two branches. A toast would be
    gone before it was read.
  - Tests: `BranchSelectionTest` and `BranchDeletionPlanTest` (domain), `DeleteBranchesGitActionTest` and
    `GetBranchDeletionInfoGitActionTest` (data: merged, unmerged, squash-merged, pushed, used by a linked worktree,
    rebasing and bisecting, the current branch, deleted or moved meanwhile, names with `/`, `#`, `@`, `+`, `%`, `'`,
    accents and a leading `-`, packed refs, 150 branches, the config and reflog against `git branch -D`),
    `DeletingBranchesTest` (a `TestTab`), `DeleteBranchesDialogTest` and `BranchSelectionRowsTest` (app, offscreen, with
    PNGs of every state in both themes when `LEAF_RENDER_DIR` is set).
  - **A remote's branches (2026-10-23):** the same selection, menu and dialog in the Remotes section, deleting on the
    server. Planned with the user from a mockup, as recommended: no typed confirmation (the lease, unmerged ones
    unchecked, the red button that names the remote and the count, and the result's hashes are the safety), no "remove
    only my remote-tracking copies" (the next fetch brings them back, and Fetch prunes the ones the server lost), "Delete
    merged branches on origin…" in the remote row's menu, names that look long-lived start unchecked, and one remote per
    selection. No "Fetch now" in the dialog, only when it was last fetched.
    - **Selection groups** (`selectionGroupOf`, `remoteOfSelectionGroup`): a selection holds the local branches or one
      remote's (`refs/remotes/origin/`). A toggle, a range or a folder in another group starts over, and the log's
      branch counts only when it's of the clicked group. Remote rows highlight like local ones (upstream never
      highlighted them), take the same keys (`rememberClickNow`, shared with `Branch`), and their folders have "Select
      its N branches". The Remotes header shows the chip while one remote's are selected, the Local header for local
      ones. The controller gets every remote's branches (`remoteBranches`) for the request and the refresh's `pruned`.
    - **What the dialog reads** (`GetRemoteBranchDeletionInfoGitAction`, from the remote-tracking branches as last fetched;
      the server is asked nothing): merged means merged into the remote's default branch, the target of
      `refs/remotes/<remote>/HEAD`, with the same ancestry and `merge-tree` check (`GitCli.mergedIntoBase`, now shared
      with the local action). Without that `HEAD`, into the worktrees' base, and the remote's branch of the base's name
      stands for its default branch. Refused: the remote's `HEAD` (`BranchKept.RemoteHead`) and its default branch
      (`RemoteDefaultBranch`, `isNamedByRemote` false for the base's copy), which servers refuse to delete anyway. Each
      branch also has who made its tip and when (`TipCommit`), the remote its URL (redacted) and when it was last
      fetched (`lastFetchedMillis`: `FETCH_HEAD`'s time when it names the remote's URL as git writes it there,
      `fetchHeadUrl`: without the user, trailing slashes and `.git`; Leaf fetches one remote at a time, so a later fetch
      of another hides it). "Delete merged branches on origin…" leaves out the HEAD and default branch, and doesn't
      count the commits of the branches it won't show (`onlyMerged`): each count walks every ref, which takes long on a
      remote with thousands of branches.
    - **Checked at first** (`BranchDeletionPlan.isCheckedAtFirst`, also "Check: safe"): only merged branches. One whose
      commits are on other branches (`OnOtherRefs`) starts unchecked, as those may be the user's own local branch while
      the server's copy has a pull request open, and checking it brings up the warning. Names that look long-lived
      (`looksLongLived`: `main`, `develop`, `staging`, `production`, `release/…`, `hotfix/…` and similar) start
      unchecked even when merged, with "looks long-lived" in their line. Both can still be checked. Local branches keep
      the old rule.
    - **The delete** (`DeleteRemoteBranchesGitAction`): `git push --porcelain --progress
      --force-with-lease=<branch>:<tip>… <remote> --delete <branch>…` through `GitCliRemoteCommand` (Leaf's credential
      dialogs, the user's ssh and helpers), 100 branches and 24,000 characters a push at most (Windows' command line),
      each branch by its name on the server as the remote's fetch refspec maps it. Probed with git 2.54: the lease
      refuses a branch whose commit on the server isn't the one shown, also when it's gone (`stale info`, which is
      `ChangedOnRemote`); `-` lines are deleted; `[remote rejected] (<reason>)` is `RefusedByRemote` (an `update` hook
      refuses one branch, a `pre-receive` hook all of a push's, the server's default branch is "deletion of the current
      branch prohibited"); the exit code is 1 whenever one failed. A remote-tracking branch that moved or went since the
      dialog read it stays before git runs (`Moved`, `NoLongerExists`). git's `remote:` lines are kept
      (`BranchesDeletion.remoteMessage`). A remote with several push URLs reports each branch once for each, and a
      branch counts as deleted only when every one deleted it. A push that doesn't reach the server is an error when
      nothing was deleted yet (the dialog shows it, and the list stays), else the branches left say why.
      Remote-tracking branches that git leaves (a single-branch clone's) are removed with the expected old value; a
      failure there is logged, and the result still says what the server deleted. Without a usable git, the dialog says
      so (`RemoteBranchesNeedGitError`) and nothing can be deleted: the entries still show, so that the reason is found.
    - **The dialog** (`DeleteBranchesDialogContent` with `request.remote`): "Delete branches on origin", the URL and "Last
      fetched 4 min ago" under the subtitle (`formatTimeAgo`), the tip's author and age in each line, the lease's
      sentence under the list, and while an unmerged branch is checked that a server can close its open pull requests.
      The main button is the style's destructive one (`IconBasedDialog`'s new `primaryActionColors`) and says "Delete 3
      on origin". While git runs, Cancel is Stop (`stopDeleting` cancels the job, which kills git), and after a stop the
      dialog says some may already be gone, and only closes. The result says where (`Deleted 2 of 3 on origin`), how to
      push one back, and what the server said.
    - Tests: `RemoteBranchSelectionTest` and `RemoteBranchDeletionPlanTest` (domain), `GetRemoteBranchDeletionInfoGitActionTest`
      and `DeleteRemoteBranchesGitActionTest` (data: a bare repository on disk with `update` and `pre-receive` hooks; a
      push from another clone, a delete on the server, a fetch meanwhile, the default branch, two push URLs, a
      single-branch clone, a mapped refspec, unusual names, 150 branches in two pushes, an unreachable remote, git off,
      Cancel with a hook that sleeps), `DeletingRemoteBranchesTest` (a `TestTab`), the remote cases of `DeleteBranchesDialogTest` and
      `DeleteBranchesStateTest`, and `RemoteBranchSelectionRowsTest`. 46 mutations were each caught by a named test,
      but one: a filter in the use case that couldn't change anything, which went.
  - **Their copies on origin (2026-10-23, follow-up, option 2a of three):** a local branch's copy is its upstream
    (`BranchDeletionInfo.upstream`: `branch.<name>.remote` and `.merge` through the fetch refspec, while that
    remote-tracking branch exists; JGit gives a local upstream none). `GetBranchDeletionPlanUseCase` reads the copies of
    a local plan with the remote action (`onlyMerged`, so unmerged ones' commits aren't counted), one call per remote,
    into `BranchDeletionPlan.copies` (`copiesFor`). A copy `goes` with its branch unless it's the remote's `HEAD` or
    default branch, which servers refuse; one that isn't merged into the remote's default branch, or whose name looks
    long-lived, is `isRisky`, and the dialog marks it in amber rather than keeping it (decided with the user,
    2026-10-23: Leaf points out the risk, and protecting a branch is the server's job; the first version kept them). A
    remote that can't be read, git off included, has no copies, and the local branches are offered as before.
    - The dialog offers "Also delete their copies on origin (N)" while a branch that can be deleted has a copy that goes
      (`offersCopies`), off each time it opens (`DeleteBranchesState.deletesCopies`). On, each row adds its copy's line
      ("goes too", in amber "goes too: not merged, a server can close its pull requests" or "goes too: its name looks
      long-lived", or "stays: the default branch on origin"), the button is red and says "Delete 3, and 1 on origin",
      and the lease note shows.
    - `DeleteBranchesUseCase.withCopies` deletes the local branches, hands their result to the dialog (`onLocalDeleted`,
      kept for a Stop), then the copies of the ones deleted, one push per remote with the lease. A remote's failure is
      `BranchesDeletion.copyErrors`; each copy's outcome is in `copies`, by local branch. The result adds a line per
      copy and the push command to bring one back.
    - The single Delete branch dialog (`DeleteRefDialogContent`) offers "Also delete origin/x on origin" for a copy that
      goes, unchecked, with the amber reason under it for a risky one; the button then says "Delete here and on origin",
      red. Once the branch is deleted, the copy goes through `DeleteRemoteBranchUseCase`, a task with the lease, whose
      refusal asks whether to delete it anyway.
  - **Delete anyway (2026-10-23, at the user's request):** a branch or copy that the lease kept says the commit the
    server has now (`BranchKept.ChangedOnRemote(now)`: after the push, `DeleteRemoteBranchesGitAction` asks the server
    once about those, through `serverTips`; one already gone counts as deleted and loses its remote-tracking branch;
    with several push URLs it stays as git reported it, as `ls-remote` would ask only one). The result then has "Delete
    it anyway" ("Delete the 3 anyway"), which deletes them with that commit as the lease (`BranchToDelete.serverTip`,
    the lease's `leaseTip`, while `tip` stays the remote-tracking branch's commit for the check before git runs and for
    removing it after), and their new outcomes take the old ones' place (`withOutcomes`, `changedOnRemote`,
    `changedCopies`, `DeleteBranchesViewModel.deleteAnyway`). Stop and the check after it work as for a first delete.
  - **Stop waiting (2026-10-23, follow-up, option 1 of three):** stopping kills git, not the server: a server that has
    the push's commands goes on (probed with git 2.54 and `git daemon`: the branches were deleted, the remote-tracking
    branches stayed, and the file watcher saw nothing). git sends them within a second of connecting, so a "Stop" would
    promise what it can't do (the user's finding). While git deletes on a server (`deletingOn`), the dialog has no
    button at first; after `STOP_WAITING_AFTER` (10 s, `canStopWaiting`, from a collector of `deletingOn` in the view
    model) it offers "Stop waiting", which frees it from a slow or hung connection (git has no time limit) and stops the
    pushes not yet started. Esc does the same then, and nothing before. After it, the dialog asks the server right away
    (`isChecking`, "Stop checking"; `DeleteBranchesUseCase.afterStop` → `CheckRemoteBranchesGitAction`, one
    `git ls-remote`, refreshing even when it fails): gone counts as deleted and loses its remote-tracking branch while
    that still points to the commit, still at the commit is `BranchKept.StillOnRemote`, at another `ChangedOnRemote`.
    The result says "Stopped waiting: origin deleted 2 of 3" (`BranchesDeletion.wasStopped`), and a branch still there
    "Still on origin.", which doesn't say that the stop saved it. For copies, the local result stays and the copies are
    checked the same way. A first check that fails or is stopped says "some may already be gone". Never between two
    local branches: `deletingOn` is set only while git runs on a server.
    - **Asked again:** the first check can come while the server still runs its hook, and says "still on origin" for
      branches that it deletes a moment later (the real-graph harness, with a server that took 25 s: 60 ms after Stop
      waiting all three were there, 15 s later all three were gone). So the result shows at once, and while the server
      still has some (`hasStillOnRemote`), the dialog asks again every 2 s, 15 times at most (`isRechecking`, "Asking
      origin again, in case it's still deleting…", Stop checking), and the rows follow. A later check that fails leaves
      the last answer.
    - A test of a stop needs a server outside git's process tree: with a local remote, killing git kills
      `receive-pack` too, so nothing is deleted. `CheckRemoteBranchesGitActionTest` runs `git daemon`.
  - **Without git (2026-10-23, follow-up):** no JGit fallback (JGit has no SSH in Leaf, so it would only help on HTTPS
    with the setting off). The dialog's primary button fixes the cause instead: "Turn it on" writes
    `AppConfig.RemoteOperationsWithGit` and reads the list again; "Open Settings" when git isn't found replaces the
    dialog with Settings. Without the askpass helper there's nothing to offer.
  - Tests: `BranchCopiesTest` (domain), `CheckRemoteBranchesGitActionTest` (data: a real Stop over `git daemon`, where
    the server deleted after git was gone; moved, gone, more than 20 branches, a mapped refspec, an unreachable server,
    git off), `DeletingBranchesWithCopiesTest` (a `TestTab`: the copies read as origin's dialog would, deleted with the
    local branches, the lease, a local branch that stays, an unreachable server), the upstreams in
    `GetBranchDeletionInfoGitActionTest`, the lease in `GitCliPushBranchGitActionTest` and
    `DeleteRemoteBranchGitActionTest`, and in the app `DeleteBranchesDialogTest`, `DeleteBranchesStateTest` and
    `DeleteRefDialogTest`, `ErrorDialogDeleteAnywayTest` and `LocalBranchesMenuTest`. The view models have no kept test,
    as they need the Dagger graph: they ran through it in a
    temporary harness against the `git daemon` demo (25 checks, the Stop's race included). 33 mutations: 32 caught by a
    named test; the survivor is the early return in `removeTrackingBranches`, as the update's expected old value refuses
    a moved ref too.
- **Worktree badges and menus (fork-only, `ui/BranchWorktreeBadge.kt`):** a local branch that another worktree uses
  gets a folder icon, plus the worktree's folder name unless it repeats the branch's last part, or the branch is
  `worktree-<name>` (`nameNextTo`), as agents' folders do. Its tooltip says how the worktree uses the branch and what
  that rules out.
  - Local branch rows lay out their text with `BranchNameWithWorktree`, through `SideMenuSubentry`'s `textContent`.
    The branch name comes first, and ends in "…" when it doesn't fit next to the icon. The worktree's name gets what's
    left, and is left out below about five characters (`MIN_WORKTREE_NAME_WIDTH`, `worktreeNameWidth`).
  - `RepositoryOpenViewModel.branchWorktrees` (`BranchWorktreesState`) holds `WorktreeList.usersByBranch()`. The side
    panel passes it to its branch rows, and `Log` provides it to its branch chips as `LocalBranchWorktrees`, which
    keeps it out of the upstream composables in between.
  - `branchContextMenuItems` takes the branch's `BranchWorktreeUsers` and leaves out what the guards would refuse:
    Checkout while another worktree uses the branch, Delete while any does, Rename while any rebases it or bisects
    from it. The guards still decide, as the list may be stale. In place of Checkout it has "Switch to worktree"
    (`onSwitchToWorktree`), which the log's chips get as `LocalOnSwitchToWorktree`.
  - It also takes the base choice (`BranchWorktreesState.baseChoice`): "Compare worktrees to this branch" on any other
    branch, local or remote, and "Compare worktrees automatically" on the chosen one. The log's chips get the callback
    as `LocalOnChooseWorktreesBase`, next to `LocalBranchWorktrees`.

**Worktrees section (fork-only, `ui/WorktreesSection.kt`):** one two-line row per worktree, in git's order, built by
`worktreeRows` (`domain/worktrees/WorktreeRows.kt`) from `WorktreesState`.
- Line 1: the folder name (bold for the tab's worktree), a lock icon when locked, and the last commit's age, or
  "missing" for a prunable worktree, whose row is greyed out, or "idle 3w" (see Stale markers). The main worktree has
  the `source` icon.
- Line 2: the branch, or "rebasing x", "bisecting from x", "detached at abc1234"; a dot for uncommitted changes (the
  conflict color when there are conflicts); and `↑ahead ↓behind` versus the base branch, or "merged".
- The tooltip (`worktreeTooltip`) has the full path, the change counts, the comparison to the base and to the
  upstream, the lock reason, and for a prunable worktree git's reason and `git worktree prune`.
- A click selects the worktree's commit in the log (its branch when it's on one), and scrolls the log to it. A
  double-click switches the tab to the worktree (see Identity and persistence), as does "Switch to worktree" in its menu
  (`worktreeContextMenuItems`), followed by a "Go to tab “…”" for each tab that shows it and "Open in new tab". The menu
  starts with "Review changes" for a worktree on a branch other than the base (see Reviewing a worktree), then
  "Squash-merge into main…" and "Merge into main…" (see Merging a worktree into the base), and "Rebase onto main…" (see
  Rebasing a worktree onto the base). Switching, going to a tab and opening in a new tab aren't offered for the tab's
  own worktree, a prunable one or a bare repository's (`Worktree.canSwitchTo`).
- A linked worktree's menu then has, between separators, Lock… or Unlock, Remove…, Discard…, "Clean up merged
  worktrees…" when its work is in the base and something can be removed (see Cleaning up merged worktrees), and "Prune
  missing worktrees…" when its folder is missing (see Worktree actions). `WorktreeActions` carries their callbacks from
  `SidePanel`, and the header's "+" (shown on hover, as in Remotes), which creates a worktree. Every menu ends with
  "Copy path".
- The side panel's filter matches the folder name, the path, the branches and the origin's tag. When git can't list
  the worktrees, one line says so, with the error in its tooltip.
- The row's two lines are `WorktreeRowLines`, which the toolbar's switcher shows too.
- The header's button (`WorktreesMenuButton`, the sort button's `SortMenuButton` with the `more_horiz` icon, ⋯) is the
  section's menu. It's muted while the base is automatic, and shows the chosen branch's name otherwise. Its menu shows
  what Automatic picks, the chosen branch (with "Not found" when it's missing), a note pointing to the branch menus,
  and "Clean up merged worktrees…" with how many can go, while any can (`WorktreesState.cleanupCount`).

**Worktree picker (fork-only, `ui/WorktreePicker.kt`):** the toolbar's switcher lists the worktrees while the repository
has more than one (`worktreePickerRows`, `RepositoryOpenViewModel.worktreePickerState`, see The window). Its rows
(`WorktreePickerRow`) have the side panel's two lines and tooltip, the tab's one checked; a click switches the tab and
closes the popup, and a worktree the tab can't switch to is greyed out. The last row, "New worktree…"
(`NewWorktreeRow`), opens the new worktree dialog. Until 2026-11-05 the picker was a button of its own, right of Open,
with its own list and keys.

**Origin labels (fork-only, Phase 4.1, `docs/fork/agent-awareness.md`):** a linked worktree that an agent's tool made
gets a small tag after its folder name (`AgentTag`: `Claude`, `Codex`, `Cursor`, …), in the side panel and the switcher,
and on its branch's badge in place of a worktree name that repeats the branch.
- `WorktreeList.withOrigins` (`domain/worktrees/WorktreeOrigins.kt`) sets `WorktreeInfo.origin`: the user's rules
  first (Settings → Worktrees → "Worktree labels", `AppConfig.WorktreeLabels`, `worktree_labels` in `user_prefs.json`,
  `WorktreeLabelsSetting`), then the marker in the worktree's git dir (`Worktree.agentMarker`:
  `claude-desktop-worktree`, `CLAUDE_BASE`, `codex-thread.json`, which `GetWorktreesGitAction` reads), then
  `BUILT_IN_WORKTREE_RULES`. The main worktree gets none. `RepositoryOpenViewModel` applies it to the tab's list on
  `Dispatchers.IO`, so a rule applies as soon as it's typed.
- `folderPatternRegex`: `*`, `?`, `**`, `~/`, `<repo>`, `<repo-name>`. A pattern that starts with `**` matches
  anywhere, one without a start is in the repository, case is ignored, and paths match as git gives them or as real
  paths.
- Claude Code locks the worktree of a running session with `claude session <name> (pid <n> start <time>)`, and keeps
  the lock of a `-p` run after it ends. `agentSessionLock` (`data/.../worktrees/AgentWorktrees.kt`) checks the pid and
  its start time, as Claude Code does, into `Worktree.agentLock`. The tooltip and the Remove dialog then say whether
  the session still runs, in place of the raw reason.
- The filter matches the tag. The tooltip says who made the worktree and how Leaf knows.

**Stale markers (fork-only, Phase 4.3a, `docs/fork/agent-awareness.md`):** a linked worktree whose work is in the base
shows "merged", in the added-file green, in place of `↑ ↓`. One in which nothing changed for some days shows "idle 3w",
in amber, in place of its commit's age (darker on a light background, where the conflict color is hard to read as
text). The tooltip says how the work got there ("Its changes are in main (squash-merged)") and for how many days
nothing changed.
- **Which worktrees:** "merged" only for a linked worktree on a branch other than the base and the base's local branch
  (`branchToMarkMerged`, `domain/worktrees/StaleWorktrees.kt`). Detached, rebasing and bisecting worktrees get none.
  "idle" for linked worktrees whose folder exists.
- **Merged** (`GetMergedIntoBaseGitAction`, `WorktreeInfo.merged`):
  - With commits that the base doesn't have: when `git merge-tree --write-tree` gives the base's tree
    (`mergeChangesNothing`, shared with `GetBranchMergedGitAction`), as after a squash merge (`MergedIntoBase.CHANGES`).
    The answer is kept per (base commit, branch commit) for the tab, so merge-tree runs once per pair, not on every
    refresh.
  - Without (`COMMITS`): only when the branch had work of its own that it still has. A fresh worktree is in the base by
    ancestry too. "Rebase onto main" and an agent's `git merge main` move a fresh branch to the base's commits, so
    having moved isn't enough either.
  - Work of its own comes from the branch's reflog (`commitsOfItsOwn`): a commit made on it (`commit…`, `cherry-pick`,
    `revert`, `am`), or a rebase that kept commits on top of the commit it rebased onto. One such commit must be in the
    branch, as a reset or a rebase leaves the older ones behind. Each check walks back to where the commit and the
    branch meet, kept per (commit, branch commit), 50 commits at most.
  - Without a reflog: Claude Code's `CLAUDE_BASE` (`Worktree.startCommit`), when the branch moved from it.
- **Idle** (`WorktreeInfo.idleSince`): 3.1's last change (`GetWorktreeActivityGitAction`), read against a week ago
  (`WorktreesUntouchedDays.MIN_DAYS`). With `notBefore`, a git dir whose `index`, `HEAD` or `logs/HEAD` changed since
  is enough, and `git status` runs only for the others.
  - `RepositoryOpenViewModel` applies the setting (`withIdle`), so a change in Settings shows at once. The setting is
    Settings → Worktrees → "Mark worktrees untouched for": never, 7, 14 (the default), 30 or 90 days
    (`AppConfig.WorktreesUntouchedDays`, `worktrees_untouched_days`). Fewer days in the settings file count as 7.

**Cleaning up merged worktrees (fork-only, Phase 4.3b, `CleanUpWorktreesDialog`, `WorktreeCleanupSteps.kt`):** "Clean up
merged worktrees…" removes, in one task, the linked worktrees whose work is in the base and the ones whose folder is
missing, and their branches. It's in the header's menu, in a merged row's menu after Discard, and in the Actions list,
while any can be removed (`WorktreeList.cleanupCount`: merged or missing, not in use by an agent's running session).
Untouched worktrees that aren't merged aren't offered: removing them loses commits.
- `GetWorktreeCleanupUseCase` reads the worktrees again when the dialog opens (`GetWorktreesInfoUseCase`, so
  "merged" is 4.3a's), and the last change of each one offered (`RECENT_CHANGE_MS`, 5 minutes, which the other
  worktree dialogs' notice shares). The view model adds the tags (`withOrigins`).
- `WorktreeCleanup.candidates` lists them (`CleanupCandidate`), checked first, then the ones to look at, then the ones
  in use, each in git's order. Checked when the dialog opens (`isCheckedAtFirst`): no changes, no change in the last 5
  minutes, and no lock but an agent's session that has ended (`claude -p` keeps its lock after it ends). Changes and
  other locks are unchecked, with what checking does in amber ("3 uncommitted changes. Checking it deletes them"). A
  worktree locked by a running session has no checkbox.
- The list and the commands scroll past 300 and 160 dp (`WorktreeCommands`' `maxHeight`), each with a scrollbar inside
  its right edge, the two in line (`ScrollingBox` in `WorktreeDialogParts.kt`, a layout of its own: Leaf's
  `ScrollableColumn` fills the height it's given, and Compose's scrollbar throws when the dialog asks its intrinsic
  size).
- **Steps** (`cleanupSteps`), from the main worktree, per worktree: `git worktree unlock` when locked,
  `git worktree remove` (`--force` when it had changes, or they couldn't be read), then `git branch -D` with "Also
  delete their branches" (on by default). `SwitchTab` to the main worktree first when the tab shows one that goes.
  - A missing worktree gets its own `git worktree remove`, which git 2.54 allows, rather than `git worktree prune`,
    which would also remove the missing ones left unchecked. git refuses `branch -D` for a branch that a missing
    worktree still has, so the branch goes after its worktree.
  - Only a branch whose work is in the base is deleted (`CleanupCandidate.branch`): a missing worktree's branch with
    commits of its own stays, and its row says so.
  - A worktree that was clean when the dialog read it gets no `--force`, so git refuses it, and the steps stop, when
    an agent changed something since.

**Adding a section touches:** domain model and git action, `RepositoryDataRepository` and its in-memory
implementation, `RefreshDataUseCase` (a new `DataToRefresh`), `SidePaneStates.kt`, `RepositoryOpenViewModel`,
`SidePanel.kt`, a context menu file, `strings.xml`, and a drawable.

**Sorting and grouping (fork-only):**
- Pure logic in `domain/.../sorting/`: `naturalCompare`, `buildRefRows` (sort, keep HEAD on top, group by prefix into
  `RefRow.Folder`/`Item`), `buildFileRows` (flat or compacted folder tree into `FileRow`), `formatAge`, the reflog
  parser, and the settings models with their JSON codec.
- Section rows are built in `viewmodels/sidepanel/RefRowsBuilder.kt` from `RefRowsContext` (settings, `RefDates`,
  folder state). Section headers are `stickyHeader`s; the sort button and menu are in `ui/components/sort/`.
- Dates come from `GetRefDatesGitAction`, refreshed with branches, remotes or tags (`repositoryDataRepository.refDates`).
- Settings: `AppConfig.RefPanel` and `AppConfig.FilesChangedView`, as JSON in the DataStore file. Folder open/closed
  state is per repository in `<common git dir>/leaf`, section `sidePanel` (`RefFolderExpansionConfig`).
- Files changed, Staged and Unstaged render `FileRow`s with `ui/ChangedFilesList.kt` (`CommitChangesState.rows`,
  `StatusState.stagedRows`/`unstagedRows`) and share `AppConfig.FilesChangedView`. The old `show_changes_as_tree` key
  is only read, as that setting's default until it's saved. A renamed file's row (commit and review lists) has a
  `← old name` hint after its name (see Renames in file lists).
- **Fitting the split columns (fork-only, 2026-10-20):** a double-click on the separator in `SplitColumnsHeader` fits
  the file column to the longest name of the rows shown (`ChangedFilesList`): the 300 longest names are measured with
  `body2`, and `fittedSplitRatio` adds 4 dp and clamps to a drag's bounds (15 to 85%), so in a narrow pane a long name
  is still cut. A renamed row's hint is in the directory column and isn't measured. The result is saved as a drag's
  is. Test: `ChangedFilesListFitColumnTest`.
- `combineStatusState` builds the two panes' lists (`StatusLists`: entries, rows, searches, view settings) in a
  `combine` of their own. The commit message, selection and the rest join them afterwards, so a letter typed in the
  commit message no longer sorts and groups every changed file again (`StatusStateTest`).
- **Unstaged in groups (fork-only, upstream issue 345, 2026-11-03, `FileGroup`, `buildGroupedFileRows` and
  `CollapsedGroups` in `FileRows.kt`, `ui/FilesGroupHeader.kt`):** "Group untracked files" at the end of Unstaged's sort
  and view menu lists Unstaged's files under "Conflicts", "Changes" and "Untracked", each a header with a count. Option B
  of three, chosen with the user from a mockup: always grouped, grouped on request (off by default), or hiding untracked
  files, which a folded Untracked group does without losing the count.
  - **The setting** is `FilesViewState.groupUntracked` (in `AppConfig.FilesChangedView`'s JSON, global, off by default;
    a view saved before it reads as off). Only Unstaged's menu offers it (`FilesSortMenuButton`'s `offersGrouping`), as
    Staged has no untracked files. `isDefault` doesn't count it, so the other panes' buttons aren't lit by it; Unstaged's
    is while it's on.
  - **The groups** (`StatusEntry.fileGroup`): `CONFLICTING` is Conflicts, `ADDED` is Untracked (in Unstaged, a file git
    doesn't track; a staged new file edited again is `MODIFIED` there; one added with `git add -N` is in Changes, see
    Intent-to-add files), `MODIFIED` and `REMOVED` are Changes. In that
    order, each only while it has files (a search's matches). The list's sort and view apply inside each group.
  - **Rows:** `FileRow.Group` (key `group:<name>`) heads its rows. `FilesGroupHeader` draws it, and the Amend group's
    header too (`AmendedGroupHeader`): a band with a chevron, the name and a `CountPill`. A click folds or opens the group
    (`StatusAction.ToggleUnstagedGroup`). Pointing at it shows Stage, as on a folder row, which stages the files it stands
    for (`StageGroup`, `StatusState.unstagedEntriesShownIn`: its files, those of a folded group or folder included, or its
    search matches).
  - **The tree:** each group has its own tree, so a folder with a changed and a new file has a row in each.
    `FileRow.Folder.group` keeps their keys apart (`dir:<group>:<path>`) and goes with every folder action
    (`TreeDirectoryToggle`, `FolderRowAction`, `DirectoryAction`, through `ChangedFilesList`'s `onGroupFolderToggle` and
    the row): its Stage, Discard and Ignore act on that group's files only (`entriesShownUnder(path, entryType, group)`),
    staged as a list of entries rather than with `stageByDirectory`, which would take the other group's files too.
  - **What is folded** (`CollapsedGroups`, `unstagedCollapsedGroups` in `StatusViewModelExtender`): the groups by name and
    each group's folders, apart from the folders of the list without groups. As with folders, a search opens everything,
    what folds during it goes when it ends, and a worktree switch clears it.
  - **Across the groups, the list works as one:** Up and Down pass over the headers (`stepped`), and Left can't reach
    them, as a nested row meets its folder first. Shift-click takes the range in the order shown, across headers, without
    a folded group's files (`SelectEntry.diffEntries` are the rows' files). Stage all, "Stage selected" and Discard all
    act on both groups, as before (`bulkTarget`, `entriesShown`).
  - Tests: `GroupedFileRowsTest`, `SortSettingsCodecTest` (domain), `UnstagedGroupsStateTest` (the setting, a search,
    folding, Staged unchanged, what a group's Stage and a group's folder stand for), `UnstagedGroupsTest` (rendered at
    330 dp: the headers, the menu item in Unstaged only and its lit button, a header's click and Stage, the Shift range,
    Stage all, the keys, a folder in two groups and its menu; PNGs in two styles and both themes with `LEAF_RENDER_DIR`).
    14 mutations were each caught by a named test. The view model's part (folding, a folder of a group, a header's Stage, checked against git) ran through
    the Dagger graph in a temporary harness against the notes folder's `unstaged-groups-345-demo.sh`.
- **Status pane sections (fork-only):** two 8 dp handles resize Staged, Unstaged and the commit field.
  - `StatusSectionSizes` (`domain/models/`) holds Staged's share of the lists and the commit field's height. `fitTo`
    fits them to the pane: each list keeps 100 dp and the commit field 140 dp. The drag functions start from the
    fitted heights, so a drag never has to undo an overshoot.
  - **The commit message's title row (fork-only, upstream issue 344, 2026-10-20, `ui/status/CommitMessageField.kt`)** is a
    fixed extra on top of the commit field, so `commitFieldHeight` still counts what is under it (the message, its hint
    and the buttons): a saved height needs no migration and gives the same field. `fitTo` takes the title row
    (`STATUS_COMMIT_TITLE_HEIGHT`, 34 dp, the Staged and Unstaged headers') and the dividers off the pane first
    (`availableFor`), `StatusSectionHeights` has `commitTitle` and `commitSection` (the pane gives the section
    `heights.commitSection`), and both drag functions use the same maths. The lists give up 34 dp in total (17 each at the
    defaults), and the minimums are unchanged: 140 dp is now the message, a hint and the buttons, with room to spare, as
    the Amend row is gone. The sections and the dividers add up to the pane at any size (`StatusSectionSizesTest`, 5,000
    random panes, sizes and drags).
  - **What the row says** (`commitMessageHeader`, by the repository's state): "Commit message"; "Merge message" while
    merging; a muted "· read-only" after the title at a rebase stop that can't be amended, where the field shows the last
    message and can't be edited (it replaces the old label "Commit message (read-only)"); and, while Amend is on,
    "· amending last commit" in the `secondary` colour, which the Amend checkbox had when ticked. The button reads Amend
    then too. The row is laid out as `FilesChangedHeader`'s (a test compares the two), with the title keeping its room and
    the tag cut first in a narrow pane.
  - **Amend is a menu item.** A "⋯" (`HeaderMenuButton`, the Unstaged header's) at the end of the row has "Amend last
    commit", checked while on (`amendMenuItems`). It is the amend switch of the state: `onAmendChecked` outside an
    operation, `onAmendRebaseInteractiveChecked` at an amendable rebase stop (`isAmenableRebaseInteractive`, where Amend is
    on at first, so the tag shows). Nothing to amend during a merge, a cherry-pick, a revert or at the rebase's other
    stops: no Amend there (since 2026-10-21 the menu still shows where the field can be edited, for "Add co-author",
    see Co-authors; at a read-only stop it has none). The checkbox under the field is gone (`UncommittedChangesButtons`, `RebasingButtons`), and the button
    has the 8 dp above it that Merge's and the others have. It costs a click more than the checkbox did. Chosen with
    the user from three mockups (title row only, Amend in the row, Amend in a menu).
  - **Ending Amend (2026-11-20, `domain/commitmessage/AmendStart.kt`):** while Amend is on, "Don't amend" sits before
    the Amend button (`UncommittedChangesButtons`' `onDontAmend`, the neutral role, as wide as its label and as tall as
    the button; red in Classic, whose neutral role is). Option C of three, chosen with the user (A: an × on the title
    row's tag; B: the menu alone): Amend used to look impossible to cancel, as turning it off kept the last commit's
    message.
    - `StatusViewModelExtender.amend` does the filling, which `StatusPane`'s `onAmendChecked` did before, and keeps an
      `AmendStart`: the message that Amend loaded into the empty field (none when the field had text) and the branch and
      commit (`AmendHead`) it was turned on at. Off, the menu's switch or Don't amend, empties the field when it still
      has the loaded message (`fieldAfterEnd`), and keeps an edited one or a message that was there before, as
      IntelliJ does.
    - Another branch, or another commit on it, ends Amend the same way (`isEndedBy`, from `currentBranch`): a new or
      checked-out branch, a commit from a terminal, a reset. It went on before, and the next commit would have amended
      the new HEAD with the old commit's message. A worktree switch and Leaf's own commit end it without putting
      anything back (`stopAmending`), as the field changes anyway.
    - While Amend is on, the plain draft (`LEAF_COMMIT_DRAFT`) is what the field would say with Amend off
      (`draftFor`): the loaded message, untouched, used to stay as the draft after a restart, which turns Amend off.
    - Tests: `AmendStartTest` (domain), the button in `CommitFieldTest`. Not covered by a kept test: the view model's
      part, which ran through the Dagger graph in a temporary harness (on, off, an edit kept, a draft kept, a new branch
      and a commit from a terminal ending it, Leaf's own amend, "Amend this commit…", the draft file at each step). Two
      mutations (the commit alone ending Amend, the button shown without Amend) were each caught by a named test.
  - **The field** (`CommitMessageTextField`) is still Material's `TextField`, so undo, Cmd+Enter, the focus and the draft
    are as they were, but with no label: a hint "Write your commit message here" while it is empty, at 60% of the text
    colour (`COMMIT_MESSAGE_PLACEHOLDER_ALPHA`; the reporter asked for 30 to 50% transparency; contrast 4.1:1 on white,
    7.2:1 on the dark theme's field), none on a field that can't be edited. Leaf's typography has a color of its own, which
    neither a `TextField`'s placeholder color nor its `textColor` overrides, so the hint passes its color itself, and the
    message, also when it can't be edited, is drawn in `onBackground` (the scheme's disabled color never applied, as
    before; the "read-only" tag says it). The hint fades in over 83 ms when the field empties. The field has the lists'
    background and no underline until it has the focus.
  - Tests: `StatusSectionSizesTest`, `CommitMessageFieldTest` (the hint and typing, its colours in both themes and a style's
    own, the underline, the row against `FilesChangedHeader`, the tag's colours, a narrow row, `commitMessageHeader` for
    every state, the menu item) and `CommitFieldTest` (the title per state, the menu and what picking does, the layout).
    22 of 24 mutations were caught by a named test; the other two are an equivalent one (`textColor`, above) and
    `heights.commitSection` in `StatusPane`, which needs a tab and was checked in the real Dagger graph instead, on a
    repository with a linked worktree in each state (normal, merge, rebase at an edit stop and at conflicts,
    cherry-pick): the geometry against `fitTo`, typing into the field, the draft file, Amend through the menu and
    Cmd+Enter amending the commit. The scene doesn't draw a `Popup`, so an open menu is only in the semantics.
  - They are global: `StatusSectionsConfig` (app singleton) → `AppSettingsRepository.statusSectionSizes`, stored in the
    prefs node as `statusStagedShare` and `statusCommitFieldHeight`, like the pane widths. `StatusSections` keeps a
    local copy during a drag and sends `StatusAction.SectionSizesChanged` when it ends.
  - **Folding (fork-only, 2026-11-06, `ui/status/StatusSections.kt`, `ui/components/SectionFold.kt`):** a click on
    Staged's, Unstaged's or the commit message's header, but on its buttons, folds the section or opens it. Each header
    has a chevron at its start (`FoldChevron`, as the branches pane's sections) and says "Folded" or "Open" to screen
    readers (`foldsSection`). Mockup 2 of four, chosen with the user.
    - **What a folded section shows:** a list, its header with the file count (`CountPill`, on the open header too), and
      Stage all or Unstage all and the ⋯ menu, but no sort menu or search, which act on the rows (`FilesChangedHeader`'s
      `fold` and `count`). The commit message, its title row with the subject as git will commit it, muted after the
      title (`foldedSubject`), then what stops the button and the buttons (`CommitFieldPart.FOLDED`): no field, menu,
      count or larger-view button. It wins over the larger view's `FINISH`, whose centre pane keeps its own button
      back.
    - **Layout (`StatusSections`):** the open sections share the pane, and a folded one is as tall as its header (and
      its buttons). Two open lists split their room as saved; one open list takes all of it; with both lists folded,
      an open commit message takes what their headers leave; with everything folded, the headers stack at the top. Only
      a handle with something to resize on both sides shows. The model (`StatusSectionSizes`) has `folds`
      (`StatusSectionFolds`), `commitFieldIn`/`commitSectionIn` (the commit field's height with folds: each open list
      keeps 100 dp and each folded one `STATUS_FOLDED_HEADER_HEIGHT`, 34 dp; null while it's folded or both lists are),
      `splitLists` and `withListsDividerMovedIn` for what two open lists share, and `withFoldToggled`. `fitTo` stays the
      layout with every section open. A fold keeps the sizes, which come back when the section opens.
    - **Saved** with the sizes, global, as `statusStagedFolded`, `statusUnstagedFolded` and `statusCommitMessageFolded`
      in the prefs node.
    - **Focus:** folding the section that had the focus (a list's rows, the message field) gives it to the tab a frame
      later, so that the tab's shortcuts go on working; a focus elsewhere stays.
    - Tests: `StatusSectionSizesTest` (domain: the folds, 5,000 random panes), `StatusSectionsTest` (the layout of each
      mix of folds with boxes for sections, a click, a drag, the focus), `SectionFoldHeadersTest` (the headers, the
      folded commit message and its subject, the changes pane's part). 15 mutations were each caught by a named test,
      two after a test was added.
- **The Commit button names the branch** (2026-11-05, `UncommittedChangesButtons`): "Commit" over "to main", and "Amend"
  over "on main" while amending, so that switching Amend doesn't move the field. The second line is the caption style at
  85% of the label's colour (`ConfirmationButton`'s `secondLine`), and the button is 46 dp (`TWO_LINE_BUTTON_HEIGHT`),
  10 dp more, taken from the message field, and grows by both its lines at a bigger text size. The branch is
  `branchesState.currentBranch`, which `RepositoryOpen` passes down (`StatusPane`'s and `CommitField`'s `branchName`).
  On a detached HEAD it's "Commit" on one line, 36 dp. A merge's, a cherry-pick's and a rebase's buttons are as they
  were. A name that doesn't fit is cut in the middle (`MiddleCutText`, `middleCut`), keeping its start, a ticket key
  included, and its end, where agents' names differ; the tooltip has the whole name. Compose's
  `TextOverflow.MiddleEllipsis` cuts at the end on desktop (1.12.1). Chosen with the user from renders at 330 dp: one
  line on its own leaves about 45 characters for the name, "Commit to" on one line about 30.
- **Empty lists say so** (2026-11-05, `ui/status/EmptyListNote.kt`): "Nothing staged" in an empty Staged; in Unstaged,
  "Working tree clean" with a check when Staged is empty too, else "No unstaged changes"; "No files match" when a search
  hides every file. Nothing before a status has been read (`StatusState.hasStatus`: `isLoading` turns on during any
  refresh longer than 300 ms, and the note would blink), nor in Staged while Amend lists the last commit's files under
  it.
- **The commit message in the centre pane** (2026-11-05, `ui/status/CommitMessageEditor.kt`, after step 6 of the doc):
  "Write in a larger view" in the title row, before ⋯ (`MessageSizeButton`), puts the message in the log's place in
  `LogAndDiffSplit`, where a 72-column line fits, and a file clicked in Staged or Unstaged shows its diff under it. Not
  on a rebase stop whose field can't be edited. Chosen with the user over growing the field in the changes pane, still
  330 dp wide, and a dialog, which would cover the diff and the files.
  - `StatusAction.ExpandMessage` sets `StatusViewModelExtender.isMessageExpanded`, outside `StatusState`, whose
    `combine` is near the 30 flows that `common` has overloads for. `MainContentView` shows the editor only while the
    changes pane shows the status pane (no commit, comparison, commit editor or expanded blame), and puts the message
    back otherwise (`messageInCentre`); a diff never covers it, and the diff's Hide log isn't shown.
  - Two parts (`CommitFieldPart`, both `StatusCommitField`, so one message): the centre has the title row with the
    subject's count, ⋯ and the button back, the field with its suggestions and its hints (`MESSAGE`); the changes pane
    keeps the title row with the button back and no menu, "Being written in the larger view", the line that says what
    stops the button, and the buttons (`FINISH`). Its lists get the field's room: the section is the smallest that
    `StatusSectionSizes` allows, and its divider doesn't move or save.
  - The centre's field takes the focus, with the caret where it was; going back, however it goes, gives it to the
    changes pane's field (`ChangesPaneCommitField`). It goes back with either title row's button, Esc
    (`CloseableView.COMMIT_MESSAGE_EDITOR`, after the views open before it: Esc closes a file's diff first), a commit
    that went through, and anything that takes the centre pane or the changes pane, folding the changes pane included.
  - Tests: `CommitMessageEditorTest` (the two panes with the state that the view model keeps: opening with the focus and
    the caret, one field, the centre's menu, the changes pane's buttons, typing in the centre and committing from the
    changes pane, going back from either row, no button on a read-only stop), `CommitFieldTest` (the branch, a detached
    HEAD, Amend keeping the height, a long name), `MiddleCutTextTest`, `EmptyListNoteTest`. The view model's part has no
    kept test, as it needs the Dagger graph; it ran through it in a temporary harness.
- **The amended commit's files under Staged (fork-only, upstream issue 260, 2026-11-02, `ui/status/AmendedFiles.kt`,
  `AmendedFilesSection.kt`, `repositoryopen/AmendedFilesController.kt`):** while Amend is on, Staged lists the files that
  the commit being amended changes after its own rows, under "In the last commit" and a count (`CountPill`). An amend
  commits the index (`DoCommitGitAction`: `setAmend(true)`, no `setAll`), so the amended commit is its parent plus
  `HEAD~` to the index, and Staged (`HEAD` to the index) only had the new part. Chosen with the user from a mockup of
  three options, open by default: this group; Staged as `HEAD~` to the index (as other clients do, where unstaging a
  file takes it out of the commit), which would change Stage all, Unstage all, Discard, hunk staging and the "nothing
  staged" blocker and needs a diff type of the index against the parent; a switch in the header, which needs that type
  too. The group only adds information.
  - **Which commit** (`amendedCommit`): the one that the commit message's "Amend last commit" item says is amended
    (`commitMessageHeader(...).amend?.isOn`, so the rule is the menu's): HEAD with Amend on outside an operation, and at
    an interactive rebase's edit stop (`isAmenableRebaseInteractive`) the stopped commit with that stop's own switch. HEAD
    is `currentBranch`'s hash in the loaded log (`StatusViewModelExtender.headCommit`; the last answer stays while they
    reload). At an edit stop `rebase-merge/amend` is HEAD, for git's rebase and JGit's. A merge, cherry-pick or revert has
    no Amend, and neither has a rebase stop with conflicts, where the field is read-only. `isAmendRebaseInteractive` alone
    is true at every stop of an interactive rebase, so it can't be used on its own.
  - **Its files:** `AmendedFilesController` reads `GetCommitDiffEntriesUseCase(commit)`, the commit pane's list: against
    the first parent (a merge commit lists what it brought in), an empty tree for a root commit (every file added),
    renames as one row. It reads when the commit changes (a commit's files don't), never for a status refresh, which
    gives the same hash again (`distinctUntilChanged` by hash). Another commit (HEAD moved from a terminal) reads again
    and the first one's files stay until they arrive. A failure is `AmendedFiles.error`: the group says "Couldn't list
    the files" and "Try again" (`StatusAction.RetryAmendedFiles`). It runs while the pane isn't shown too.
  - **The rows** (`amendedGroup`) are built as Staged's are: `buildFileRows` over the commit pane's `toFileItems`, with
    Staged's sort and view (list, columns, tree) and its search (`matchesSearch`, a renamed file by the name it had).
    The count is the files shown, and a search that matches none leaves the group out, as Staged shows no row then. Its
    folders close apart from Staged's (`amendedCollapsedFolders`, cleared with the search), and a click on the header
    closes it (`amendedCollapsed`); both start open again each time Amend goes off. `StatusState.amended` is next to
    `staged` and never in it, so Stage all, Unstage all (`entriesShown`, `bulkTarget`), the finish blockers and the commit
    buttons never see it.
  - **The list** (`ChangedFilesList(section = FilesSection)`): the rows come after the list's own in the same `LazyColumn`
    (one scroll, one scrollbar), with `section:` in front of their keys, as a folder both lists show has the same key
    (`dir:<path>`) in tree view and the list refuses it. The file row's content is shared (`FileRowContent`). They are
    quieter (`LocalMutedRows`: the name at 80% and the icon at 75%, which keeps the contrast), have no hover button,
    double-click or keyboard position, and their menu is the commit pane's (`committedChangesEntriesContextMenuItems`).
    Only Staged gets a section (`StatusChangesList`).
  - **A click** (`StatusAction.OpenAmendedFile`) opens that commit's diff of the file: `DiffSelected.CommitedChanges`
    with `CommitDiff(entry)`, as the commit pane does, while the uncommitted changes stay selected. The row stays
    highlighted (`StatusState.selectedAmendedEntry`, by identity). `DiffFollowController` closes a commit's diff only when
    the selection or the commit pane changes, so a refresh doesn't. `RepositoryOpenViewModel` closes such a diff
    (`isAmendedFileDiffStale`, by the entries the group listed last, `amendedEntries`) when the group goes (Amend off, the
    commit), when another commit's files replace it, and when anything but the uncommitted changes is selected.
  - **Not done:** Up and Down don't move from Staged's rows into the group; a "take out of commit" action for a file of
    the group, which is what B would have given; and Staged's height doesn't grow with the group, so in a short window
    its files start below the fold, with the header and count showing (at 640 px of pane, two staged files leave room for
    the header only).
  - Tests: `AmendingShowsLastCommitFilesTest` (data, a `TestTab` with real git: a normal commit, a root commit, an empty
    one, a merge and a rename against git's own list; an amend where the group's files and the staged ones are together
    the amended commit's files, with changes, with none and on a root commit; a rebase's edit stop, where
    `commitToAmendId` is HEAD, and a stop with conflicts, where there is none), `AmendedFilesTest` (which commit is
    amended in every repository state and switch, the rows against Staged's sort, view and search, the state with and
    without staged files, Stage all and Unstage all unchanged, the rule for closing a diff), `AmendedFilesControllerTest`
    (no read for the same commit, the files before staying, the last commit winning, failure and Try again) and
    `AmendedFilesSectionTest` (the pane rendered at 330 px: the order, clicks, the closed group, hover, double click, the
    tree sharing a folder with Staged, a failure, the selected row, the quieter names in both themes, Unstaged without it;
    set `LEAF_RENDER_DIR` for PNGs in two styles and both themes). 13 mutations were each caught by a named test. The
    real tab ran through the Dagger graph against demo repositories (Amend on and off, a file's diff opening and closing
    with the group, a commit selected, HEAD moved from a terminal, the amend itself, and a root commit, a merge commit
    and a rebase's edit stop), and the real `StatusPane` was rendered at 640 and 960 px in two styles and both themes.
- **Files changed pane sections (fork-only):** one handle resizes the commit message below the files list, the same
  way. `CommitChangesSectionSizes` holds the message height (default 120 dp); the files list keeps 100 dp and the
  message 40 dp. The author footer is laid out outside the fitted area, so its 72 dp isn't part of the model. Saved
  through `CommitChangesSectionsConfig` → `AppSettingsRepository.commitChangesSectionSizes`, prefs key
  `commitMessageHeight`.
  - Both panes use `ui/components/SectionDivider.kt` (`SECTION_DIVIDER_HEIGHT`, 8 dp).
- **Offscreen UI checks:** an `ImageComposeScene` built from the real Dagger graph can render `SidePanel` and
  `CommitChanges` to PNG without a window. Drive it on `Dispatchers.Swing`, like a real window. On another thread,
  Compose 1.12.0 intermittently threw "LayoutNode … not found in RectList"; 1.12.1 fixes one cause of that, but the
  harness no longer reproduced it on either version, so the fix is unverified there. `CommitChanges` also needs
  `LocalTab`.
  `LocalWindowInfo.current.keyboardModifiers`, which Staged/Unstaged read for Shift and Ctrl clicks, only follows a
  real window; offscreen, set `WindowInfoImpl`'s `GlobalKeyboardModifiers` state through reflection.
  - `StatusPane` renders too, with `LocalTab` and the tab's `repositoryOpenViewModel()`. Find elements through
    `scene.semanticsOwners`, and simulate a window resize by setting `scene.constraints`.
  - Only one Dagger graph per JVM: DataStore refuses a second instance on `user_prefs.json`. To check what survives
    a restart, write in one Gradle run and read in another.
  - The harness is a dev run, so it writes to the `LeafDevConfig` prefs node. Remove the keys it adds afterwards.
    `openRepository` also writes `lastOpenedRepositoriesList`. `AppStateManager` only knows the saved list after
    `loadRepositoriesTabs()`, so the harness replaces the whole list with the temp repository, a dead entry under
    the Welcome page's recent repositories. Save that key first and put it back afterwards.
  - `Log` renders with just the tab's `repositoryOpenViewModel()`, its `selectedItem` and `repositoryState`, inside
    `AppTheme`. Settings it changes go to the dev `user_prefs.json`; copy that file first and put it back.
  - Hover tooltips (`InstantTooltip`) don't show offscreen, not even the graph node's, so check them in a dev run.
  - A highlight that is taken away (a row's background modifier removed) was not always gone from the pixels of the next
    frames, in 3 runs of 4 (2026-10-22, the branch selection), though the state was right. Read what a test needs from
    semantics instead: `SideMenuSubentry` says `selected`, so `BranchSelectionRowsTest` asks for that. Pixels are only for
    the PNGs.
  - An offscreen scene runs effects inline, so the log's scroll to a selected commit (upstream's `scrollToCommit`, a
    `LaunchedEffect` that calls `scrollToItem`) throws "pending composition has not been applied" and freezes the scene
    while its state goes on (found 2026-10-23). Give the scene a real dispatcher: `ImageComposeScene(…,
    coroutineContext = Dispatchers.Swing)`.
  - `ImageComposeScene.render()` has a fixed clock by default (`nanoTime = 0`), so animations never advance: a state
    change shows in the semantics at once, but the screenshot keeps the old pixels of an `AnimatedVisibility` or a
    check box. Pass `System.nanoTime()` and let a dozen frames run with a `delay` between them before encoding the
    PNG (found with the Clone dialog's "Only this branch" note, 2026-10-19).
  - The whole tab renders as `AppTab(tab)`: compose it with `LocalTab` first, then call `openRepository`, as a tab
    composed without a path goes back to the Welcome page. Its `RepositoryOpenViewModel` is the one in
    `tab.viewModelsMap`: `tabComponent.repositoryOpenViewModel()` makes another.
  - A real window, with the title bar that JBR draws, is a dev run: `CGWindowListCopyWindowInfo` (a Swift script) finds
    the window (owner `java`, layer 0, named `Leaf - …`), and `screencapture -x -o -l <id>` takes it, without its
    shadow. Leaf opens as it last closed (see Where the window opens, under The window), so a capture of a given size
    sets `windowPlacement` to `floating` and the window's bounds in `LeafDevConfig` first, and takes them out afterwards.
    The README's screenshots were taken at 1600 × 900 (2026-11-05, with `App.kt` changed for that run, before the
    placement was kept), with the default settings, the window placed away from the pointer so that no row shows a
    hover.

## Log

**Columns (fork-only):** after Graph and Message, the log can show Author, Author date, Committer, Commit date and Commit.
The columns menu (the filter bar's columns button, or a right-click anywhere on the header) checks them, adds the time
to dates, and resets them. By default only Commit date is on, as before.
- `LogColumnsSettings` (`domain/.../models/LogColumns.kt`) holds an ordered list of `(column, isVisible, width)`,
  `dateShowsTime` and `graphMaxWidth`. The list's order is the display order, so reordering can come later without
  migrating anyone's settings.
- One setting for every tab: `AppConfig.LogColumns`, stored as JSON in `user_prefs.json` (key `log_columns`) by
  `LogColumnsCodec`, which never fails to read. A column missing from the saved list, such as one a later version
  added, goes right after the column before it in the default order (`withMissingColumns`): Author date lands after
  Author. A column is stored by its `LogColumn.storedName`: the commit date is `Date`, its name before the author date
  came (2026-11-20).
- Widths are in dp. A column's divider in the header resizes the column on its right, and Message takes what's left.
  Fork-only (2026-11-05): the dividers (`DividerLog`) show only while the pointer is on them. A divider stops where
  Message would drop below 200 dp (`maxWidthFor`). `LogView` keeps a local copy while a divider is dragged and sends
  `LogAction.ResizeColumn` or `SetGraphMaxWidth` when the drag ends.
- When the log is too narrow, `fitting` leaves out checked columns until Message has 200 dp: Committer first, then
  Commit, then Author date, then Author, then Commit date. The menu marks them "Needs more room". `Log` measures its width with `BoxWithConstraints`.
- The graph is as wide as its lanes, up to `graphMaxWidth` (120 dp by default, the old fixed limit), and at least
  56 dp (`graphColumnWidth`). Dragging its divider sets `graphMaxWidth` (`draggedGraphMaxWidth`): never past the
  lanes, and a drag that changes nothing on screen keeps the saved size, which may come from a busier repository.
- "Show time", in the menu while either date column is checked (`showsDate`), puts the time (`toSystemTimeString`,
  Settings' time format) at the end of both date cells, a shade lighter, so that the times line up in a column of their
  own, and widens both date columns to 180 dp where they're narrower. A time
  that doesn't fit is left out whole (`hiddenWhenTruncated`), not cut. Dates and times use tabular digits (`tnum`).
- The cells use the message's 13 sp text (`body2`); the dates and Commit are grey. At 13 sp with tabular digits,
  "Dec 22, 2025" is 86.5 dp wide and a short hash 55.5 dp. With 16 dp of padding and an 8 dp gap before the time,
  "Dec 22, 2025" and "10:48 AM" fit in 180 dp: hence 110, 180 and 80 dp.
- **Author and committer:** each row is a commit, and git records two people on it. Author is who wrote the change;
  Committer is who put this version of it in the history, which differs after someone else's rebase, cherry-pick or
  amend, and is GitHub for pull requests merged on its website.
  - `Commit.isCommittedBySomeoneElse` compares them by email, ignoring case, or by name when either has no email.
  - Then the author's avatar carries the committer's 10 dp avatar in grey on its bottom-right edge, and the Committer
    cell's avatar is grey too. The badge's circle, plus a 1.5 dp ring, is cleared from the author's avatar
    (`BlendMode.Clear` in an offscreen layer), so it stands apart on any row background, the selected row's included.
  - `AvatarImage` draws the initial in `LocalTextStyle`, so the badge provides a 7 sp style. Its fill is the person's
    own colour (see Avatar colours); only the badge and the Committer column's grey are given.
  - Every row keeps the badge's room (20 × 18 dp, then 4 dp before the name), so names line up.
- **Dates (2026-11-20):** git records two dates on a commit. Commit date (`Commit.date`, stored as `Date`) is when
  this version was made, by which the log orders its rows (`RevSort.COMMIT_TIME_DESC`). Author date
  (`Commit.authorDate`) is when the change was written, which an amend, a rebase or a cherry-pick keeps, so after a
  rebase the column can look out of order. Until 2026-11-20 the log had one column, "Date", the commit date. Option B
  of two, chosen with the user: a column per date, both can show (A was one column with a choice of date in the menu,
  as IntelliJ, SourceTree, Sublime Merge and tig do; GitLab, IntelliJ, Git Graph and SourceTree show both in a
  commit's details).
  - Both cells are `DateCell`; its tooltip shows both dates when they differ as displayed (to the minute), the cell's
    first. The Author tooltip shows both people with their dates when someone else committed.
  - **The commit details' footer** (`CommitFooter`, `ui/CommittedLine.kt`) shows the author date beside the author,
    where it showed the commit date. Under it, while `isCommittedApart` (another committer, or another minute), a line
    "Committed" or "Committed by GitHub" with the commit date, which ends where the author date does; a label and a
    date that don't fit side by side (a long name in the 330 dp pane) put the date on a line of its own.
  - **File history and the commit editor** show the author date too: file history's rows and the strip above its diff
    (`HistoryCommit`, `FileHistoryCommitStrip`), and the commit editor's rows (`PlanRowView`). Their tooltips are
    `authorDateTooltip` (`ui/CommittedLine.kt`): the whole author date, then "Committed …" or "Committed by GitHub …"
    with the commit date while `isCommittedApartFromAuthoring`. File history's list stays in commit-date order, as the
    log's rows do. A rebase gives every commit it rewrites a new commit date, so the editor's would often be one minute.
    Chosen with the user after a look at other tools: in a file's history, git log, git blame, IntelliJ, GitLens, GitLab
    and lazygit show the author date, GitHub, VS Code's Timeline and SourceTree the commit date; while rebasing, GitLens
    and lazygit show the author date, git and IntelliJ none.
  - **The cherry-pick dialog and the parents' rows** too (asked by the user the same day, so that a date next to the
    author is always the author date): the cherry-pick dialog's rows (`CherryPickBranchDialog`), whose copies keep it,
    with `authorDateTooltip`, and the parents' rows' tooltips (`parentTooltip`, `ui/ParentRows.kt`): the author's name
    and the author date, then `committedApartLine` (`ui/CommittedLine.kt`), the line that `authorDateTooltip` adds. The
    commit date now shows only in the log's Commit date column and in those "Committed" lines.
  - Tests: `LogColumnsTest`, `LogColumnsCodecTest` (domain), `CommitDatesTest` (app: both columns and their times, the
    headers, the menu, the footer's lines and where its dates end; PNGs with `LEAF_RENDER_DIR`). 4 mutations were each
    caught by a named test. `AuthorDateRowsTest` (app: file history's rows and strip, the commit editor's and the
    cherry-pick dialog's rows, the tooltip's text and a parent's; PNGs with `LEAF_RENDER_DIR`). 8 mutations (each of the
    five places back on the commit date, a parent's "Committed" line, and the tooltip's two choices) were each caught by
    a named test. Not covered by a kept test: that the rows', the strip's and the cherry-pick dialog's tooltips are
    `authorDateTooltip`, as tooltips don't show offscreen.
- The UI is in `ui/log/LogColumns.kt`. The menu reuses the sort menu's `SortMenuPopup`, which takes a position.
- The commit row's menu has "Copy commit hash".

**Ref chips (fork-only, `ui/log/LogRefChips.kt`, `domain/log/LogRefs.kt`):** a commit's branches and tags, at the start
of its Message cell.
- Order (`logRefs`): the current branch (or a detached HEAD), local branches that another worktree uses, other local
  branches, remote branches, then tags, by name within each (`naturalCompare`). IntelliJ and Git Graph also put the
  current branch first and tags last. Before, tags came first and the current branch had no place of its own.
- A remote branch with the name of a local branch on the same commit shares that branch's chip
  (`LogRef.LocalBranch.remotes`), as in IntelliJ, Git Graph and Fork: a cloud mark whose tooltip names it.
  - Upstream joins a local branch's chip with the branch it tracks (4bc8b17d: `trackingRemoteBranch`, a gold cloud
    with its own menu). Leaf keeps this rule, and `BranchChip` takes `sharedRemotes` in its place.
  - The chip's menu is the local branch's, a separator, then the remote branch's items (`sharedChipRemoteItems`):
    push, pull, delete, compare worktrees, copy, each naming the remote branch.
  - Checkout, merge and rebase are left out there: at the same commit they do what the local branch's items do.
- The chips take at most 80% of the Message column (`REF_CHIPS_SHARE`, 60% at first), and the message keeps 64 dp
  whatever the share (`MIN_MESSAGE_WIDTH`). A chip takes at most 250 dp: a longer name ends in "…", with the whole name
  in its tooltip (`Chip`), and the marks after it keep their room.
  - What doesn't fit goes into a +N chip (`fitChips`).
  - When not even the first chip fits next to +N, it still shows whole, or cut down to 120 dp at least, as long as the
    message keeps 64 dp. Otherwise +N stands for every ref.
- +N doesn't take its click, so the click also selects the commit. It opens a popup (`AllRefsPopup`) with every ref as
  a chip of its own, grouped as branches, remote branches and tags, which double-click and right-click as in the row.
  - An action in it closes it first (`LogRefActions.dismissingFirst`), so a dialog it opens isn't behind it.
  - Esc and a click outside close it too.
- A remote branch's chip has a cloud icon, on its lane's colour. Upstream's is on a fixed gold (`0xFFbd9b46`), which
  Leaf leaves out. The current branch's marker grows and shrinks on checkout (upstream's `animateFloatAsState`).
- `branchContextMenuItems` and `BranchChip` take callbacks that get the branch, as upstream's do since 4bc8b17d.
- `LogRefChips` is a `SubcomposeLayout`: every chip is composed and measured, and only the ones that fit are placed.
  The others are still in the semantics tree, so `LogRefChipsTest` checks `layoutInfo.isPlaced` up the parents.
- The Message cell is a `Row` with `weight(1f)`, so the columns after it keep their widths. Before, the chips were
  measured first, and a row with many of them squeezed the message, then Author and Date, to nothing.

**Avatar colours (fork-only, upstream issue 231, 2026-10-20, `domain/avatars/AvatarColors.kt`,
`ui/components/AvatarImage.kt`):** an avatar without a picture (the provider is None by default, or Gravatar has none) is
the person's initial on a fill that is theirs, the same in the log, the commit details footer, file history and the
graph node's tooltip.
- **What it was:** the log's Author and Committer columns and the node's tooltip passed the row's lane colour, so one
  person had a colour per lane, different people on a lane shared one, and
  the white initial on a lane colour held only 2.4 to 3.8 : 1 (2.65 on the main lane's blue). The commit footer and file
  history had the theme's primary for everyone.
- **The colour** (`Identity.avatarKey`, `avatarPaletteIndex`, `avatarColorArgb`): the key is the email, trimmed, in NFC
  and lower case, or the name when the email is blank; neither is no colour. The index is FNV-1a over the key's UTF-8
  bytes with MurmurHash3's finalizer, `Math.floorMod` the size of `AVATAR_PALETTE`: 12 fills (Tailwind's 600 and 700
  tones, in hue order). Not `String.hashCode`, which gives `dev1@x` and `dev2@x` neighbours, so neighbouring palette
  entries. **The list and the hash are part of what a person's colour is:** editing, reordering or re-hashing recolours
  everyone, and `AvatarColorsTest` has the indices and colours of five people worked out apart from the code.
- **`AvatarImage(color = null)`** takes the person's colour. A `color` that is given wins, and is for what isn't a
  person's: the grey of the committer's badge and of the Committer column when someone else committed
  (`OTHER_COMMITTER_COLOR`, which stays grey). No name and no email keeps the theme's primary. `LogColumnCells` lost its
  `nodeColor`.
- **The bar** (`AvatarPaletteTest`): the white initial holds 4.5 : 1 on every fill (WCAG's text threshold; the lowest is
  4.60), each fill holds 3 : 1 against the plain row of the light and the dark theme (3.05), and no two fills are closer
  than 18 in CIELAB (the closest pair, red and orange, is 18.8). A style can't break the first, as the fill
  doesn't depend on the style, and can't be promised the second, as a style's background is its own.
- **Chosen from** the graph's six lane colours, each darkened until white holds 4.5 (only six colours, so five authors
  share one 90% of the time, and an avatar shares a colour with an unrelated graph line; 12 gives 62%), and the twelve.
  The theme's colours were out: the dark theme's secondary is yellow (1.65 : 1 with white), and green, red and amber
  mean added, deleted and conflicting. A hash can't tell everyone apart; it keeps one person recognisable, and the name
  stays next to the avatar. One person with two emails has two colours, as git has two identities for them.
- Tests: `AvatarColorsTest` (domain: the goldens, case, spaces, email over name, blank email, accents, no identity, 5,000
  emails over 12 colours within 80 to 120% of an even share, neighbours, UTF-8), `AvatarPaletteTest` (the bar, with a
  check of the contrast formula), `AvatarImageTest` (the fill read off a rendered avatar: the person's, case-proof, the
  same in both themes, a given colour wins, no identity). The real `Log` was rendered offscreen against a demo
  repository with ten authors in both themes.

**HEAD's row (fork-only, upstream issue 255, 2026-10-20, `domain/log/HeadCommit.kt`, `ui/log/HeadMark.kt`):** the commit
that the tab's worktree has checked out gets a ring around its node in the graph, where one looks for HEAD, and its
subject in bold, where one reads the list. The branch chip already came first, with the pin icon.
- **Which row:** `headCommitHash(currentBranch)` is the tip of the tab's `currentBranch`, and `CommitsList` passes
  `isHead` to `CommitLine`, which gives it to `CommitsGraph` and `CommitNode` (the ring) and to `CommitMessage` (the
  bold). Probed in `MarkingHeadTest`, each against `git rev-parse HEAD`:
  - a branch: its tip. A checkout from a terminal moves the mark with the next refresh;
  - **a detached HEAD, also during a rebase or a bisect, has a `currentBranch`:** a branch named `HEAD` at its commit
    (JGit's branch list holds it, first, so `GetCurrentBranchGitAction`'s fallback by hash finds it before a branch at the
    same commit). The task text said there is none. The commit is marked once, not once for HEAD and once for the branch;
  - **a linked worktree's tab:** that worktree's own HEAD (`currentBranch` reads the tab's git dir), never the main
    worktree's. Other worktrees' branches keep their chips with the folder badge, and their commits get no mark;
  - an unborn branch (`git checkout --orphan`) or an empty repository: `currentBranch` is null, nothing is marked, and
    the other branches' commits are still in the log;
  - a HEAD older than the commits the log has loaded (it holds at least 2,000): no row is marked, and nothing breaks.
- **The look:** the ring is in the text colour, 2 dp, 14 dp wide, which is the lane's cell: a bigger ring would be cut
  to it, and its inside is the 10 dp node's size. Chosen with the user from a ring, a ring with bold, bold alone and a row
  tint (2026-10-20). A tint can't tell itself from the selection, which is pale blue in the light theme and covers it in
  the dark one. A ring in the lane's colour blends into the node.
- **It leaves the rest of the row alone:** the selection fills the row, a search match has its bar and the focused one
  its outline in the message cell, and a row that doesn't match fades without its graph, so the ring stays at full
  strength there. Checked in the worst case: HEAD selected, matching and focused, in both themes.
- **Not done:** other worktrees' HEADs get no mark. A ring with a gap around the node would need a wider cell than the
  lane. Their detached commits are in the log since 2026-10-20, with no mark and no chip (see What the log starts from).
- Tests: `HeadCommitTest` (domain), `MarkingHeadTest` (a `TestTab` on real repositories, ten tests: the states above, and a
  2,100-commit repository from `git fast-import`), `HeadMarkTest` (pixels of `CommitsGraph` with and without `isHead`, in
  both themes, selected too, and the bold). The wiring of `CommitsList` and the whole row were run against a demo
  repository through the Dagger graph in a temporary harness and rendered in both themes.

**What the log starts from (fork-only, 2026-10-20, `GetLogUseCase`, `data/git/worktrees/OtherWorktreeHeads.kt`):** the
walk starts (without a branch filter, see The branch filter) at the branches (the tab's own detached HEAD is the branch
named `HEAD`), stashes, tags, remote branches, and since 2026-10-20 the commit that each **other** worktree has
detached. No ref points to such a commit, so an agent's work on a detached HEAD was missing from the log (found with a
probe: `main` with two commits, `git worktree add --detach`, a commit there, the tab on `main`: two rows). A detached
worktree at an older, reachable commit showed it already, which hid the bug.
- **Which worktrees** (`IGetOtherWorktreeHeadsGitAction`, `GetOtherWorktreeHeadsGitAction`): every worktree but the tab's
  own, with HEAD detached. A rebase stopped at a conflict and a bisect have a detached HEAD too. Left out: a worktree on a
  branch (its tip is the branch's, an unborn one included), one whose folder or `.git` file is missing (git's prunable,
  a locked one too, which git doesn't prune), a `HEAD` file that can't be read or whose commit the repository lacks, and a
  bare repository's own HEAD. Each
  commit once, and `GetLogUseCase` leaves out those that a ref has. A failure leaves the log as it was.
- **Where they come from, settled with measurements** (git 2.54, a clone of this repository with 1,803 commits and 20
  worktrees): `GetLogUseCase` alone takes about 42 ms and starts no process; `git worktree list --porcelain -z` takes 18 ms
  (a bare `git rev-parse` 11 ms), so one process per refresh would add 43%; reading the 20 `worktrees/*/HEAD` files takes
  0.7 ms. So the files are read (`otherWorktreeHeads`, which shares `worktreeGitDirs` with the branch guards). Not
  `RepositoryDataRepository.worktrees`: `RefreshDataUseCase` refreshes it after the log, so it is stale while the log is
  read.
- **Reftable:** the `HEAD` files of a reftable repository are all `ref: refs/heads/.invalid` (the main one's too), so they
  can't tell a detached worktree. Then, and only then (`OtherWorktreeHeads.needsGit`), `git worktree list` answers, through
  `parseWorktreeList`, with the same rules (detached, not bare, not prunable, folder there, not the tab's own).
- **Refresh:** another worktree's HEAD file moving is `WatchedChange.OTHER_WORKTREE_HEAD` and refreshes `LOG + WORKTREES`
  (see Refresh). The real watcher reports `worktrees/<name>/HEAD` for a detached commit, a checkout, a switch and each
  step of a rebase or a bisect, and not for a commit on a branch (that is the branch's ref, which refreshes everything) or
  for `git status`, which only rewrites `index`.
- **The look is unchanged:** the commit has no chip and no mark (`LogRefs` and `HeadCommit` read the refs and the tab's own
  HEAD). The "Not in the log" tooltip of a parent that nothing reaches still says "no branch, tag or stash", which is now a
  little short: another worktree's HEAD reaches it too.
- Tests: `GetOtherWorktreeHeadsGitActionTest` (each rule against git, a reftable repository, a bare one, 20 worktrees),
  `GetLogStartCommitsTest` (the hashes the walk starts from, with a recording walker), `OtherWorktreeHeadsInLogTest` (a
  `TestTab` on real repositories: the log is `git rev-list` over the refs plus those commits; detached, rebase, bisect, a
  linked tab, a branch, a missing folder, the tab's own HEAD and chips, 20 worktrees, and the refresh by the watcher's
  events), one real-watcher test in `RefreshingOnChangesTest`.

**The branch filter (fork-only, upstream issue 207, 2026-11-03, `domain/log/LogBranchFilter.kt`,
`ui/log/LogBranchFilterControl.kt`, `repositoryopen/LogBranchFilterController.kt`):** the log can show chosen branches only.
Option C of three, chosen with the user from a mockup: a control in the log's header and items in the branch menus, one
state, no strip (the lit control says what shows). Also chosen: saved per repository, "only these" and "all but these",
and a hidden branch greyed out in the side panel, whose selection shows its details as before. Folders as patterns came
the same day, from a second mockup: a folder covers local and remote branches, and one branch can be its exception.
- **The model** (`LogBranchFilter`, full ref names): `All(hidden, hiddenFolders, shownInHiddenFolders)` (every branch but
  those, `NO_LOG_BRANCH_FILTER` is `All()`), `Current` (the checked-out branch and the remote branches of its name) and
  `Only(shown, shownFolders, hiddenInShownFolders)`. The checked-out branch always shows (`isCheckedOut`, a detached
  HEAD's too), as the uncommitted changes' row hangs on it. `withExisting` leaves out names that no branch has, which
  stay in the file, as a branch of that name may come back; folders stay.
- **Folders** are the side panel's, one level: the part of a branch's short name before its first `/` (`logFolder`,
  `logFolderOf`, `refFolderOf`), so `claude` covers `claude/x` and `origin/claude/x` alike. A folder in the filter is a
  pattern, and the branches made in it later follow it. `hidingFolder`, `showingFolder` and `toggledFolder` replace
  what was said of its branches one by one. Showing a branch of a hidden folder, or hiding one of a shown folder, makes
  it the exception (`hiding` and `showing` do it per name), and the other way takes the exception out.
- **The walk** (`GetLogUseCase.logStart`, which `SearchLogUseCase` uses too, so the search follows the filter): under a
  filter, the branches that it shows, tags only under `All`, another worktree's detached HEAD while it rebases or bisects
  a shown branch, or under `All` without one (`showsWorktreeHead`, `IGetOtherWorktreeHeadsGitAction.withBranches`), and
  the stashes:
  - one whose message names its branch (`stashBranchOf`: git's `WIP on x:` and `On x:`, Leaf's `Snapshot WIP on x:`)
    goes with that branch;
  - one that names none (a message typed in JGit's stash, `(no branch)`, `autostash`) shows under `All`, else when the
    commit it was made on is in the shown history (`GetCommitsReachableGitAction`: in commit time order, stopping a day
    past the oldest commit asked about or after `MAX_COMMITS_WALKED`, 50,000, and keeping its last answer, per tab).

  Each would bring a hidden branch's history along otherwise. `GraphCommits.branchFilter` is the filter that the log was
  walked from, and a page more keeps it. Without a filter, the walk is as it was.
- **Chips:** a branch that the filter hides keeps no chip, also where its commit is on a shown branch's line, as a
  merged branch's is (`chips`, in `RepositoryOpenViewModel.logState`); found when a hidden `claude/made-later` at `main`'s
  commit still showed. The checked-out branch keeps its chip.
- **Saved** in `<common git dir>/leaf` (`LogBranchFilterConfig`): `[log] branches = all | current | only`. Under `all`, a
  `hide` per branch, a `hideFolder` per folder and a `show` per exception; under `only`, a `show` per branch, a
  `showFolder` per folder and a `hide` per exception. No section is every branch, and a value it doesn't know too; a
  folder with a `/` or a space isn't one. Leaf's rename renames it
  (`RenameBranchGitAction`). It's read with each log, so another tab of the repository has it with its next log (the
  watcher ignores the file).
- **Changing it** (`SetLogBranchFilterUseCase`): saves, then walks the log alone (`DataRefreshRunner.runAlone`), with no
  task. `LogBranchFilterController` (`RepositoryOpenViewModel.logBranchFilter`, `setLogBranchFilter`) shows a change at
  once, applies changes one at a time and joins those that come meanwhile; once its walk ended, the log's own filter
  shows. An open search runs again.
- **The control** (`LogBranchFilterButton`, first in the log's filter bar, outlined as the search field next to it):
  "All branches", "Current branch", "All but x" or "All but 2 branches", or the names ("claude/parser-cache", "a, b +1";
  a remote branch whose local branch is named is left out; folders first, as `claude/`, "All but claude/ +1"), lit as a
  toggled button with an × that shows every branch (`logBranchFilterLabel`). Its list (`LogBranchFilterList`, a
  focusable popup): a field that filters the branches and hides the two ways, "All branches" and "Current branch", then
  the local and the remote branches grouped as the side panel groups them (`logBranchFilterRows`): the checked-out one
  first, each folder's box (`FolderBox`, on, off, or partly, `folderShows`; a click hides it while it shows any branch,
  else shows it whole) with its branches' boxes under it, then the branches without a folder, with the worktree mark.
  Typing lists the folders and branches that have it, without the grouping. A pick applies at once and leaves the list
  open; ↓ ↑ and Enter as in the clone dialog's list, Esc closes it. The checked-out branch's box is checked and faded,
  and its name bold. `PickRow` has `leading` and `fontWeight` for it.
- **The menus** (`logBranchFilterMenuItems`, `branchContextMenuItems`'s `logFilter`, a group after Compare): "Show only
  this branch in the log", then "Hide in the log" or "Show in the log"; a local branch's act on the remote branches of
  its name too (`withRemotesOfItsName`), which would show its line on their own. No Hide on the checked-out branch. A
  side panel selection has "Show only these in the log" (`selectedBranchesContextMenuItems`' `onShowOnlyInLog`). A
  folder row, local or a remote's, has "Hide claude/ in the log" (or "Show claude/ in the log" while it shows none of
  them) and "Show only claude/ in the log" (`logBranchFolderMenuItems`, after "Select its N branches"). The log gives its
  chips `LocalLogBranchFilter`.
- **The side panel** greys out a branch that the filter leaves out (`SideMenuSubentry.isDimmed`, the search's non-match
  alpha), not its highlight, and a folder row whose branches it all leaves out (`RefFolder`'s `isHiddenInLog`). Selecting it, a Worktrees row, Compare or a parent link show the commit's details with no row,
  as for any commit that the log doesn't show; `LoadLogUntilCommitUseCase` says `NotReachable`.
- **Measured** (2026-11-03, a clone of TensorFlow with 199,587 commits, 2,788 remote branches, 223 tags, 6 worktrees and 2
  stashes; `GetLogUseCase`, medians of 5): no filter 1.63 s, current branch 1.53 s, three branches 1.53 s, all but five
  1.61 s; 35 lanes down to 7, 3,019 starting commits down to 2. The topological sort reads the whole history, so a filter
  barely changes the time. A stash that names no branch, made on a commit of 2017, cost 0.9 s a load before the
  50,000-commit stop and the kept answer: about 0.24 s once now. The search: 1.21 s and 1.13 s.
- **Not done:** nested folders (the side panel's are one level), tags in the list, a filter per worktree.
- Tests: `LogBranchFilterTest` (domain), `FilteredLogStartTest` (the starting commits, with stand-ins), `FilteringLogTest`
  (a `TestTab`: each kind against `git rev-list`, named and typed stashes, another worktree's rebase, the search, another
  tab and a linked worktree, a rename), `LogBranchFilterGitActionTest` and `GetCommitsReachableGitActionTest` (data),
  `LogBranchFilterControllerTest` and `LogBranchFilterControlTest` (the labels and rows, folders' boxes, the control and
  its list rendered, keys, the menus, the side panel's greyed row; PNGs in Tonal, Classic and Solarized when
  `LEAF_RENDER_DIR` is set). The view model, the real `Log` and `SidePanel` ran through the Dagger graph against a demo
  repository in a temporary harness, folders, a branch made later and the chips included. 23 mutations, then 20 of the
  folders, were each caught by a named test.

**The log under the diff pane (upstream's b2f9188f):** `MainContentView` keeps the log composed while the diff pane
shows over it, so closing a diff doesn't compose the log again. Since 2026-10-21 that is the fallback layout (the log
hidden, or no room for both), `LogAndDiffSplit`'s overlay (see The diff above the log).
- Compose hit-tests the sibling below where nothing in the top one takes the pointer. So the diff pane is wrapped in
  `Modifier.coveringWhatIsBelow()` (fork-only, `ui/components/`): the diff's header has a background and no pointer
  input, so without it a click on its empty parts would select a log row under it, and hovering would show that row's
  tooltips (`CoveringWhatIsBelowTest` shows it for any view over another).
- The log scrolls to a selected branch or tag, and to a selected commit only when `SelectedItem.CommitItem.scrollToItem`
  says so: a stash from the side panel, a detached worktree's row, a blamed line's commit (blame covers the log, which
  shows it once blame is minimized). A commit picked in the log or the rebase list doesn't scroll it.
- **Blame selects a line's commit** (fork-only, 2026-11-09): a click on a line's author and subject passes the commit's
  id (`Blame`'s `onSelectCommit`), and `RepositoryOpenViewModel.selectBlamedCommit` resolves it (`ResolveCommitUseCase`)
  and selects it. The click did nothing since upstream's refactor (a TODO in its place). A line that no commit has yet
  can't be clicked. Tests: `BlameSelectsCommitTest`. `LogAction.CommitSelected` says whether the commit is a stash, which the side panel highlights.
- `scrollToCommit` doesn't scroll when the commit's line is already on screen. A line's key starts with its commit's
  hash (fork-only fix: upstream looked for the commit's message, which no key has).

**The diff above the log (fork-only, upstream issues 343, 136 and 128, 2026-10-21):** opening a file no longer replaces the
log. `MainContentView` puts the centre pane's log and diff in `LogAndDiffSplit` (`ui/`): the log above, a `SectionDivider`,
the diff below; the branches pane and the file list stay where they are. Chosen with the user from three mockups (A: this;
B: the branches pane folds and the log goes left of the diff, which is narrower than today in every window; C: a setting for
both), with a button in the diff's header that gives the diff the whole pane.
- **Sizes** (`CenterSplitSizes`, domain, tested like `StatusSectionSizes`): the log's share of the pane's height, 40% by
  default, kept as a share (`centerLogShare` in the prefs node, with the pane widths; global; written when a drag ends;
  `CenterSplitConfig`, an app singleton) so it fits any window height. Minimums: the log 150 dp (its header and four
  rows), the diff 160 dp. `fitTo` gives null for a pane under 318 dp: no split, the diff takes the whole pane. A drag
  starts from the fitted heights, and a double-click on the divider resets the share. `LogAndDiffSplit` keeps a drag's
  moves in its own `dragged` sizes, as several come before the next composition.
- **Hide log / Show log** (`DiffLogToggle`, the header's button before the X, `fullscreen` and `fullscreen_exit`; the
  placeholder's header has it too): `AppConfig.DiffKeepsLog` (`diff_keeps_log`, on by default,
  `RepositoryOpenViewModel.diffKeepsLog`), kept after a restart. Off, or in a pane too short for both, the diff is drawn
  over the log as before (`coveringWhatIsBelow`), the log composed under it. The log is at the same place in the tree in
  both layouts, so switching doesn't compose it again, and `Modifier.focusable` goes on it only while it shows. There is
  no row in Settings: the settings dialog's state `combine` is at the 30 flows that `common` has overloads for.
- **The diff follows the selection** (`DiffFollowController`, `repositoryopen/`, made by `RepositoryOpenViewModel` like
  `CommitParentsController`; `followedEntry`, domain). A file that the user opens from a commit's list (`pin`, from
  `CommitChangesViewModelExtender`'s `onDiffSelected`) is followed from commit to commit by path: the entry with that
  path, else the one that renamed the file from it (a copy isn't a move), selected in one step. A commit that doesn't
  change it leaves `missingFollowedFile` instead, `FollowedDiffPlaceholder` in the diff's place: the file's path in the
  diff's header and "Log.kt has no changes in a4fefd8", so the log above doesn't jump while the user steps. It keeps the
  path, so the next commit that changes the file shows its diff again. A commit whose files couldn't be read says that.
  - **The commit pane sends the previous commit's files first** (`CommitChangesState.showsPreviousChanges`, fork-only
    flag), to keep its list from flickering, with `isLoading = false`. They are not the new commit's: the controller waits
    for a state of the selected commit that is neither loading nor carried over. It follows once per commit
    (`handledCommit`): a refresh gives the same commit new entries, which would load the same diff again.
  - **The diff belongs to the list it was opened from.** The uncommitted changes close a commit's diff and forget the file;
    a commit closes an uncommitted file's diff (the Staged and Unstaged lists are gone); the worktree review has no
    selected item, so a diff opened from it isn't pinned and closes when a commit or the uncommitted changes are selected
    again. A worktree switch is as before (the uncommitted diff closes; a commit's diff stays, the commit being selected
    still). Expanded blame, file history and the conflict resolver replace the centre or the tab, as before.
  - **Closing:** the X, Esc (`CloseableView.DIFF`: the placeholder joins it when it shows, `onShown`, and closes on
    `closeRequests`) and the hide button's other state close the diff, and `forgetFollowedFile` ends the following. The
    pane's "diff not found" path doesn't forget: `LogAndDiffSplit` is a `BoxWithConstraints`, a `SubcomposeLayout`, so its
    `diff` slot recomposes before the parent's new content reaches it at measure time. For one frame the diff pane was
    composed with a null selection, saw "not found" and closed itself, forgetting the file: the first fast run on the big
    repository ended with neither diff nor placeholder. With the log hidden a commit that doesn't change the file closes the
    diff and shows no placeholder (nothing would be left to step with), and so does hiding the log with one up.
- **Keys:** the focus is where the user clicked last. A log row: Up, Down, Page Up, Page Down, Home and End step commits and
  the diff follows. A row of the commit's file list: Up and Down step files (`onKeyboardSelect`, as before). The diff pane has no
  keys. Esc closes the most recently touched closeable view (the diff first, as before) and gives the focus to the log's
  list (`LocalLogFocusRequester`, `ui/log/LogFocus.kt`, which `CommitsList` uses in place of its own requester when it is
  provided; the tab's before, where the log was covered), so the arrows go on. The tab's shortcuts work from all three, as
  they are inside its handler.
- **The log keeps its selected row in view** when a diff opens under it (`CommitsList`): a viewport that gets shorter
  while the selected row was in view brings the row back with `bringRowIntoView`. A row the user had scrolled away from
  isn't pulled back.
- **Cost** (offscreen, 5,000 commits, a 10,000-line file with 300 changed lines per version): the first load of the diff 67
  ms; 60 steps down the log 33 ms apart, each followed by the diff or the placeholder: 9.3 ms per step (selection and frame),
  p95 31 ms; every pending load but the last is cancelled by the commit pane's `flatMapLatest`, so 12 diffs and 48
  placeholders were shown after the 60 steps and the last one settled. Scrolling the diff in the split 4.8 ms a frame
  (p95 8), the log 3.4 ms. The log was composed under the diff before already, so this adds no composition.
- Tests: `CenterSplitSizesTest` and `DiffFollowTest` (domain), `DiffFollowControllerTest` (27: every rule above, the
  carried-over list, stale states, stepping past a commit, reloads, 50 rounds of missing and back),
  `LogAndDiffSplitTest` (heights, the fallbacks, the divider drag and its limits, the double-click, the focus, the log not
  composed again), `FollowedDiffPlaceholderTest` (texts, Esc, the buttons), `DiffKeepsLogSettingTest`. The real tab
  content ran against a clone of this repository and the big repository in a temporary harness (stepping with the arrows,
  every rule, renders in both themes and two window sizes; it found the race above).
- Not built: following a file across a rename into older commits (only the
  commit that renamed it shows the move). Upstream issue 136's width came with the branches pane's fold toggle (next section).

**The branches pane's fold toggle (fork-only, upstream issue 136, 2026-10-22):** the side panel can be folded away, which
gives the log and the diff its 220 dp (1102 dp wide in a 1440 dp window instead of 874). Three controls, one state:
- **The button** (`BranchesPaneToggle`, `ui/components/`): 26 dp, at the bottom bar's left edge, before the git user and a
  separator, so it sits under the pane it folds and stays in place when the pane is gone. Its icon is a panel on the left,
  filled while the pane shows (`side_panel_open`) and empty while it's folded (`side_panel`); the tooltip says what a click
  does and shows the shortcut (`KeybindingHint`, "Ctrl+Shift+B", "⌘+Shift+B" on a Mac).
- **The shortcut:** `KeybindingOption.BRANCHES_PANE`, Ctrl+Shift+B (Cmd+Shift+B on a Mac, in `keysToReplaceControlWithCommand`),
  in the tab's `onPreviewKeyEvent` like Settings. Ctrl+B is New branch, which Shift keeps apart (`matchesBinding` compares every
  modifier).
- **The Actions list** has "Hide branches pane" or "Show branches pane" (`branchesPaneAction`, `QuickActionType.TOGGLE_BRANCHES_PANE`)
  with the shortcut at the row's end (`QuickAction.keybinding`, which the list shows for any entry that has one).
- **State:** `BranchesPaneConfig` (`ui/`, an app singleton like `CenterSplitConfig`), kept as `branchesPaneFolded` in the prefs
  node, so every tab folds together and the choice survives a restart. `MainContentView` gives `TripleVerticalSplitPanel` a first
  width of 0 while it is set, as it does while the commit editor shows: the pane isn't composed (`SidePanel`'s
  dispose stops the worktree list's polling), its saved width is kept and comes back when it opens, and its search text stays in
  the view model.
- **Focus:** folding removes whatever in the pane had the focus, and the tab's shortcuts reach their handler only while something
  in the tab has it (see Keys). With the focus in the pane's search field, the next shortcut did nothing until a click (found
  with the real tab on a scene). A fix in `SidePanel`'s `onDispose` didn't work: the focus is cleared after it. So
  `RepositoryOpenPage` tracks whether the tab has the focus (`onFocusChanged` before its `focusable`), and one frame after a fold
  (`LaunchedEffect`, `withFrameNanos`) takes it when nothing in the tab has. A fold with the focus in the log or the diff leaves
  the focus there, so the log's arrow keys go on.
- **Chosen with the user** from five options on a Claude Design board ("Leaf branches pane toggle"): the bottom bar (this), a
  toolbar button (the toolbar's buttons act on the repository, and this changes the view), a chevron in the pane's filter row
  with a rail when folded, a tab on the divider, and no button at all. Not built: folding by itself while a diff is open, as
  issue 136 literally asked, and a double-click on the divider.
- Tests: `BranchesPaneConfigTest`, `BranchesPaneKeybindingTest` (the shortcut on this system's command key, apart from New branch,
  on no other option's key), `BranchesPaneToggleTest`, `QuickActionsBranchesPaneTest` (the entry's title, its shortcut, the row, the
  click). The tab itself ran in a temporary harness on a scene with real clicks and keys: the button, the shortcut, the focus
  after folding from the search field and from the log. The Actions list's click on the entry reaches `viewModel.toggleBranchesPane`
  in a `when` that no test reaches (`QuickActionsViewModel` can't be built without its use cases).

**The changes pane's fold toggle (fork-only, 2026-10-22):** the right-hand pane can be folded away too: Files changed for a
commit, Staged, Unstaged and the commit box for the uncommitted changes, or a comparison. The log and the diff take its 330 dp
(about 1212 dp wide in a 1440 dp window instead of 874, and the whole 1440 with the branches pane folded as well). It works as
the branches pane's does (previous section), with one difference: some things can't be done without the pane.
- **The button** (`ChangesPaneToggle`, `ui/components/`): 26 dp, at the bottom bar's right end after the version, with a
  separator before it (`BottomInfoBar`'s new `trailingContent`), so it sits under the pane it folds and stays in place when the
  pane is gone. The update button and the file-watching notice are to its left. Its icon is a panel on the right
  (`side_panel_right_open` while the pane shows, `side_panel_right` while it is folded), and its tooltip says what a click does,
  with the shortcut.
- **The shortcut:** `KeybindingOption.CHANGES_PANE`, Ctrl+Shift+C (Cmd+Shift+C on a Mac), the branches pane's Ctrl+Shift+B with
  the pane's initial, so that the two are learned together. Nothing else used it. **The Actions list** has "Hide changes pane" or
  "Show changes pane" (`changesPaneAction`) with the shortcut at the row's end.
- **State:** `ChangesPaneConfig` (`ui/`, an app singleton), kept as `changesPaneFolded` in the prefs node, so every tab folds
  together and the choice survives a restart. `MainContentView` gives `TripleVerticalSplitPanel` a third width of 0 while the pane
  isn't shown, and the panel then leaves the third pane and its 8 dp handle out, as it does for a first width of 0 (a change to
  that shared component: `TripleVerticalSplitPanelTest`). The pane's width is kept and comes back. `CommitChanges`, `StatusPane`
  and `ComparisonPane` aren't composed while it is out, and nothing is lost: their state is in the view models, so a diff still
  follows the log's selection from commit to commit with both side panes folded (checked in the real tab, see The diff above the
  log), and the commit message's draft is saved as before.
- **Held open** (`ChangesPaneNeed`, `ChangesPaneState`, `changesPaneNeed`, `ui/ChangesPane.kt`): the pane shows whatever the
  user chose while it can't be done without. `ChangesPaneState.isShown` is `!isFolded || need != null`, and the saved fold is
  never changed by a need, so the pane folds again when it ends. Chosen with the user ("when critical to the workflow"):
  - a merge, rebase, cherry-pick, revert or squash merge in progress (`operationInProgress(statusState)`, the banner's own
    test): Merge, Continue and Commit are in the commit box and the conflicted files in Unstaged;
  - a comparison or a worktree review (`comparisonState != null`), which show only in this pane. A ⌘-click on a second commit
    with the pane folded would otherwise show nothing;
  - amending the last commit while the uncommitted changes are selected (`isAmendingUncommittedChanges`, 2026-11-10):
    "Amend this commit…" in the log's menu on HEAD (upstream's "Show status to amend this commit", renamed) selects them
    and turns Amend on, and with the pane folded nothing showed. A commit selected, or the amend made or turned off, lets
    the pane fold again.

  An operation comes before a comparison, and both before amending. Selecting the uncommitted changes while folded doesn't
  unfold it, unless Amend is on: the point of folding is to see the log and the diff, and the log's row shows the selection.
- **While held**, the icon shows as open with an amber dot (`styleColors.warningIcon`, in a ring of the bar's colour), its tooltip
  says why ("Changes pane: shown while a merge is in progress", "…while comparing", "…while amending the last commit"),
  and a click, the shortcut and the Actions entry do nothing: `ChangesPaneNeeds.toggleUnlessHeld`. `ChangesPaneNeeds` is a
  tab-scoped holder that `RepositoryOpenViewModel` writes (a collector started in its `init`) and `QuickActionsViewModel`
  reads, as the Actions list is a view model of its own and leaves the entry out while the pane is held.
  `RepositoryOpenViewModel.changesPane` is the state that the screen reads.
- **Focus:** folding removes whatever in the pane had the focus, the commit message field's included, so `RepositoryOpenPage`'s
  effect that gives the focus back to the tab a frame later runs for this pane too. Checked in the real tab: folded with the
  focus in the commit message field, the next shortcut (New branch) still reaches the tab.
- **Chosen with the user** on the Claude Design board "Leaf branches pane toggle" (`Right Pane Toggle.dc.html`): the bar's right
  end (2a), against both icons together at its left edge (2b); the name "changes pane", over "files pane" and "right pane"; and
  the shortcut was left to Leaf, as "similar to the branches pane's".
- **Not built:** folding by itself, and a double-click on the divider.
- Tests: `ChangesPaneConfigTest`, `ChangesPaneStateTest` (the rules, the need's order, and the toggle's guard),
  `ChangesPaneKeybindingTest`, `ChangesPaneToggleTest` (the name and icon of each state, the dot, the click that does nothing
  while held), `QuickActionsChangesPaneTest`, `TripleVerticalSplitPanelTest`. The tab itself ran in a temporary harness on a
  scene with real clicks and keys against a demo repository: the button, the shortcut, the two panes folded apart and together,
  the focus after folding from the commit message field, a diff followed through the log with both folded, a merge that stopped
  at conflicts (held, then folded again after `git merge --abort`), and a comparison (held, then folded again).

**File history's selected commit (fork-only, `ui/FileHistorySelection.kt`, `viewmodels/FileHistoryCommits.kt`):**
`HistoryViewModel.selectedCommit` is the commit whose diff is shown. The list highlights its row
(`backgroundSelected`, as the log does), and `FileHistoryCommitStrip` above the diff names it: subject, short hash,
author, author date and time (see Dates, under Log), and "3 of 12".
- File history opens on the newest commit. ↑ and ↓ (`FileHistory`'s own `onKeyEvent`, which the tab's shortcuts let
  through) and the strip's chevrons call `selectAdjacentCommit`. The list keeps the row in view (`keepInView`, as the
  status pane's lists do), and a click on "3 of 12" scrolls it back to the middle (`showInMiddle`). A click on the hash
  copies it (`CopyableHash`, "Copied" for 2 s), as `CommitChanges`'s does.
- `selectCommit` cancels the previous commit's load and waits for it to end, so the last commit selected is the diff
  shown however fast the keys come. `GetDiffUseCase` turns a cancellation into `DiffNotFound`, so the load checks
  `ensureActive()` before it writes, or the diff would go blank until the next one loads. Another commit's diff starts
  at its top, as in the diff pane.

**File history's row menu (fork-only, upstream issues 149 and 146, 2026-10-20, `ui/context_menu/FileHistoryContextMenu.kt`,
`ui/FileHistoryRestore.kt`, `data/git/workspace/RestoreFileVersionGitAction.kt`):** a right-click on a row opens "Restore
this version of the file", a separator, "Copy commit hash" (the whole hash) and "Copy commit message" (the whole message,
trimmed). It acts on the row clicked, not on the selected commit. The row's subject and the strip's carry the whole
message as a tooltip (`forTooltip`: broken at 72 columns, 20 lines at most). Items and wording chosen with the user from
a mockup; "Copy file path" was left out, as it is the same for every row.
- **Restore writes the working file only:** `git --literal-pathspecs restore --source=<commit> --worktree -- <path>`, run
  in the tab's working tree (a linked worktree's own folder) through `GitCliRemoteCommand`, so a partial clone's
  download and Git LFS's filter get Leaf's credential dialogs, progress and Cancel. The index is untouched: staged
  changes stay staged and nothing new is staged, where `git checkout <commit> -- <path>` would stage it too. No JGit
  fallback: without a usable git it fails and changes nothing. A bare repository has no working tree, so
  `HistoryViewModel.canRestore` (from `GetWorktreeUseCase`) is false and the item isn't offered.
- **File history doesn't follow renames** (`GetFileCommitsAction` is `log().addPath`, which has no `FollowFilter`): the
  history of `new.txt` starts at the commit that renamed it, which has the file. The history of `old.txt` ends with
  that commit as its newest row, where `old.txt` doesn't exist. So the only rename case is that boundary row, which is
  the same as a commit that deleted the file.
- **The plan (`FileRestorePlanner`, `GetFileRestorePlanUseCase`):** before the dialog opens, `HistoryViewModel.planRestore`
  looks at what restoring would replace, and the restore looks again just before it runs (the dialog may have been open
  a while). The file as `git status --porcelain=v1 -z --no-renames --ignored=traditional` says (`currentFileOf`):
  missing, unchanged, staged only, unstaged changes, untracked or ignored; and whether it has staged changes. The
  dialog (`ConfirmableAction.RestoreFileVersion`, the generic `ConfirmActionDialog`, no "don't ask again") warns, in the
  red box, only where content is lost: unstaged changes, an untracked file, an ignored one. It always says that only
  the working file changes, and that staged changes stay staged, or that a missing file is created.
- **Refused before git runs** (`RestoreFileError`, the dialog shows the reason with a disabled Restore, and the action
  returns it too): the commit has no file at the path (`NotInCommit`: it deleted it or moved it, or the path is a
  folder or a submodule there; the item stays on that row, the dialog says why); the file has conflicts; a folder is
  where the file goes; a file or a link is where a folder of the path goes; a path outside the repository. Probed with
  git 2.54, plain `git restore --source` does none of this silently right: it deletes a folder at the path with its
  untracked files, replaces a file where a folder goes with the user's unsaved edits in it, and overwrites a conflicted
  file's markers, all with exit 0. A link at the path is replaced by the file and its target left alone, as git does.
  `git status` runs only when none of those applies, as git refuses a path beyond a link.
- **The working file waits aside while git runs** (`WorkingFileBackup`): `git restore` removes the file, or empties it,
  before it has the version it writes. A partial clone that can't download the blob left the file at 0 bytes, and a
  Git LFS smudge that failed (object missing, git-lfs not on PATH) left it deleted, whatever `filter.lfs.required` says,
  both with the user's unsaved work. So Leaf moves it into `<git dir>/leaf-restore/restore-<random>/` (a rename, so
  content, mode and link target are kept), runs git, and deletes the copy once git worked. When git fails, or the task
  is cancelled (in `NonCancellable`, so the file is back before the cancellation goes on), it deletes what git left
  and moves the original back. If that fails too, `RestoreFileError.GitFailed.keptAt` says where the original is. A
  file that wasn't there stays not there.
- **The result:** the task refreshes the status, even after a failure (`TaskType.RestoreFileVersion`, toast "File
  restored"). A failure is `RestoreFileError` or git's own message in `ErrorDialog` (HIGH). Success also sets
  `HistoryViewModel.restored`, which `RestoredVersionStrip` shows under the header until dismissed: "Restored to its
  version in e4f5a6b. The file is now changed in your working tree.", and "Show changes" closes file history and
  selects the uncommitted changes. File history covers the status pane, so a toast alone would be gone before the user
  could see the result. `RestoreFileVersionUseCase` returns the `Deferred` result (`executeLaunchAsync`).
- Not handled: a sparse checkout's path outside the cone is written anyway (git does too); `core.autocrlf` and other
  filters run as git runs them.
- Tests: `RestoreFileVersionGitActionTest` (each case against plain git on a copy of the repository: files' bytes and
  modes, status and index; the refusals; a linked worktree; a bare repository; a failing smudge filter, Cancel, Git LFS
  with the object missing, and a partial clone online and offline, where plain git is shown to delete or empty the
  file), `RestoringFileVersionTest` (a `TestTab`: the result, the refresh, the failure), `FileRestorePlanTest`,
  `FileHistoryTest` (the menu, the copies, the strip's hash), `HistoryViewModelTest`, and the dialog in
  `ConfirmActionDialogTest`. The view model's restore, with `restored`, ran on the real Dagger graph in a temporary
  harness (the `UseCaseExecutor` of a unit test can't refresh, and `RefreshDataUseCase` can't be mocked).

**File history's two versions (fork-only, step 7.3 of `docs/fork/compare.md`, 2026-10-22, `ui/FileHistoryVersions.kt`,
`viewmodels/FileHistoryCommits.kt`):** ⌘-click a second row (Ctrl-click elsewhere, read at the click as the log does), or
"Compare with selected (0101010)" in a row's menu, compares the file at two commits: the older row is A, the newer B.
- Both rows are highlighted, with an A or B badge at the end (`VersionRowBadge`). `FileVersionsStrip` replaces the commit
  strip ("A e4f5a6b subject → B 920d6ac subject · 4 commits apart", the View menu, swap, "Back to one commit (Esc)"), and
  `SideLabelsRow` (the comparison's full view's) names the diff's sides. The same version in both: "The file is the same
  in both versions."
- `HistoryViewModel.versions` holds `FileVersions` (A, B, and `before`, the commit selected when it started) next to the
  selected commit, which stays. `pickCommit` follows `versionPick`: with another commit selected, the two compare; on A
  or B, that side drops and the other is selected; elsewhere the row replaces B. `selectCommit` (a plain click) and the
  arrows (from A) end it; `endVersions` (close, Esc) selects `before`. The whitespace reload and `reloadDiff` (Try again)
  read the pair.
- Esc: the tab's handler sees it first (see Keys), so its file history branch calls `escapeHistory`, which leaves the two
  versions before it closes file history. The menu's item gives the focus back to file history afterwards.
- `GetFileDiffBetweenCommitsGitAction`: the path in both commits' trees (`TreeWalk`, `PathFilter`, `DiffEntry.scan`), as
  `git diff A B -- <path>`; null for the same version. Reads no blob.
- Tests: `GetFileDiffBetweenCommitsGitActionTest`, `FileHistoryCommitsTest`, `HistoryViewModelTest`, `FileHistoryTest`.

**A range of commits in the log (fork-only, 2026-10-23, step A2 of `docs/fork/squash-and-rebase.md`,
`domain/log/LogSelection.kt`, `repositoryopen/LogSelectionController.kt`, `ui/SelectedCommitsPane.kt`):** Shift-click
takes the rows between the selected commit and the click, and Shift+↑↓ moves the far end (the lead). ⌘-click
(Ctrl-click) stays the comparison's; with both keys held, Shift wins.
- `LogSelection` holds the anchor and the lead; the rows between come from the log as it is, so any rows can be in it,
  and which of them a rewrite can join is decided when the menu opens. While there's a range, the log's selection is the
  anchor, as a commit; a range from a branch or tag picked in the side panel starts from its commit.
- Anything else selected (a plain click, the side panel, ⌘-click, the uncommitted changes) ends it, as do Esc
  (`CloseableView.LOG_SELECTION`), the pane's ×, and a refresh that loses either end. The arrows without Shift move on
  from the lead. Shift-click from the uncommitted changes, or with nothing selected, is a click.
- The rows are drawn selected (`LocalSelectedCommits`). The right pane shows `SelectedCommitsPane` ("4 commits selected",
  their subjects and hashes), which closes the commit's diff. The menu on a selected row is the range's: "Squash N
  commits…", "Copy N commit hashes" (newest first) and "Clear selection".
- The controller's collectors read the log's current rows and selection, not the ones they were given: a value that a
  `StateFlow` conflated left a stale range (found by a 200-round stress test, `LogSelectionControllerTest`).
- Tests: `LogSelectionTest` (domain), `LogSelectionControllerTest`, `LogSelectionRowsTest`, `SelectedCommitsPaneTest`.

**Log keyboard (fork-only, 2026-10-20, `ui/log/LogKeyboard.kt`, `domain/log/LogNavigation.kt`):** the log's rows take
Up, Down, Page Up, Page Down, Home and End. Left and Right do nothing (decided with the user).
- **Rules** (`movedLogRow`, `movedLogSelection`, domain): rows are the uncommitted changes' row when shown (row 0), then
  the commits. The current row is the uncommitted changes, or the row of a selected commit, branch or tag; anything else
  (nothing, a review, an unloaded commit) is no row, and the first key then selects row 0 (End the last). No wrap: the
  selection stops at the ends. A page is the rows shown less one, at least 1.
- **View model** (`RepositoryOpenViewModel.moveLogSelection`): reads `selectedItem` and writes the new selection in the
  caller's thread, not in a launched coroutine. Key repeat outruns a recomposition, so a step worked out from what the
  view drew would repeat or skip rows, and launched writes could land out of order. It returns the row to bring into view.
  `selectCommit` and `selectUncommittedChanges` keep their `launch` and share their bodies with it (`applyCommitSelection`,
  `applyUncommittedChangesSelection`), so the search counter follows the arrows as it follows a click. The commit pane
  loads the last selection only (`flatMapLatest`), so holding a key queues no loads.
- **View:** `CommitsList` makes the list focusable (`focusRequester`, `onPreviewKeyEvent`), and a click on a row, or on
  the uncommitted changes' row, focuses it: until then the tab holds the focus and the keys do nothing, as with the
  changed-files lists. `KeyEvent.logMove()` takes bare keys only: Alt+arrows change the tab, and Shift, Ctrl and Cmd are
  left to other shortcuts. The tab's handler is above the list and doesn't use these keys, so its shortcuts still work.
  A key that can't move is consumed, so the list doesn't scroll under the selection.
- **Scrolling** (`bringRowIntoView`): the least that shows the row in full, a row at a time for stepping; a row out of
  view goes to the start (above) or the end (below), as pages, Home and End do. Not `scrollToCommit`, which puts the row
  at the top.
- **Search stays separate:** Enter and Shift+Enter step through matches and only scroll; the arrows select.
- Tests: `LogNavigationTest` (domain: the rules, the uncommitted row's offset, branches and tags, empty logs),
  `LogKeyboardTest` (the key mapping with each modifier, and the scroll in a `LazyColumn`). Not covered by a kept test:
  the view model method and the focus on click, which need the Dagger graph and a window. Three mutations (the scroll's
  sign, the modifier check, wrap-around) were each caught.

**The filter bar (fork-only, 2026-11-06, `ui/log/LogFilterBar.kt`):** a 36 dp bar above the column headers
(`LogFilterBar`): the branch filter, the search field, and at its end the columns button. Option A of four, chosen with
the user from a mockup: the three controls sat at the end of the Message column's header, where they read as column
headers and took its room (B moved them past the last column, C put each where it acts, D folded them into a View
menu).
- The header row (`GraphHeader`) has only the column titles and their dividers, and Message takes what's left.
- **The search field** (`LogSearchField`) is always there: "Search commits", with Ctrl+F (⌘F) at its end while it hasn't
  the focus, 320 dp at most after the branch filter, narrower in a narrow log. Typing searches (the first letter opens
  the search), and while the field has text it shows the counter, ↑, ↓ and ×; Enter and Shift+Enter step. Before, the
  search was a 56 dp row that a button in the header opened above it.
- **Ending it:** Esc (the tab's, through `CloseableView.LOG_SEARCH`, which the field adds when it takes the focus) and ×
  end the search, and the field empties and gives the focus to the log's list (`LogView` provides its requester as
  `LocalLogFocusRequester` to `CommitsList`), so the arrows go on. Leaving an empty field ends it too; `closeSearch`
  also takes `LOG_SEARCH` out, for a field that took the focus without searching, where Esc would first close nothing.
- **Ctrl+F (⌘F, `KeybindingOption.FIND`)** is in the tab's keys: `RepositoryOpenViewModel.focusLogSearch` emits
  `logSearchFocusRequests`, which the field collects, and a search that the field has is selected, to type another. It
  is the log's while the log has the focus, or nothing else can find; otherwise it opens the find strip of the diff, file
  history or blame (see Find, go to line and Select all in the diff and blame).
- Tests: `LogFilterBarTest` (the bar's order and widths at 900 and 360 px, typing, the counter and its buttons, the
  keys, an ended search, Ctrl+F, leaving the field, the shortcut's binding; PNGs with `LEAF_RENDER_DIR`). 9 mutations
  were each caught by a named test.

**Log search (fork-only changes, 2026-10-20; over the whole history since 2026-11-02):** the field is `LogSearchField`
(`ui/log/LogFilterBar.kt`, see The filter bar; upstream's `SearchFilter` row until 2026-11-06), over
`RepositoryOpenViewModel.logSearchFilterResults`: `LogSearch.SearchResults(hits, index, hasTerm, isSearching,
isCapped)`, where `hits` (`SearchHits`) are `SearchHit(hash, depth)` in the log's order, `index` is the counter's
number, starting at 1, and 0 means no result. `LogSearchController` (`repositoryopen/`, made by the view model, whose
`onSearchValueChanged`, `selectNextFilterCommit`, `selectPreviousFilterCommit` and `closeSearch` only call it) holds the
logic.
- **What builds it:** typing (`LogSearchController.search`; the newest term wins), in the two steps of The whole history,
  below. A refresh doesn't run it again, so the hits are those of the log as it was when the term was typed. An empty
  field is `hasTerm = false` (`SearchResults.NoTerm`): `matchingHashes` is then null and no row is dimmed. An empty list
  would make every row a non-match, and with the dim below the whole log faded as the bar opened.
- **Wrap-around:** `steppedSearchIndex` (`domain/log/SearchNavigation.kt`) gives the result after a step: next from the
  last goes to the first, previous from the first to the last, one result stays, none is 0, and an index outside the
  results counts as before the first (next) or after the last (previous). The down button and Enter step forward, the
  up button and Shift+Enter (`KeybindingOption.SEARCH_PREVIOUS_RESULT`) back, all through `LogSearchController.step`.
  - It writes with `MutableStateFlow.update`, so a step can't put an older list back over the results of a search typed
    meanwhile. That is by construction: a racing test can't tell it from a plain read and write, as the window is too
    narrow (tried).
  - It scrolls to the result even when the index didn't change, so with one result Enter brings the log back to it. With
    no result it does nothing.
- **A step scrolls, it doesn't select** (decided 2026-10-20: "mark only"). The commit pane stays on the user's own
  selection. `scrollToCommit` doesn't scroll when the row is on screen, so the mark below is the only sign of which
  result is current. A click on a match (`selectCommit`) moves the counter to it (`LogSearchController.commitSelected`).
- **Rows** (`ui/log/SearchMatchStyle.kt`): a non-match fades as a whole (`dimmedWhenNotMatching`: message, ref chips,
  avatars, author and date), to 45% in the dark theme and 55% in the light one, which leaves its text at about 4.5:1 and
  3.5:1. The graph isn't part of it, so its lines stay continuous. The old dim only changed the message and names to
  `onBackgroundSecondary`: in the dark theme 11.8:1 against a match's 19.2:1, too close to tell apart. The focused
  match (`SearchResults.focusedHit`, the counter's) has a 2 dp outline in the matches' bar colour
  (`outlinedWhenFocusedMatch`), which keeps the selection's fill visible inside it. Every match keeps its 4 dp bar. A row
  asks `matchingHashes`, a hash set that the copies of a result share (it was a list scanned for each row).
- **The whole history (upstream issue 277, 2026-11-02):** the search only filtered the commits that the log had loaded
  (2,000 at first, 500 more per page), so a commit further down was never found, and a term that only older commits
  matched said "0/0". Chosen with the user from two options: this one, and loading pages one after another until a
  match shows (no total, and a term that nothing matches would load the whole log). With the first hit opening at once,
  and the counter "1/12+".
  - **A term is answered twice** (`LogSearchController.run`). At once, the loaded commits are filtered, as always, and
    the first match scrolls into view. Then `SearchLogUseCase` walks the whole history, and its hits replace those, the
    counter keeping the commit that it pointed at (by hash). The counter reads "1/12+" while the walk runs
    (`isSearching`), "0/…" while it has found nothing, "1/2730" after, and a "+" also when the walk stopped at
    `MAX_SEARCH_HITS`. When the loaded commits had no match, the first hit that the walk finds opens at once: the log
    loads to it.
  - **The walk** (`FindCommitsGitAction`, `walkForHits`): JGit in process, on `Dispatchers.IO`, from the commits that the
    log starts from (`GetLogUseCase.logStart`, which `invoke` uses too) and sorted as the log is (`TOPO`, then commit
    time), so the hits come in the order of the rows and a hit's `depth` is about its row. It skips a stash's other
    parents as the log does. The test is `matchesLogSearch` (`domain/log/LogSearchMatch.kt`), the one that filters the
    loaded commits: the term, lower-cased, in the message, the author's or the committer's name, or anywhere in the
    hash; no email. Limits: `MAX_SEARCH_HITS` (10,000) and `MAX_SEARCH_DEPTH` (200,000 commits, as far as the log is
    allowed to load: 165 MB at about 0.85 KB a commit).
  - **Measured** (a TensorFlow clone, 199,582 commits, 1.28 GiB pack, JGit 7.7, git 2.54, a Mac with 48 GB): the walk
    takes 1.1 to 1.4 s whatever the term and its matches (3.3 s the first time, with a cold JVM and cache); `git log
    --grep` 1.5 to 2.6 s, and it can't match a hash's middle or OR a message and a name; one page of the existing log
    0.95 s, as its topological sort reads the whole history. This repository's 1,978 commits take 15 ms, git-cola's
    9,037 commits 43 ms. Reading the first commit of a topological walk reads the whole history, so a walk that a newer
    term cancels still takes its second on a big repository: it checks for cancellation at each commit after that, and
    starts only `SEARCH_DEBOUNCE` (120 ms) after the last letter, so a quick run of letters starts one. The answer from
    the loaded commits isn't delayed.
  - **A hit that the log hasn't loaded** is shown by `LoadLogUntilCommitUseCase(hash, maxCommits = MAX_SEARCH_DEPTH,
    expectedDepth = depth)`: its first step loads to the hit's depth plus 100, instead of the steps that double (about 8
    walks of a second each to reach 100,000 commits down on TensorFlow), and the doubling steps go on if the log's own
    order put the commit a little deeper (its pages start from the lanes that the page before left open). A hit that the
    log can't show (`NotReachable` or `LimitReached`, as after a branch moved since the walk) is dropped from the list,
    and the next is tried, three at most for a step. A step whose load ended after the counter moved on (a new term,
    another step, Esc) scrolls nowhere.
  - **The focus event** (`Log`): its collector used to restart each time the log's list changed, and an event sent
    while it did was lost. That is the moment a search sends one, as the log loaded the hit a moment before. It runs
    once now, and a focus waits (2 s at most) for the list that is drawn to have the commit.
  - **Nothing is left running:** the walk and the loading run in the view model's scope. A new term, `close()` (the
    ✕ and Esc, `CloseableView.LOG_SEARCH`) and closing the tab cancel them. A cancelled search can't write: its
    writes check that its job is active inside `update`, so closing the bar can't be undone by a walk that ends later.
    `JGit.provide` turns a cancellation into an error result, so the job checks for cancellation after the walk too,
    or the old term's failure would end the newer search's "+".
  - **From the real tab** (the Dagger graph in a temporary harness, a TensorFlow clone: 196,626 commits in the log's
    start commits): the first answer 24 ms after typing; "cuda" (2,675 hits) 1.6 s to the last hit, and 3 steps
    225 ms; the oldest commit ("Initial commit of TensorFlow", 196,625 down) 3.5 s from the last letter to the log
    scrolled to it (1.3 s the walk, then one load of all 196,626 commits); wrapping to a hit 196,597 down, which the log
    had loaded, 117 ms. In a 6,000-commit repository with the only match 5,200 down: 183 ms, the log loaded to 5,301.
  - **Not done:** the search doesn't run again when the log refreshes or the worktree switches, as before; it stops at
    the 200,000th commit; its results keep the hits as of the typing.
- Tests: `SearchNavigationTest` and `LogSearchMatchTest` (domain), `LogSearchTest` (the result and the counter's text),
  `LogSearchControllerTest` (the controller with a fake walk and fake loading, in the test's own `runBlocking`, so a
  coroutine left running hangs it: both answers, the counter keeping its commit, the first hit opening, wrap-around both
  ways and past the loaded commits, a new term, the debounce, closing, a step that is overtaken, a hit that can't be
  shown, a walk that fails or comes back as a failure when cancelled, no job left), `SearchingLogTest` (a `TestTab`
  on repositories of up to 8,000 commits made with `git fast-import`: hits on the last page, in order, with their
  depth, against the filter of the loaded commits, past merges where a hit's depth is its row, a stash's other parents,
  the limits, the walk cancelled at the next commit, loading to a depth in one step and with a depth that was too small),
  and `SearchMatchStyleTest` (pixels, both themes). The view model and the real `Log` ran through the Dagger graph in a
  temporary harness against a 6,000-commit demo and the TensorFlow clone (the numbers above, wrap both ways, a click, a
  term typed letter by letter, no match, closing while it walks, the tab closed during a search, the real `Log`
  scrolled to the hits).

**Parents in the commit details (fork-only, upstream issue 270, 2026-10-20):** `CommitFooter` lists the selected commit's
parents under the hash, one row each. It is the footer of `CommitChanges`, so it shows for a log commit and for a branch or
tag picked in the side panel. Worktree review and the file-history strip have views of their own and show none.
- **Rows** (`ui/ParentRows.kt`, what they show is `parentLinks` in `domain/log/ParentLinks.kt`): an arrow, the parent's number
  when the commit is a merge, its short hash and its subject, which is cut first. A parent that the log hasn't loaded has no
  subject ("Not loaded yet"). A root commit says "Root commit, no parent". A stash lists only its first parent, the commit it
  was made on: its others are the index and untracked commits, which the log skips (`commitsToSkip`). More than 4 parents
  show 3 and "Show N more parents", which opens the rest in place, 7.5 rows at most before it scrolls (the row cut in half
  says there are more), and closes when another commit is selected. Blank and repeated hashes are left out.
- **Height:** the footer is `heightIn(min = 72.dp)`, so a commit with one parent or none is as tall as before, and a merge
  adds 20 dp (a row is 22 dp, a line of the footer's own text 16). A row's text has about 22 characters at the pane's default
  330 dp, so the row texts are short ("Not loaded yet", "Not in the next 25,000") and the explanations are in the tooltips. The
  first wording, "Not loaded yet, click to load it", showed as "Not loaded yet, click t…" in the render.
- **A click selects the parent** in the log (`selectCommit(…, scrollToItem = true)`, which scrolls unless the row is on
  screen). The row's menu has "Select in the log" and "Copy commit hash". `CommitParentsController` (`repositoryopen/`, made by
  `RepositoryOpenViewModel`, exposed as `commitParentsState`) holds it all: the rows from the selected commit and the
  loaded log, what a click is doing (`ParentJump`) and whether the hidden rows are open. Selecting another commit ends both.
- **A parent older than the loaded log** starts `LoadLogUntilCommitUseCase`. It loads the log further as paging does: a
  page (500) first, then twice as many at each step, at most 25,000 more commits. It ends as `Found`, `NotReachable` (the log
  ran out: no branch, tag, stash or other worktree's HEAD reaches the commit), `LimitReached` or `LogUnavailable`. The row shows a spinner and
  "Looking, click to stop", and a second click, or selecting another commit, stops it when the running step ends, as a walk
  can't be stopped inside. Any other result stays on the row, amber, until another commit is selected: a toast would be
  gone before it was read. A click on that row tries again, and after `LimitReached` goes 25,000 further.
- **Selecting waits for the log's state.** The controller selects a found parent only once `logState` has it: `Log` scrolls
  with the list it had when the selection changed, and a selection that comes first scrolls nowhere.
- **Why steps that double:** the log's walk is `RevSort.TOPO`, which costs about the whole history at each page, whatever
  the page holds. A probe on 66,000 commits with merges: 155 ms for a page of 500, 190 ms for a step of 10,000. So the
  number of steps matters more than their size, and a parent just past the loaded log costs one page.
- Tests: `ParentLinksTest`; `LoadingLogUntilCommitTest` (data: repositories of up to 5,200 commits, made with
  `git fast-import` through `TestGitCli.runWithInput`); `CommitParentsControllerTest` (the search is a fake there);
  `CommitFooterParentsTest` (rendered at 330 px, with PNGs of every state in both themes when `LEAF_RENDER_DIR` is set). The
  view model ran against the real Dagger graph in a temporary harness, which also checked that the real `Log` scrolls to a
  parent that had to be loaded.

## Syntax highlighting

Fork-only, 2026-10-23 to 2026-10-26 (`docs/fork/syntax-highlighting.md`): code in the diff pane (unified and split, file
history, a comparison's full view), blame and the conflict resolver's rows and editor is coloured with TextMate
grammars, the format of VS Code, GitHub and shiki. Each version of a file is coloured whole, once, in the background:
the text shows at once and its colours follow. Upstream's highlighter, a keyword list a line in 17 languages
(`ui/diff/syntax_highlighter/`), was removed on 2026-10-26.

- **Grammars:** Leaf ships 82 of shiki's grammars (`textmate/GRAMMARS.md`, copied by
  `textmate/tools/grammars/copy.mjs` with their licences), which `ShippedGrammars` (`dev.app.leaf.textmate`) loads.
  `domain`'s `highlighting/Languages.kt` maps a file's name, extension or `#!` line to one (step 2).
- **The engine's tests:** `ShippedGrammarsConformanceTest` compares a sample per language with vscode-textmate's
  tokens, which `textmate/tools/conformance/` makes (Node.js); `GoldenSnapshotTest` does the same for kotlin-textmate's
  goldens.
- **The highlighter:** `TextMateHighlighter` (`data/highlighting/`, an app singleton behind `IHighlightTextAction` and
  `HighlightTextUseCase`, step 3) colours a text on two threads of its own. A `Grammar` isn't thread-safe, so each
  thread compiles its own, in a registry of its own (the 12 it used last); compiled patterns are shared
  (`CompiledPatterns`). It keeps results by grammar and content (32 MB), stops at 2 s a text and 10,000 characters a
  line, and checks for cancellation before each line. `domain`'s `highlighting/SyntaxCategories.kt` gives a token's
  scopes their category (section 4.2 of the plan), and `HighlightedText` keeps the spans, three ints each.
- **The diff's colours** (step 5, 2026-10-26): `RepositoryOpenViewModel` and `HistoryViewModel` show each diff to a
  `DiffHighlightsLoader` (`viewmodels/`) before the view gets it, which colours its two versions in the background
  (`HighlightTextUseCase` with the hunks' `RawText`, decoded a line at a time as the diff decodes them) and exposes
  them as `diffHighlights`, a `HighlightedVersions` found by the `RawText` instance. A version with a coloured
  version's path and bytes takes its colours at once, so a diff loaded again by a refresh doesn't flash plain; the
  diff before stays, as the view may still draw it. `DiffPane` provides `LocalDiffHighlights` (`ui/diff/DiffSyntax.kt`)
  and file history passes them to `HistoryContentLoaded`.
  - A removed line takes the old version's spans, an added or a context line the new one's, and a context line on the
    split diff's old side the old one's, unless the diff ignored whitespace (`DiffHighlights.spansOf`).
  - `formatDiff` maps a span's offsets onto the text as drawn (`drawnOffsets`: a tab is four characters, a piece's
    line ending none), up to `MAX_HIGHLIGHTED_LINE_CHARACTERS`, under the word highlights. A word diff that isn't cut
    from the line's own text draws plain (`spansFit`).
  - Tests: `FormatDiffTest`, `DiffSyntaxTest` (rendered, with the real highlighter), `DiffHighlightsTest`,
    `HighlightTextUseCaseTest`, `DiffHighlightsLoaderTest`, `HistoryViewModelTest`. View model tests that build
    `HistoryViewModel` give it `HighlightTextUseCase(NoHighlights)`.
- **Blame's and the conflict resolver's colours** (step 6, 2026-10-26): blame colours the file once, after it loads
  (`BlameState.Loaded.highlighted`, kept for the blame that is still shown), and each line takes its spans
  (`colouredLine`, `ui/diff/DiffSyntax.kt`).
  - The resolver keeps its colours in `ConflictResolverState.syntax`, a `HighlightedVersions` that its cells look up
    by their `RawText` (`spansOf(cell.text, cell.line)`), passed down the layouts as a parameter in place of the file's
    path. The view model colours the base, ours and theirs when the file loads, and lines typed (`typedLines`) after
    ours' lines before their part (`textBefore`, `HighlightTextUseCase.inContext`), so that a part that starts in a
    comment is coloured as one. It keeps them until another file loads.
  - The field (`ResolverEdit.syntax`, an `EditorSyntax`) starts from the rows' colours (`editStartSyntax`), so it
    doesn't go plain, and is coloured again 80 ms after each change (`EDIT_COLOURING_DELAY`), after the same lines.
    Until then, `EditorColours` gives the lines that didn't change their colours, and the line typed in those of its
    characters before the change (`spansFor`). Finishing puts the field's colours on the lines typed in the same state
    as the merge that has them, and colours them again when the field's were of an earlier text.
  - Tests: `ResolverSyntaxTest` (domain), `HighlightTextUseCaseTest`, `EditorColoursTest`, `ResolverSyntaxColoursTest`
    (the rows in both layouts, rendered with the real highlighter), `ConflictResolverColouringTest` (the view model,
    built from its use cases), `BlameSyntaxTest`, and the field's colours in `ConflictResolverTest`.
- **Colours:** nine, one per `SyntaxCategory`, which every style sets, and the Code colours setting (Leaf, VS Code,
  IntelliJ): see Styles, Syntax colours, under Conventions, Settings.
- **A demo for a manual run:** `textmate/tools/demo/make-demo.sh [folder]` (`/tmp/leaf-syntax-demo` unless given) makes
  a repository with a file in each shipped language, from the conformance samples, in commits whose diffs add, take out
  and change lines in every file, and a merge stopped at conflicts in four of them. It makes the folder again on each
  run, and touches nothing but a folder that it made.
- **Not done** (section 7 of the plan): a language from `.gitattributes` (`linguist-language`), grammars that a user
  adds, and colouring the commit message field with git's commit grammar.

## Refresh

**The watcher (fork-only, `data/.../git/FileChangesWatcher.kt`):** the JDK's `WatchService`, since 2026-10-15. Upstream
moved the watcher to Rust (notify) in 2023 because Java's polled on macOS. JetBrains' JDK, which runs Leaf (packaged,
and in dev runs from IntelliJ's runtime), watches with FSEvents there (`sun.nio.fs.MacOSXWatchService`) and reports a
change about 200 ms after it. Linux uses inotify, Windows ReadDirectoryChangesW. Other JDKs poll on macOS.
- `observeEvents()` is a **blocking** loop (`poll` with a 500 ms timeout, `BATCH_TIME_MS`) on a single-thread view of
  `Dispatchers.IO` per watch (`flowOn`). It used to run on the tab's `Dispatchers.Default`, one thread per loaded tab,
  so with as many tabs as cores nothing else on Default ran.
- It batches created, modified and deleted paths, and reports them once 500 ms pass without events, or every 500 ms
  while they keep coming. A path created and deleted within one batch (a temporary file) is left out. JBR itself
  delivers events about every 500 ms.
- `FileChanged` and `FileType` are in `domain/models/FileChanged.kt` (they were uniffi records). `DIRECTORY` is a
  folder created, or a watched folder deleted: the watch checks the disk, or its keys, since `WatchService` doesn't say.
- A folder's own "modified" event is left out: its time changes with its entries, and JBR reports that when it lists
  the folder above (Windows too). What changed in it comes from its own registration, if it has one. Found in a dev
  run: after a commit, the next change in the working tree's root reported `.git` too, which refreshed ALL.
- **Recursive folders:** one registration with `ExtendedWatchEventModifier.FILE_TREE` where the JDK has it (JBR's macOS
  watcher, Windows). Elsewhere (Linux, and macOS JDKs that poll) each folder has a registration, and the watch adds
  the folders created there itself. Files written into a new folder before its registration go unreported, but the
  folder's creation is a change. A folder under a `FILE_TREE` registration isn't registered again on its own: JBR
  would drop `FILE_TREE`, and the use case does that to `worktrees` once git creates it.
- **`OVERFLOW`:** the JDK keeps 512 events per folder until they're taken, then drops them, and JBR does it for any
  large change in one folder at once (600 files written together). The watch reports `WatcherEvent.ChangesLost`, and
  the use case watches the working tree's folders again, and refreshes ALL unless a task runs or just ran.
- Each watch has its own watcher (`ObserveRepositoryToRefreshUseCase` takes a `Provider`), which closes its watch
  service when the watch ends. A cancelled watch stops within 500 ms; `close()` ends it at once. A folder that can't
  be watched (missing, or past Linux's inotify limits) is logged, and the watch goes on.
- Tests: `FileChangesWatcherTest` runs it on the machine's JDK, with and without `FILE_TREE` (`watchesTrees`), and
  `RefreshingOnChangesTest` runs a `TestTab` with it: an edit, a commit from a terminal, a change in another worktree.

**`domain/.../usecases/ObserveRepositoryToRefreshUseCase.kt`:**
- What it watches:
  - the working-tree root and the non-ignored folders under it (`workingTreeWatchPlan`, `domain/refresh/`). Fork-only
    (2026-10-19): a folder with no ignored folder, `.git` or linked worktree under it is one recursive registration,
    and only a folder that has one is watched alone, followed by the folders in it. macOS gives the JDK's watch service
    one FSEvents stream per registration, and past about 250 streams in all, shared by every tab and process, new
    ones silently deliver nothing: with a registration per folder, the 474 folders of one repository left a file
    created in a late one unreported until Cmd+R. The same plan runs for each folder created later
    (`updateWatchedDirectories`). Links aren't followed. A `getStatus` that fails leaves the working tree unwatched
    (logged), as the ignored folders aren't known. `RefreshingOnChangesTest` has the 300-folder case with the app's
    watcher.
  - **Following the ignored folders (2026-10-19, `WorkingTreeWatches`, `domain/refresh/`):** a folder that is watched
    with everything under it can't leave one out, so a folder that git starts to ignore later stayed watched, and each
    file a build wrote in it refreshed the tab, until the tab opened again. That is a rule added in Leaf (Ignore…) or in
    an editor, in `info/exclude` or the global list, and a folder that a build makes in a clean one (`target/`).
    `WorkingTreeWatches` keeps what the watcher was given for the working tree, and the use case passes it each status
    that the tab loads (`onStatus`, from `RepositoryDataRepository.status`): when the folders among its `ignored` paths
    aren't the ones the registrations were planned for, it plans the whole tree again. A registration that the new plan
    lacks, or has the other way (alone or as a whole), is removed first, so that no change is delivered twice and no
    registration counts against macOS's limit for nothing, then every folder of the plan is added: watching again
    changes nothing, and brings back a folder that was deleted and made again. A folder whose rule is removed is
    watched again, as one registration where it can. Ignored files don't count, only folders (a stat each, once the
    status's paths differ from the last). A status that arrives before the first plan is applied after it. A folder
    created under a registration for everything gets none of its own. `unwatch` takes the folders under a deleted one
    too. Tests: `WorkingTreeWatchesTest` (a fake watcher that keeps what it's given as the app's does), the real
    watcher with and without `FILE_TREE` in `FileChangesWatcherTest`, and `RefreshingOnChangesTest` (Leaf's Ignore, and
    a build folder).
  - **The limit notice (2026-10-19):** `WatchRegistrations` (app singleton, `domain/refresh/`) counts the keys of every
    `FileChangesWatcher` (`update` after each add or remove, `release` on close). On macOS, from `WATCH_WARNING_AT`
    (200, as other apps share the system's ~250) its `warning` flow gives a `WatchUsage`, which
    `RepositoryOpenViewModel.watchWarning` passes to `BottomInfoBar`'s amber `WatchLimitNotice` chip ("File watching
    near its limit", the count and the tab count in its tooltip). It is in every tab and goes when the count drops.
    The crossing is logged in both directions. It's a count, not a detection: macOS reports no failed stream. Not
    built: a hard limit where new tabs refresh on a timer instead. Fork-only: except the folders of
    the repository's linked worktrees inside it, such as agents' `.claude/worktrees/<name>`
    (`WatchedRepository.isLinkedWorktreeFolder`: a `.git` file that points into `<common git dir>/worktrees/`).
    Every file that an agent or its build wrote there used to refresh the tab's status and log, unless a gitignore
    covered the folder. Submodules' `.git` files point into `modules/`, so they're still watched;
  - the git dir, non-recursive;
  - `<gitdir>/refs` and `<gitdir>/modules`, recursive;
  - fork-only: `<common git dir>/worktrees`, recursive, added once git creates it (with the first linked worktree).
    For a linked worktree, also the common git dir, non-recursive, and its `refs`, recursive.
- What a batch of changes triggers comes from `WatchedRepository` (fork-only, `domain/.../refresh/`), by the most
  important change in it:
  - ALL for the tab's git dir, and in a linked worktree for the shared `refs/`, `packed-refs` and `config`;
  - `STATUS + LOG + REPO_STATE` for anything else, the working tree (which refreshes the worktree list too);
  - `LOG + WORKTREES` for another worktree's `HEAD` (`OTHER_WORKTREE_HEAD`), and for a worktree's git dir created or
    removed (a direct child of `<common>/worktrees/`, since on Linux the files of a new folder can go unreported before it
    is watched), and in a linked worktree for the main worktree's `HEAD`: the log starts from a detached HEAD's commit
    (see What the log starts from). Not `logs/HEAD`, `HEAD.lock`, `ORIG_HEAD` or `index`;
  - WORKTREES for anything else in another worktree's git dir under `<common>/worktrees/`, and in a linked worktree for
    the main worktree's other files in the common git dir (`index`, …);
  - nothing for Leaf's `leaf` file (and `leaf.lock`) and JGit's `.probe-` files in either git dir, for any worktree's
    `LEAF_COMMIT_DRAFT` and `rebase-merge/leaf-amend-message-<commit>`, which a tab saves a second after each edit, for
    anything in any worktree's `leaf-discarded` folder (see Undo of a discard), or for `COMMIT_EDITMSG`, `MERGE_MSG` and
    `SQUASH_MSG` in the tab's git dir.

  Paths are compared as given and as real paths (macOS reports `/private/var/...`), and a folder only contains what
  is under it with a separator. The old `startsWith(gitDir)` also matched `.gitignore` and `.github/`, which
  refreshed everything.
- WORKTREES, with or without the log, goes through `WorktreeChangesRefresher`: right away, then at most once every 2 s
  while changes keep coming. An agent that runs git rewrites its worktree's index all the time, and each refresh runs git
  in every worktree. `onChanged(includesLog = true)` (a HEAD that moved) makes the next refresh a LOG one, which lists the
  worktrees again after it, so it costs no second refresh; the flag is kept until a refresh takes it, so index churn after
  a HEAD change doesn't lose it, and index churn alone never refreshes the log (300 index events: no log refresh; 300 HEAD
  events: one per gap, `OtherWorktreeHeadsInLogTest`).
- Refreshes are dropped (not deferred) while a task runs and for 1.5 s after one. Fork-only: the watch still follows
  the folders that each batch creates or deletes, and watches the working tree again after lost changes. Before, a
  folder created by Leaf's own checkout, merge or pull, or in the 1.5 s after one, was never watched, and deleted
  folders were only unwatched in a batch that also created one. `RefreshingOnChangesTest` checks them with a
  `RecordingFileChangesWatcher`, and that nothing refreshes while the task runs.
- Fork-only: the use case is `@TabScope` and keeps its watch's job. `invoke()` stops the previous watch first, and
  `stop()` cancels it before a switch to another worktree. The cancelled watch notices within 500 ms
  (`BATCH_TIME_MS`) and closes its own watcher, so the new watch doesn't wait for it. Closing the tab cancels the
  tab's scope, which ends the watch too.

**Taking turns (fork-only, `domain/DataRefreshRunner.kt`):** a tab's refreshes run one at a time.
- `RefreshDataUseCase` runs them through the tab's `DataRefreshRunner`. A call made while a refresh runs waits; calls
  made while one waits add their `DataToRefresh` to its refresh and return at once, so a burst of changes queues one
  refresh at most. Its job then ends before its data is refreshed.
- Before, every call ran at once. While an agent wrote in the tab's worktree, the watcher's refreshes overlapped: two
  walks of the log shared the tab's `GraphLogGenerator`, whose lanes aren't thread-safe, and the older result could
  land last.
- Loading more commits (`IncreaseLogCountUseCase`) runs between refreshes (`runAlone`), as it adds to the log they
  replace.
- The worktree list stays outside: it has its own runner, and a call for WORKTREES alone skips this one.
- The status itself is read one at a time per tab (`GetStatusGitAction`'s mutex, 2026-11-09): the file watcher reads it
  on its own, when it starts and when folders appear, besides the refreshes.

**Polling (fork-only):** nothing watches the other worktrees' working trees, so what an agent changes in their files
shows up through `PollWorktreesUseCase` (`worktreePollTicks` in `refresh/WorktreesPolling.kt`).
- It refreshes the worktree list every `AppConfig.WorktreesRefreshInterval` seconds (Settings → Git → Worktrees:
  never, 5, 10 by default, 30 or 60; never less than 2 s, whatever the settings file says) while
  `WorktreesVisibility.isShown`: the tab is selected, its side panel shows the Worktrees section expanded, and the
  window isn't minimized. Also while another app has the focus, as agents run in a terminal next to Leaf.
- `SidePanel` reports it to `RepositoryOpenViewModel.onWorktreesVisibilityChanged`, with
  `LocalWindowInfo.isWindowFocused` and the fork-only `LocalWindowMinimized` (provided in `App.kt`). Only the selected
  tab's content is composed, so the other tabs don't poll.
- A refresh comes an interval after the list's last one, whatever ran it (`ConflatedRunner.lastRunEndedAt`), so
  right away when the list is older, as after switching back to the tab. When the window gets the focus while the
  list is shown, it refreshes right away, unless it did in the last second.
- None while an operation runs: the operation refreshes what it changed.
- The section keeps the old list while a refresh runs, and an equal list doesn't recompose anything. In a test
  repository with four worktrees, a refresh took 80 to 150 ms.

**No other refresh on window focus.** Manual refresh is F5 / Ctrl+R, which becomes Cmd+R on macOS
(`keybindings/Keybinding.kt`).

## Conventions

**Code style:**
- Kotlin official style (`kotlin.code.style=official`), 4-space indent.
- Classes are named `XUseCase`, `IXGitAction` / `XGitAction`, `XViewModel`.
- Composables are PascalCase. Side panel sections are lowerCamel `LazyListScope` extensions. Callbacks are `onXxx`.
- **Kotlin block comments nest.** `refs/heads/*` in a KDoc or a comment opens a comment inside it, and the rest of the
  file is comment until a second `*/`. The compiler then reports something far away (KSP said that an action "could
  not be resolved"). Write the pattern in a string, or leave the `/*` out of comments.

**Licensing:**
- New files written for Leaf start with these two lines, then a blank line:
  `// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev` and `// SPDX-License-Identifier: AGPL-3.0-only`.
- Files that come from upstream stay GPL-3.0-only and get no header, even when the fork edits them.
- The AGPL text is in `LICENSES/AGPL-3.0-only.txt` and the GPL text in `LICENSE`. README's License section explains
  the split, and its "Name and logo" section keeps the Leaf name and logo out of both licenses.

**Resources:**
- Strings go in Compose resources (`app/src/main/composeResources/values/strings.xml`) with area-prefixed snake_case
  keys (`side_pane_*`, `branch_context_menu_*`, `settings_*`). Some older UI still hardcodes strings; prefer resources
  for new UI.
- Icons are SVGs in `app/src/main/composeResources/drawable/`, loaded with `painterResource(Res.drawable.x)`, usually
  at 16 dp.

**Logging:** `printLog` / `printDebug` / `printError(TAG, ...)`, with `private const val TAG = "ClassName"`.
`printError` takes any `Throwable` (fork-only), and the log file gets its stack trace.
- Each run starts its log with what it runs on (fork-only, 2026-11-09, `runtimeDescription`): Leaf's version, the system
  with its version and CPU, and the Java runtime, for bug reports that attach `leaf.log`.
- **Errors that nothing catches (fork-only, 2026-11-06, `UncaughtErrors.kt`):** they go to `leaf.log` with their stack
  traces, under the tag `UncaughtErrors`, then on as before. A packaged Leaf has no console, so they went nowhere.
  - **In the window** (composition, layout, drawing, input): `App.kt` provides `LoggingWindowExceptionHandlerFactory` as
    `LocalWindowExceptionHandlerFactory` around `Window`. It logs, then hands the error to Compose's
    `DefaultWindowExceptionHandlerFactory`, which shows the error's message alone in a dialog, then sends the window a
    close request, so Leaf quits as when its window is closed. On 2026-11-06 an installed Leaf quit that way after
    "RootNodeOwner is already disposed" (Compose closed a popup's or a dialog's layer twice), with nothing in its log.
  - **On any other thread,** coroutines that a throw escapes included: `App.start` calls `logUncaughtErrors()` right
    after `initLogging()`. It sets the default uncaught exception handler, which logs, then calls the handler that was
    there before, or prints the error to stderr as the JVM does without one.
  - Tests: `UncaughtErrorsTest` (both handlers, the order, logging that fails, the stack trace in the log file's layout,
    a thread and a coroutine once installed). 7 mutations were each caught by a named test. Not covered by a kept
    test: the provider around `Window`, which needs a real window. Compose's `Window` reads the local when it creates
    its `ComposeWindow` (ui-desktop 1.12.1).

**Deleting files:** never use Kotlin's `File.deleteRecursively`, or a delete built on `File.walk`. They follow symbolic
links to folders, even when called on the link itself, and delete the files in the folder that a link points to,
possibly outside the repository. Use JGit's `FileUtils.delete(file, FileUtils.RECURSIVE or FileUtils.SKIP_MISSING)`,
which deletes a link as a link, and add `FileUtils.IGNORE_ERRORS` for a best-effort cleanup. Without that flag it throws
`IOException` at the first file it can't remove.

**Settings:**
- Chain: `AppConfig` (domain model) → `AppSettingsRepository` → `DataStoreAppSettingsRepository` →
  `AppSettingsService` (defaults) → `SettingsViewModel` / `SettingsDialog.kt`.
- Each row of `SettingsDialog` gives its title and subtitle (`FieldTitles`) `weight(1f)`, so a long subtitle wraps
  and the control keeps its room. Before, the subtitle took the whole row and hid the control (`SettingsRowsTest`).
- **Subtitles in the secondary text colour (fork-only, 2026-11-12, item 13 of `docs/fork/upstream-sync-2026-11.md`):**
  `FieldTitles` draws the subtitle in `onBackgroundSecondary` and the title in `onBackground`, both at 60% in a
  greyed-out row. Until then the subtitle had the text colour, as strong as the title. Every row's subtitle goes through
  `FieldTitles` (the font, Scale, Text size and Linux title bar rows, and the style gallery's), so nothing else changed.
  - Chosen with the user from renders over the text colour at 70%, which held 5.3 : 1 or more in five built-in styles
    but 2.7 : 1 in Solarized light and 3.1 : 1 in Solarized dark. Secondary text on `surface` (`StyleSlot.PANELS`) is
    one of the styles' contrast checks: 6.5 : 1 or more in the built-in styles but Solarized (5.2 light, 4.5 dark).
  - Solarized's secondary text (#516770) is darker than its text (#586E75) on the light side, so its subtitles look as
    they did. The title's weight and size still set it apart.
  - Tests: `SettingsSubtitlesTest` (the subtitle's and title's pixels in every built-in style and theme, the contrast,
    a greyed-out row, the Appearance page's rows, the Linux title bar's row). Putting the text colour back failed all
    four tests.
- DataStore keeps them in `user_prefs.json` (`getPreferencesPath()`), written by `JsonPreferencesSerializer`. Each
  key stores its type and value. A damaged file is logged and replaced with the defaults.
- `TerminalPath` is the closest precedent for a "git executable path" setting.
- **"Cache credentials in memory"** (Settings → Authentication) covers SSH key passphrases too since 2026-11-12, when it
  lost "HTTP" from its name; its key is unchanged. See Caching credentials, under Remote operations.
- **Removed (2026-10-10):** the proxy settings and "Do not verify SSL security". Neither was ever applied: the code that
  set the JVM's proxy was commented out, and the SSL switch wrote the credential cache setting while nothing read
  `verify_ssl`. git's own `http.proxy` and `http.sslVerify` apply to the git commands Leaf runs, and since 2026-11-12
  to Leaf's own HTTP requests (see Leaf's own requests through a proxy, under Remote operations).
  `RemovedSettingsMigration` deletes their keys from `user_prefs.json`, the plain-text proxy password included. A
  setting removed later goes into `REMOVED_SETTINGS`.
- **The System theme (fork-only, upstream issue 309, 2026-10-20):** Settings → Appearance → Theme is Light, Dark or
  System (Custom, a JSON custom theme, was removed on 2026-10-22: see Styles). System follows the operating system's
  light or dark setting and changes with it while Leaf is open.
  - `AppTheme` is the only place that turns the choice into colours. `Theme.resolved(systemIsDark)`
    (`domain/models/ui/ThemeResolution.kt`) makes System Dark or Light, and the other themes stay as they are. AppTheme
    reads `isSystemInDarkTheme()` only while System is selected, as its `systemIsDark` parameter, which tests pass.
    Everything else asks `MaterialTheme.colors.isLight` / `isDark` or the `appTheme` flow, so it follows without
    knowing about System.
  - **How it follows (Compose Desktop 1.12.1, read from the jars):** `isSystemInDarkTheme()` changes only because
    Compose asks skiko for the setting once a second (`DesktopComposeUiFlags.pollSystemTheme`, an experimental flag).
    Compose ships it on for macOS and Windows and off for Linux, where the setting is read once at startup.
    `followSystemThemeOnLinux()` (`theme/SystemThemePolling.kt`, called from `main`) turns it on there.
    `SystemThemePollingTest` fails if a Compose update changes which systems poll.
  - **Where it was tried:** macOS, with the system flipped by hand while the window was watched (see
    `docs/fork/CHANGELOG.md`). Windows is Compose's own default and Linux's flag is a guess: it depends on what skiko's
    Linux detection reads, and a setting it can't read (`UNKNOWN`) counts as light. Look at both before calling the
    System theme done there.
  - The macOS title bar follows the system whatever the choice (`-Dapple.awt.application.appearance=system` in the
    packaged app, and the default in a dev run), so Light or Dark can differ from it. System makes them agree.
  - Stored as `theme`: `light`, `dark` or `system` (`custom` reads as no choice since 2026-10-22). **An unknown value
    reads as no choice** (fork-only, `ThemeMapper`), so `DEFAULT_THEME` applies. It used to throw inside the settings
    flow, which `App.start` reads at launch, so a Leaf from before 2026-10-20 doesn't start on a file that says
    `system`: after a downgrade, delete the `theme` key from `user_prefs.json`.
  - The default is still Dark, for a new install too. Someone who never chose has no `theme` key, like a new install,
    so making System the default would turn their Dark into whatever their system says.
  - Tests: `ThemeResolutionTest`, `ThemeSettingTest` (the mapper and a real settings file: a restart, an unknown value),
    `AppThemeSystemTest` (a flipping system setting in `AppTheme`, and that every theme is in the drop-down),
    `SystemThemePollingTest`.
- **Styles (fork-only, 2026-10-22, `docs/fork/custom-styles.md`, `domain/styles/`, `theme/styles/`, `ui/styles/`):**
  Settings → Appearance → Style is a library of styles, under Theme. A style has a light and a dark side and sets every
  colour Leaf draws with: the scheme, the roles below and the graph's six lanes. Built in: Tonal (the default, a new
  install's too), Classic (Leaf's look until 2026-10-21), Quiet, Solarized, Teal and Leaf (2026-11-05), which can be
  duplicated, not changed. The user's own are JSON files. It replaced the JSON custom theme (Theme's Custom, removed
  2026-10-22, with no migration: `custom_theme` is in `REMOVED_SETTINGS`, and a stored `custom` theme reads as Dark).
  Chosen with the user on the Claude Design project `5fe7f140-cd30-47ab-a95a-1994cadae8d9`: the "Leaf Colours" board
  (turn 1: Classic 1a, Tonal 1d, Quiet 1f, muted lanes 1g; chosen on 2026-10-21 as Classic's button blue #0070D8 and red
  #C93838, OKLCH chroma 0.18, were too bright next to the diff tints, 0.02 to 0.03), "Custom Style" (turn 2: 2a with
  2b's table, the palette) and "Style Library" (turn 3: gallery 3b, editor 3c, Solarized).
  - **The model** (`domain/styles/`): `StyleDefinition(id, name, look: AccentStyle, light, dark)`, a side being
    `StyleSide(seeds: StyleSeeds, setByHand: Map<StyleSlot, Int>)` and the seeds Background, Accent, Danger, Warning and
    Success (ARGB ints, so domain needs no Compose), and an optional Frame (see The window's frame, below). `StyleSlot`
    has 71 colours with stable file keys (`background`, `mainAction.fill`, `lane3`, …): `ColorsScheme`'s 26 (`primary`
    and `onPrimary` are Main action's), the roles' 26, six lanes, and since 2026-10-25 six more syntax colours, which
    with the scheme's keyword, annotation and comment make the group Syntax (`StyleSlot.SYNTAX`, see Syntax colours
    below), and since 2026-11-05 seven for the window's frame, the group Window frame. `BuiltInStyles` holds the six, in
    Settings' order; the looks' ids (`tonal`, `classic`, `quiet`) are what `accent_style` held before, so an old choice
    still reads.
  - **Working a side out** (`resolveStyleSide`, `theme/styles/StyleDerivation.kt`, into a `StylePalette` that gives the
    `ColorsScheme`, the `StyleColors` and the lanes): each colour not set by hand starts as its look's
    (`StylePalette.template(look, isLight)`: `lightTheme.styled(look)` or `darkTheme`'s, `styleColorsFor` and
    `lanesOf(look)`) and follows one seed or none (`slotRule`, `Follow`): Background moves surfaces in OKLab (text keeps
    its lightness and half the tint); Accent, Danger, Warning and Success keep the look's lightness and take the seed's
    hue and chroma (`StyleShifts` in `domain/styles/StyleColorMath.kt`, with the OKLab, OKLCH, gamut and WCAG maths). A
    colour whose seed is the look's own keeps the look's value exactly, so Classic, Tonal and Quiet give their colours
    by construction (a test compares every colour), and a copy of one whose Accent changes moves everything that follows
    Accent.
    - A mid-tone background is first lightened (light side) or darkened (dark side) until black or white holds 4.5 : 1,
      plus 0.3, on every surface that follows it (`fittedBackground`).
    - Then `contrastChecks(look)`: the strips' text and buttons, text and secondary text on every surface and on the
      diff's lines, each button's label on every surface it sits on, links, and the warning icon (3 : 1, not in
      Classic). A check that fails moves its first mover that isn't set by hand (never the background) by as little
      lightness as holds it (`StyleColorMath.movedForContrast`), round after round until nothing moves (`MAX_ROUNDS`).
      Text moves before the surface under it; the surface moves when the text can't, as when it was set by hand. A fill
      or a surface moves only away from what's on it (`towards`), so a light panel under grey text gets lighter, never
      dark. What moved is a `StyleAdjustment`, and a check that colours set by hand leave short is a
      `ContrastShortfall`.
    - The nine syntax colours hold 4.5 : 1 on the background and both line tints, each moving itself (since
      2026-10-25). Classic's warning icon keeps its 1.75 : 1 amber.
  - **`AppTheme(selectedTheme, linesHeightType, style, codeColours)`** (`theme/Theme.kt`) resolves the side
    (`remember(style, isLight, codeColours)`) and provides `LocalColorsScheme` (a `CompositionLocal`, where upstream
    kept the scheme in a global flow, so an `AppTheme` inside another colours only what it holds: the editor's
    previews), `LocalStyleColors`, `LocalGraphLanes` (`MaterialTheme.graphLanes`, which the log reads),
    `LocalSyntaxColors` (`MaterialTheme.syntaxColors`), `LocalFrameColors` (`MaterialTheme.frameColors`) and
    `LocalCodeColours`, which an `AppTheme` inside another takes as its default, so the editor's previews follow the
    setting. Outside any `AppTheme` the lanes are `CLASSIC_LANES`, and `styleColors` falls back to Classic's from
    `MaterialTheme.colors`. `style` defaults to Tonal, so a test that renders `AppTheme(theme)` gets Tonal.
  - **Lanes:** Classic keeps Leaf's old six (`CLASSIC_LANES`, the grey written `0xFFe78909c`, which Compose reads as
    `#78909C` at alpha 0xFE); Tonal and Quiet have `MUTED_LANES` (#5B97D3, #CD7670, #7D97A4, #C87D52, #60A56B, #C4759C,
    chosen with the user from renders of the log): about 3 : 1 each on the light background, where Classic's green holds
    2.4. Lanes 1, 2, 4 and 5 follow Accent, Danger, Warning and Success; 3 and 6 are fixed. The chips take their lane's
    colour.
  - **Solarized** (`BuiltInStyles.SOLARIZED`): the Tonal look with Solarized's seeds (base3 #FDF6E3 and base03 #002B36,
    blue, red, yellow, green). Set by hand, where they hold the checks: text base01 and base1, comments base00 and
    base0, the dark panels base02, keyword blue, annotation yellow, and the lanes blue, red, cyan, orange, green and
    magenta. Secondary text is the "Style Library" board's: #516770, and on the dark side base0 lifted to #8A9C9E, which
    holds 4.54 : 1 on base02 (base0 holds 4.11, and the worked-out colour was brighter than the text). The light panels
    are worked out (#F6EFDC): base01 holds 4.39 : 1 on base2. Buttons, strips, headers and the diff's tints are worked
    out; the filled buttons come out #006EAE and #0068A5, near the board's #196EA9. Every check holds on both sides.
    Chosen with the user from renders of the tab, the gallery and the editor.
  - **Teal** (`BuiltInStyles.TEAL`, 2026-10-23): the Tonal look with a teal accent (#007475), a raspberry danger
    (#B4405A), amber (#E0A03A) and green (#3F8F52), on the looks' white and #0F0F0F. First a style in the styles demo,
    which the user asked to have built in; refined from renders. Set by hand are the light text (#1D2B2B); the dark
    boxes, which follow no seed and stayed Tonal's navy next to teal buttons, turned to Teal's hue (#152F2D; the dark
    headers' #003B3A, at the most chroma sRGB has at that lightness, went on 2026-11-05, when the headers took the
    panels' colour); and lanes 2 to 6 (orange, blue, pink, green, violet, in the muted lanes' lightness), as following
    the seeds made lane 2 a rose 0.039 from lane 6's pink in OKLab, closer than any pair of Tonal's (0.048). The closest
    pair is now 0.074. Lane 1 follows the accent. Every check holds on both sides with nothing moved.
  - **The window's frame** (2026-11-05, `docs/fork/window-chrome.md`, sections 4 and 5): seven slots in the group Window
    frame: `frame` (the title bar and the toolbar), `frame.text`, `frame.secondaryText`, `frame.icon` (icons that carry
    the frame's colour, as the repository's), `frame.control` (the selected tab, the switcher, the toolbar's buttons),
    `frame.control.edge` (their outlines) and `separators` (the lines between the panes and under the toolbar and the
    headers). `AppTheme` provides them as `FrameColors` (`theme/FrameColors.kt`). The looks' values are
    `frameColorsFor`'s: Classic's panels, text and background, and for Tonal and Quiet a frame of #F1F2F4 (dark #1D1E21)
    with white controls (dark #2A2C30). They follow Background, the frame's text as text does, and the icon follows
    Accent. `frame.text` and `frame.secondaryText` hold 4.5 : 1 on `frame` and on `frame.control` over it, and
    `frame.icon` 3 : 1; separators are decoration and aren't checked.
    - **The Frame seed** (`StyleSeeds.frame`, optional, per side): without it the frame follows the background, so the
      other built-in styles and every user file stay as they were. It isn't a `StyleSeed`, as each of those always has a
      colour. With it (`FrameStart` in `StyleDerivation.kt`), the frame's colours start from the look's frame on the
      side whose frame is as dark as the seed (luminance 0.179, where black and white text hold the same contrast) and
      move as far as the frame did from that side's own, so a dark green frame on the light side gets light text and
      dark controls. A frame equal to the look's own keeps the look's colours exactly, and a mid-tone one is first made
      lighter or darker until text holds on it (`fittedFrame`). `separators` keep following the background, as they draw
      the headers' lines in the content too. Files write `"frame"` in a side's seeds only when it's set; one that isn't
      a colour follows the background, a see-through one is made opaque, and an older Leaf leaves it out.
  - **Leaf** (`BuiltInStyles.LEAF`, after Teal, 2026-11-05, mockup C of the "Leaf window chrome review" board): Tonal's
    seeds with the frame #0F3B27 (dark #0E2419) and the dark background #0C120F. Set by hand: the main action #1F6B45
    (dark #2F7D52), the panels #F3F6F3 (dark #101A15), the leaf green #8EDC72 of the frame's icon, and the frame's muted
    text #B4D6C2, 6.3 : 1 on its controls, chosen with the user from renders of four greens (the worked-out #9AB5AE held
    only 4.5). Selection, links and lane 1 are Tonal's blue, as green also means "added" in the file lists and diffs.
    Tonal stays the default.
  - **Files and storage:** one JSON file per user style, `<id>.json`, in `<app data>/styles/`
    (`AppStorage.STYLES_FOLDER_NAME`; `leaf-dev/styles/` for dev runs): `leafStyle` (the format's version), `name`,
    `look`, and per side `seeds` (`frame` only when it's set) and `setByHand`, colours as `#RRGGBB` or `#RRGGBBAA`
    (`StyleFileCodec`). The id is the file's name, never written in it. Reading is lenient where it can be (an unknown
    look reads as Tonal, a missing seed as the look's, a bad key or colour is left out and logged); a file that isn't
    JSON, has no `leafStyle` (an old custom theme), would hide a built-in's id or can't be opened is unreadable
    (`UnreadableStyle`), and is named under the gallery with its reason.
    - `FileStyleLibraryRepository` (`data/styles/`, behind `StyleLibraryRepository`) keeps the list, reads files up to 1
      MB, writes through a temporary file moved into place, and reads the folder again whenever Settings opens
      (`StylesService.reload`), so a file edited outside Leaf shows then. Ids come from names (`StyleIds`: lower case,
      `a-z`, `0-9` and `-`, at most 40 characters, `-2`, `-3`… when a file or a built-in has it); renaming keeps the id.
      Import copies a file in as it is, under an id from its file name (`tonal.json` imports as `tonal-2`); Export
      writes the style where the user picks, through `SaveFilePickerUseCase` (fork-only: AWT's dialog on macOS, zenity's
      on Linux when installed, Swing's otherwise).
    - `StylesService` (app singleton): every style (the built-in ones, then the user's by name), the selected one
      (`accent_style` holds its id, `AppConfig.Style`), and save, delete, import, export. An id that is missing,
      unknown, deleted or unreadable draws Tonal, logged once per id, and never throws. Deleting the selected style
      selects Tonal. `App.kt` passes the selected style to `AppTheme`.
  - **The gallery** (`ui/dialogs/settings/StyleGallery.kt`, option 3b): a card per style, four a row, the light side on
    the left and the dark side on the right, drawn from the resolved colours (the warning strip, a destructive and an
    action button, two lines of text, the main action), its name (which takes the room its "built in" tag leaves) and a
    ⋯ menu: Edit… and Delete… for the user's (Delete asks, `ConfirmableAction.DeleteStyle`), Duplicate and Export… for
    all. The selected card has a ring; a click selects. "+ New style" starts from the selected style, "Import style…"
    picks a file. An import's or export's outcome stays in a strip under the gallery until dismissed. The Appearance
    page scrolls, as the gallery made it taller than the dialog. `SettingsDialog` provides the dialogs it needs as
    `LocalStyleGalleryHost`.
  - **The editor** (`ui/styles/`, `Screen.StyleEditor(StyleEditorStart)`, a dialog over Settings, option 3c):
    `StyleEditorState` is a plain reducer (the saved style, the draft, the open picker), `StyleEditorViewModel` saves,
    exports and deletes. On the left: the name, the button look, Background as a light and a dark swatch, Frame (a
    swatch per side, showing the worked-out colour until one is picked; "Use the worked-out colour" in the picker
    follows the background again, `StyleEditorState.withFrame`), Accent, Danger, Warning and Success (each sets both
    sides), then Advanced, folded: every colour for light and dark (`ADVANCED_GROUPS`: Surfaces, Window frame, Text,
    Files, Diff, Syntax, Graph lanes, Buttons and notices), with a dot on those set by hand. A swatch opens
    `ColourPicker`: 12 hues by 6 shades in OKLCH and a row of greys, a hex field, and "Use the worked-out colour" for
    one set by hand. On the right, `StyleEditorPreview`: a slice of Leaf in the draft's light and dark colours, each in
    an `AppTheme` of its own, so Leaf's own buttons draw it. Save writes the file (a new style gets an id from its name
    and is selected); Revert changes goes back to the style as saved; Cancel or Esc with changes asks
    (`ConfirmableAction.DiscardStyleChanges`).
    - **It explains nothing** (decided with the user, 2026-10-23): no notes on what Leaf moved, no warnings on colours
      set by hand that leave text hard to read, no contrast ratios in the palette. The previews show the result, and
      the Advanced table the colours used. The first version had all three, which read as noise once in use (a copy of
      Solarized listed 13 colours moved). The working out still records `StyleAdjustment`s and `ContrastShortfall`s,
      which its tests check.
  - **Roles, not colours** (`StyleColors`, provided as `LocalStyleColors`, read as `MaterialTheme.styleColors`):
    `mainAction` (Commit, Merge, Continue, `PrimaryButton`, `ConfirmationButton`; filled in every look), `action` (Stage
    file, hunk, line and all, the bottom bar's update button; `SecondaryButton`'s default), `neutral` (Unstage file,
    hunk, line and all; red in Classic), `destructive` (Discard hunk and line, Abort, `AbortButton`), `warningStrip`
    (the operation banner, `UnsupportedIndexBanner`, `WatchLimitNotice`, `DialogNotice`, the resolver's counter, and
    their `button`: Resolve conflicts, Convert index…), `successStrip` (file history's restored strip and its Show
    changes) and `warningIcon` (a conflicted file's icon in the lists, the log's summary and the resolver's file list,
    and the icons of `FinishHint`, the subject hint and `AutostashNoticeDialog`). A `RoleColors` is a fill, a content
    colour and a 1 dp line inside the edge (`roleBorder`); a full-width strip draws its line along the bottom
    (`bottomEdge`).
  - **Buttons take a role:** `SecondaryButton(colors = …)`, `SecondaryButtonCompactable` and `ActionInfo.colors`.
    `textColor` and `backgroundButton` default to the role's, and a caller that gives a fill of its own (the
    `secondarySurface` of Use ours or the resolver's strip buttons) gets no line. Such a caller gives the text colour
    too: the bottom bar's update button gave only a fill of `primary`, under the action role's dark blue text, 1.35 : 1
    in Tonal's light theme, until 2026-10-23 (`BottomInfoBarTest`).
  - **The looks' `primary`** (`ColorsScheme.styled`): in Tonal and Quiet it's the muted blue, #376AAA in light and
    #3464A0 in dark, everywhere (toasts, switches, the tab's progress), and so is the light theme's `primaryVariant`
    (links, the tab underline, focused fields). The dark theme's `primaryVariant` (#9FD1FF) stays: the muted blue holds
    3.2 : 1 on the dark background. The resolver's "ours" cells and legend use `primary` too.
  - **A line's buttons are opaque** (`LineActionButtons`): their fill is laid on the theme's background. Quiet's 8%
    white took the line's tint, on which dark Quiet's Discard icon held 2.9 : 1.
  - **Syntax colours** (2026-10-25, step 4 of `docs/fork/syntax-highlighting.md`): nine slots in the group Syntax,
    one per `SyntaxCategory` (`StyleSlot.of`): keyword, annotation and comment (the scheme's `diffKeyword`,
    `diffAnnotation` and `diffComment`, which upstream's code reads), string, number, type, function, tag and attribute.
    `SyntaxColors` (`LocalSyntaxColors`, `MaterialTheme.syntaxColors`, `colorOf(category)`) has all nine.
    - Every look starts from palette 1a of the "Syntax Colours" board (`syntaxTemplate`; light #1A69B5, #756700,
      #027835, #A44C1D, #A73B6D, #7652AC, #06717A, the tag the keyword's and the attribute the type's), which darkened
      Leaf's light keyword, annotation and comment (#3B83CF, #9F9927 and #0D9141 held 3.0 to 4.1 : 1 on white, and
      2.4 to 3.3 on a removed line). Keyword and tag follow Accent, annotation Warning, comment Success; the other five are fixed.
    - Solarized sets its nine by hand: its accents, moved until they hold the checks, as the board has them. Teal sets
      its function (#1A69B5, #97BBFE), as the template's, a cyan, would be next to its teal keyword; its light keyword
      and tag take a shade more than following gives, to hold on the removed lines.
    - **Code colours** (Settings → Appearance, after the gallery: Leaf, VS Code, IntelliJ; `AppConfig.CodeColours`,
      key `code_colours`: `leaf`, `vscode` or `intellij`, and a value this version doesn't know reads as Leaf): VS
      Code's Modern and IntelliJ's schemes (`domain/styles/CodeColours.kt`) take the nine slots in every style, those set
      by hand included, and are checked as worked-out colours, which keeps their hue. IntelliJ's types are the text
      colour. `App.kt` passes the setting to `AppTheme`; Settings reads it in the Appearance flow.
    - Tests: `SyntaxColoursTest` (every built-in's nine, each choice in every built-in, random seeds),
      `CodeColoursTest`, `CodeColoursSettingTest`, `CodeColoursRowTest` (the row, rendered), `AppThemeStylesTest`,
      `StyleFileCodecTest` (a file from before the nine).
  - **Not set by a style** (`docs/fork/custom-styles.md`, Limits): about 20 colours written in the UI code (the light
    themes' amber text #8A5C00, the resolver's purple for theirs, the compare badges, the avatars' palette).
  - **Not met:** the warning icon (#C68128) holds 3 : 1 on the light background, but 2.6 on a selected row and 2.7 on
    `secondarySurface`; the strips' icons hold 2.8 on the tonal light strip, where the text says the same.
  - **Checking built-ins:** renders of the whole tab in Classic, Tonal and Quiet, light and dark, were compared with
    `main`'s at each step of the work (through the Dagger graph in a temporary harness): byte for byte, apart from
    Tonal's and Quiet's lanes from the step that changed them.
  - Tests: `StyleColorMathTest`, `StyleFileCodecTest`, `StyleIdsTest`, `BuiltInStylesTest` and `StylesServiceTest`
    (domain); `FileStyleLibraryRepositoryTest`, `StyleSettingTest`, `ThemeSettingTest` and
    `RemovedSettingsMigrationTest` (data); `StyleDerivationTest` (every built-in look's colours exactly, every look's
    checks, 2,000 random seed sets per look and side holding every check, colours set by hand, surfaces moving away from
    their text, Solarized, Teal), `AppThemeStylesTest`, `GraphLanesTest` (pixels), `StyleGalleryTest`, `StyleEditorStateTest`,
    `StyleEditorViewModelTest`, `StyleEditorDialogTest`, and the role tests from 2026-10-21: `StyleColorsContrastTest`,
    `StyleRenderTest`, `AppThemeStyleTest`. 115 mutations across the work were each caught by a named test. Not covered
    by a kept test: `App.kt` passing the selected style to `AppTheme`, and `SettingsViewModel`'s state; the real panes,
    the gallery and the editor were rendered through the Dagger graph in a temporary harness.
- **Lists spacing (fork changes, 2026-10-22):** Settings → Appearance → "Lists spacing" (no longer "(Beta)"), "Row height
  in the log, the file lists and the branches pane". `LinesHeight` (`theme/Theme.kt`): Spaced 38 dp (36 in the branches
  pane), the default; Compact 32 (34 until 2026-10-22, which looked like Spaced); Dense 26, the lowest that a hovered
  file's 24 dp Stage button fits. Stored as `lines_height`: `spaced`, `compact`, `dense`.
  - No fourth value (decided with the user): Dense is the floor, and Scale makes everything bigger.
  - An unknown value reads as no choice, so the default (`LinesHeightMapper`, as `ThemeMapper`). It threw inside the
    settings flow, which stopped Leaf at launch; 1.3.0 and earlier still do, so a value added later stops them after a
    downgrade.
  - The comparison pane's commit rows and its "and the uncommitted changes" line follow it (`logCommitHeight`), as its
    file rows do; they were a fixed 28 dp. File history's rows (two lines and a 40 dp avatar, 72 dp) don't.
  - Tests: `LinesHeightSettingTest` (data), the row heights in `ComparisonPaneTest`. Putting back the throw and the
    28 dp each failed a named test.
- **Scale is on top of the screen's own scale (fork-only, 2026-11-08, `domain/models/ui/UiScale.kt`,
  `ui/dialogs/settings/ScaleRow.kt`, `AbsoluteScaleMigration.kt`):** Settings → Appearance → Scale is how much bigger or
  smaller than the screen's own scale Leaf draws everything: "100% (default)" is the screen's scale on every screen,
  and the choices go from 75% to 300%. `App.kt` provides `Density(UiScale.densityOf(scale, the window's density), …)`,
  and the window's density follows it to another screen. As IntelliJ's Zoom, VS Code's zoom level and browsers' zoom
  do. Decided with the user over per-monitor settings, which would need monitors told apart, and over an Automatic
  choice next to fixed scales (built first, not kept).
  - **Until 2026-11-08 Scale was the scale itself** (`scale_ui`): 100% was one pixel a point, the normal size on a 1x
    monitor and half size on a Mac's Retina screen (2.0), and once one was picked the list had no way back to the
    screen's own. A 100% picked on a 1x monitor, where it changed nothing, left Leaf half size on the laptop's screen
    once the monitor was unplugged (reported 2026-11-08).
  - **Stored** as `relative_scale` (`AppConfig.ScaleUi`, `AppSettingsService.scaleUi`, `UiScale.of`: none, or a value
    outside 0.25 to 4, reads as 100%). A stored scale that the list lacks is offered in its place ("83%").
  - **The old setting, once** (`AbsoluteScaleMigration`, after `RemovedSettingsMigration` in `DatastoreModule`): when
    the settings are first read, `scale_ui` becomes `relative_scale` = the old scale over the main screen's scale
    (`GraphicsEnvironment`'s default screen, where the window opens), to the whole percent (`UiScale.fromAbsolute`), so
    Leaf keeps the size it had on that screen; `scale_ui` goes. A `relative_scale` already there wins. Without a screen
    (headless) `scale_ui` stays, unread. An older Leaf then finds no `scale_ui` and follows the screen.
  - **Where the screen's scale comes from:** on macOS, the display's backing scale (1 or 2); on Windows, the display's
    scaling (100%, 125%, 150%…). On Linux, JBR's `X11GraphicsDevice` takes the desktop's scale factor, else `Xft.dpi`
    over 96, multiplied by `GDK_SCALE` and `GDK_DPI_SCALE`, and rounds it to a whole number: a desktop at 125% reads as
    1, so Leaf at 100% is smaller than the desktop's other apps there, and 125% puts it right (read from JBR's sources
    on 2026-11-08; which desktop setting the native part reads wasn't checked, and none of it was run on Linux or
    Windows).
  - Tests: `UiScaleTest` (domain), `AbsoluteScaleMigrationTest` (data: old scales on screens at 1x and 2x through a
    real settings store, once only, a newer setting winning, no screen, picking a scale, values that can't be right),
    `ScaleRowTest` (app: the choices, a stored one in its place, the row rendered and picked from). 4 mutations (the
    density ignoring the screen, the old scale not divided, the old one winning, the old key kept) were each caught by a
    named test. Not covered by a kept test: `App.kt`'s density and the migration's screen; a dev run on the Retina
    screen showed an old `scale_ui` of 1.0 becoming 0.5 with the same 20 pt title bar, and 150% giving a 60 pt one.
- **Text size (fork-only, 2026-11-05, `domain/models/ui/TextSize.kt`, `ui/TextSizeController.kt`,
  `theme/TextGrowth.kt`):** Settings → Appearance → "Text size", under Scale, sizes the text alone, where Scale sizes
  text, icons and spacing together (a user's feedback: Scale wasn't what they wanted). Chosen with the user from a
  mockup: one setting for all text, code included; shown as the size of the main text in points; Cmd or Ctrl with `+`,
  `−` and `0`; and on macOS a View menu.
  - **The setting:** `AppConfig.TextSize`, key `text_size` (an int), app-wide. `TextSize.CHOICES` are 11 to 18 and 20,
    13 the default (the lists' `body2`, the size Leaf has always had); a stored value that isn't a choice reads as 13
    (`TextSize.of`). The drop-down labels the default "13 (default)" (`textSizeOptions`), and its subtitle names this
    system's shortcuts (`textSizeShortcuts`). The Scale row's subtitle became "The size of everything: text, icons and
    spacing" (upstream's said "Adapt the size the UI to your preferred scale").
  - **How:** `App.kt` provides `LocalDensity` as `Density(the window's × Scale, TextSize.scaleOf(size))`, so every
    `sp` follows (the typography and the 26 sizes written in the code), and `dp` doesn't. It used to provide a font
    scale of 1 only when Scale was set.
  - **The shortcuts** (`KeybindingOption.TEXT_BIGGER`, `TEXT_SMALLER`, `TEXT_DEFAULT_SIZE`, Ctrl replaced with Cmd on
    macOS): bigger is `=` with or without Shift, `+` (a key of its own on some layouts) and the number pad's `+`;
    smaller is `−` and the number pad's; `0` and the number pad's go back to 13. The `Window`'s `onPreviewKeyEvent`
    takes them, so they work wherever the focus is, the Welcome page and dialogs included (`textSizeStep`).
  - **The macOS View menu**, before Help: Bigger Text ⌘=, Smaller Text ⌘−, Default Text Size ⌘0, each greyed out where
    it would change nothing. A menu item's shortcut can reach the menu and the window both, so `TextSizeController`
    takes a step from the other source within 250 ms of the same step as the same press (`SAME_PRESS_NANOS`); holding
    the key still steps, as presses from one source always count. Not checked in a window: whether macOS delivers such
    a press twice.
  - **`TextSizeController`** (app singleton): `size` follows the setting (read before the window shows, `start`), a step
    shows at once and is written in order through a conflated channel, and while a write is pending the setting's
    older values don't take the size back.
  - **What grows with the text** (only above 13; at 13 and below every size is as before: the window at 13 matched
    `main`'s pixel for pixel in both themes, but for the new row in Settings): `textGrowth(fontSize, lines)` is what a
    bigger size adds to a line (1.25 times the font size, times the scale over 1), and `Dp.withText()` adds it to a
    height. `AppTheme` grows the `LinesHeight` rows by a line (`grownBy`), so Lists spacing's three stay apart. Rows and
    strips under about 34 dp that hold text take `withText()`: parent rows, worktree rows and the picker's (two lines),
    the field suggestions, the dialogs' commit rows, the clone dialog's choices, the commit editor's rows, the
    resolver's headers and legend, the full comparison's labels, the whitespace strip, the split columns' header, the
    log's filter bar (36 dp) with its branch filter and search field (28 dp), blame's, file history's and its two
    versions' headers (two lines), and the processing screen's button place. Since the window chrome (2026-11-05): the
    title bar (40 dp, whose height JBR is given again) and its tabs (28 dp), the toolbar's row (48 dp), its buttons,
    groups and switcher (32 dp) and the switcher's "Open a repository…" row, and the two-line Commit button (46 dp), by
    both its lines (`twoLineButtonHeight`: body1 and caption). Headers of 34 dp and more fit 20 as they are.
  - **What widens:** the toolbar's buttons and groups, which are as wide as their labels (upstream's `MenuButton` and
    `ExtendedMenuButton` widened until the window chrome replaced them; their labels go at the same widths at every text
    size, which at 20 leaves about 90 dp to spare where they come back), the log's graph column (`minGraphWidth`, room
    for "Graph"), the log's columns (`scaledForText`: the saved widths are 13's, shown times the scale; a divider's drag
    is divided back), and the Settings sidebar (`Dp.widenedForText`). In a narrow log, the filter bar's search field
    gives way first, then the branch filter's label (`weight(1f, fill = false)` on it); "Graph" and "Message" end in
    "…" only when the columns leave them no room.
  - **Not done:** the style gallery's card names end in "…" at 20.
  - Tests: `TextSizeTest`, two in `LogColumnsTest` (domain), `TextSizeSettingTest` (data: a restart, values that aren't
    choices, apart from Scale), `TextSizeKeybindingTest`, `TextSizeControllerTest` (steps, the same press from the menu
    and the window, key repeat, a write still running, Settings), `TextGrowthTest` (the rows at every spacing),
    `TextSizeRowTest` (the row rendered and picked from), and at 20 `ToolbarTest` (every width from 800 to 1,600 dp
    fits, and the controls grow), `RepositorySwitcherTest`, `TitleBarTabsTest` (the tabs, and the height JBR is given)
    and `CommitFieldTest`. 12 mutations were each caught by a named test, one after its test was made to hold a later
    write while an earlier one came back; then 9 of the window chrome's growth, of which the one that survived (labels
    going at wider windows) showed that rule wasn't needed, and it went. The whole window was rendered at 11, 13, 16 and
    20 through the Dagger graph in a temporary harness against `/tmp/leaf-text-size-demo.sh`'s repository.
- **Fonts (fork-only, 2026-11-06, `domain/models/ui/Fonts.kt`, `theme/AppFonts.kt`, `ui/dialogs/settings/FontRows.kt`):**
  Settings → Appearance, after Text size: "Interface font", "Code font" with a preview of a diff under it, and "Ligatures
  in code". Two settings, not one font for everything: a monospaced interface is wider than the widths Leaf is laid out
  for, and proportional code breaks indentation, the ruler and the split diff. Chosen with the user from a mockup (the
  Design artifact "Leaf font settings"), as the git clients and editors do it: any installed monospaced font for code,
  a short list for the interface.
  - **The settings** (`FontSettings`, read as one flow, `AppSettingsService.fonts`): `interface_font` (`inter`, the
    default, or `system`; a value this version doesn't know reads as Inter), `code_font` (an installed family's name,
    trimmed; no key is the bundled Noto Sans Mono, and picking it takes the key out) and `code_ligatures` (off by
    default). Each applies at once. One text size for both, as decided for Text size.
  - **Where they apply:** `AppTheme(fonts = …)`, which `App.kt` gives the setting, passes the interface family to
    `typography()` (upstream's, which took Inter only) and provides a `CodeFont` (`LocalCodeFont`): its family and the
    features its text takes. An `AppTheme` inside another follows the outer one's (`LocalFontSettings`).
    `monoTypography()` returns the code font's family, so its 40 callers (hashes, paths, commands, keys) follow without a
    change. Code takes `TextStyle.inCodeFont()`, which adds the ligature setting: the diff's lines (`DiffText`) and its
    sideways measure, blame's lines, the resolver's measure, editor and kept-changes preview, the commit message with its
    ruler, and the style editor's preview.
  - **Ligatures off** is `NO_LIGATURES`, `liga 0, calt 0`, as Skia's `FontFeature.parseW3` takes it: CSS's quoted
    `"liga" 0` parses to no feature at all, and the first version drew JetBrains Mono's ligatures with the switch off
    (`AppFontsTest` compares the pixels). Off by default, as VS Code has it: a diff should show the characters in the
    file, and `!=` drawn as `≠` doesn't. Fonts like Fira Code and JetBrains Mono draw theirs through `calt`.
  - **Fonts come from Skia** (`SystemFonts`), which draws Compose's text: `FontMgr.default`'s families, without the
    hidden ones whose names start with a dot. A family is monospaced (`isMonospaced`) when it has `iMW0.` and either says
    it's fixed pitch or has them all as wide in the font itself: unhinted, with linear metrics (since 2026-11-10).
    FreeType hints widths to pixels on Linux, where the bundled Noto Sans Mono, whose fixed-pitch flag isn't set, came
    out 7, 8, 8, 8 and 7 px at 13 px, so it wasn't monospaced there, and CI was red from 2026-11-06 to 2026-11-10. On
    macOS the hinted widths are equal. On this Mac: Andale Mono, Ayuthaya, Courier New, Menlo, Monaco, PT Mono
    and any installed by the user; not SF Mono, which comes with Terminal. Listing opens every family, so the row loads it
    on `Dispatchers.IO`. Compose loads an installed font by name (`SystemFont`, experimental, `installedFontFamily`, four
    weights and both styles).
  - **The system font** (`SystemFonts.interfaceFont`): `.AppleSystemUIFont` on macOS, which Skia resolves to SF Pro (bold
    too), shown as "SF Pro"; Segoe UI on Windows; fontconfig's `sans-serif` on Linux, shown by the family it resolves to.
    Where none is found, the row offers Inter alone, and a stored `system` draws Inter. Not checked on Windows or Linux.
  - **A code font that isn't installed** (settings from another machine, a font removed) draws the bundled font, and the
    row says so in amber ("JetBrains Mono isn't installed, so Leaf uses Noto Sans Mono."), keeping the choice.
  - **The rows:** the interface font is a `SettingDropDown` 240 dp wide (`SettingDropDown`'s and upstream's
    `DropDownMenuText`'s new `width`). The code font is a button of the same look that opens `CodeFontList` in a
    focusable `Popup` (`BelowRightAlignedPositionProvider`, so above the button when there's no room under it): a field
    that keeps the focus and filters, "Bundled with Leaf" with Noto Sans Mono and "default", then "Installed" in natural
    order, each name in its own font (`PickRow`'s new `fontFamily`) with a check on the chosen one. ↓ ↑ and Enter as in the
    clone dialog's list (`branchChoicesKeys`), Esc closes it, a pick applies and closes it. Monospaced fonts only; no
    "Show all fonts". `CodeFontPreview` is four lines of a diff with `->`, `!=`, `&&` and `>=`, in the theme's diff and
    syntax colours.
  - **Not done:** a separate code size; choosing the interface font from every installed font (widths are laid out for
    Inter, and the Date and hash columns need tabular digits); fonts in a style's file (a font may not be installed where
    the style is imported).
  - Tests: `FontsTest` (domain), `FontSettingsTest` (data: the defaults, a restart, the bundled font as no key, trimming,
    an unknown value), `AppFontsTest` (the bundled Noto Sans Mono monospaced and Inter not, from their files; the
    installed list; an uninstalled font; an installed one by name in eight styles; the features with ligatures on and
    off, and inside a nested `AppTheme`; and, where JetBrains Mono, Fira Code or Cascadia Code is installed, pixels that
    differ with the switch and don't with the bundled font; the system font's pixels), `FontRowsTest` (rendered: the
    order, the labels, the not-installed line, the list opening from the button and its pick, the groups and the check,
    filtering, Enter, the bundled font as no name, the arrows across groups, Esc, the switch, the rows' places; PNGs of
    the rows and the list in both themes with `LEAF_RENDER_DIR`). 16 mutations were each caught by a named test, the
    check mark's two after a test was added; a 17th, sorting with case, survived because `naturalCompare` ignores case,
    and the `lowercase()` calls went.

**Tests:**
- Upstream's tests were removed in the 2.0 refactor (commit `36a92c60`). The fork's tests live in
  `data/src/test/kotlin`, `domain/src/test/kotlin`, `common/src/test/kotlin` and `app/src/test/kotlin`.
- **CI runs them on Linux** (`.github/workflows/build_with_tests.yml`, `ubuntu-latest`, `build` then `test`), so they
  must pass there too (fixed on 2026-10-15, after a week of red runs):
  - Fake programs record their arguments with `printf '%s\n'`, never `echo`: dash, Ubuntu's `/bin/sh`, takes `-n` as
    `echo`'s option and prints nothing.
  - A test whose git commits (merges, rebases) gives git an identity in its global config: git makes one up from the
    account and the host on macOS, and refuses on Linux ("Committer identity unknown").
  - A PATH without git-lfs is `pathWithoutGitLfs` (`TestRemoteCommand.kt`): Linux installs git-lfs in `/usr/bin`.
  - `awk` on GitHub's Ubuntu runners is gawk 5, which refuses names of its builtins as variables (`-v namespace=…`
    stopped `sign-manifest.sh`, 2026-11-27); macOS's awk and Ubuntu's own mawk take them. A shell script's tests run
    there too.
  - Compose's tests render with the app's fonts, which are LFS files: the workflow restores `.git/lfs/objects` from
    the Actions cache, keyed on the LFS objects' ids, and runs `git lfs pull`, so the 9.3 MB of fonts count against
    the account's LFS bandwidth (10 GiB a month free) only when they change. It installs `libgl1` and `libegl1` too.
  - The build stops at the first module whose tests fail, so a red `:data` hides `:app`'s tests.
  - Reproducing CI: an `eclipse-temurin:25-jdk` container with git, git-lfs, OpenSSH, `libgl1`, `libegl1`,
    `libfontconfig1` and rustup, the repository copied in (not mounted, as the build writes Linux outputs) with its
    fonts, and Gradle run as a user other than root, which ignores folder permissions. A few process and login shell
    tests fail only in a container.
  - What Skia does on Linux needs no build: a Java class compiled against `skiko-awt`, `kotlin-stdlib` and
    `kotlinx-coroutines-core-jvm` from the Gradle cache, run in that container with skiko's Linux runtime jar
    (`skiko-awt-runtime-linux-arm64` from Maven Central) and `libfontconfig1`, `libgl1` and `libegl1` (2026-11-10, the
    monospaced check).
- JUnit 5 and MockK are already declared in `app`, `data` and `domain`. The `buildsrc` convention plugin enables the
  JUnit platform, so new test files need no build changes. `kotlinx-coroutines-test` is not a dependency; use
  `runBlocking`.
- **Declare `: Unit` on `fun test() = runBlocking { ... }`.** Otherwise the function returns its last expression,
  for example from `assertInstanceOf`, and JUnit silently skips non-void test methods. Compare each class's `tests=`
  count in `build/test-results` against its `@Test` count.
- MockK can't mock final classes such as `AppSettingsService` on JDK 25. Mock the interface (`AppSettingsRepository`)
  and wrap it in the real class.
- Tests that run shell scripts (fake git executables, `sh -c`) are annotated `@DisabledOnOs(OS.WINDOWS)`.
- Tests that touch git must create temp repos with `@TempDir` (`git init` / `git worktree add` there), never real
  repos.
- Tests that run git's `store` or `cache` helpers point `HOME`, `XDG_CONFIG_HOME` and `XDG_CACHE_HOME` at the temp
  folder (`HttpCredentialsProviderTest`), and stop the cache daemon with `git credential-cache exit`. A socket's path
  can't be longer than 104 bytes on macOS, so the socket goes directly under the temp folder.
- `HttpCredentialsProviderTest` checks what Leaf asks the user against git (`requestThatGitMakes`), by running
  `git credential fill` with a `GIT_ASKPASS` script that records git's prompts. If git asks for `Username`, the name
  wasn't known; if it asks for no `Password`, a helper gave it. Otherwise the password prompt shows the user name:
  `Password for 'https://bob@host': `.
  - `requestCredentials(serverAccepts = true)` then reports the credentials accepted, as the transport does.
  - `fetchThroughLeaf` runs a real JGit fetch through `HandleTransportGitAction` against `FakeGitServer`, a smart HTTP
    server on 127.0.0.1 (the JDK's `com.sun.net.httpserver`). The server wants Basic credentials, advertises a branch
    and fails the `git-upload-pack` POST, so the fetch fails after a request succeeded with the credentials. JGit's
    stateless fetch needs `multi_ack_detailed` in the advertisement. Git's `store` writes the host's port colon as
    `%3a`.
- `CredentialHelpersTest` checks the helper list against `git credential fill`. Each helper is
  `!leaf-helper <name>`, which records that it ran and what it read, and answers from `<name>.answer`. An `includeIf`
  pattern must use the real path (`canonicalPath`): git compares it with `/private/var/...` on macOS.
  `runGitCredentialApprove` feeds `git credential approve` what `fill` gave, and returns what each helper was given
  to store.
- `GpgProgramSignerTest` uses a fake gpg that records its arguments and input. `GpgProgramSignerRealGpgTest` runs only
  when gpg is installed: it creates an ED25519 key in a throwaway `GNUPGHOME` with `use-keyboxd`, and checks signatures
  with `git verify-commit` and `verify-tag`. That home is a short folder (`<temp>/g`), because gpg-agent's sockets go
  in it, and `gpgconf --kill all` stops its gpg-agent and keyboxd afterwards. Never point these tests at `~/.gnupg`.
- `CredentialUrlTest` uses the git CLI as the reference: `git credential fill` and `approve` with a helper that saves
  its input, and `credential.<key>.helper` with one that leaves a file. Git runs in the temp folder with
  `GIT_TERMINAL_PROMPT=0` and no askpass variables, so it fails rather than asking, and no repository's config applies.
- `TestTab` (`data/src/test/kotlin/dev/app/leaf/data/tab/`) builds a tab's repositories and use cases as Dagger does,
  with the real git actions, around a temp repository, and a `RecordingFileChangesWatcher` for each watch, which
  notes the folders it was given (those that exist, as the app's watcher skips the others) and reports the `events`
  that a test sends. Send them with real paths (`File.canonicalPath`): on macOS the tab's git dir is `/var/...` and its
  common git dir `/private/var/...`, as the real watcher reports it, and `WatchedRepository` matches a `/var/...` path
  against the tab's git dir, which refreshes everything (`OtherWorktreeHeadsInLogTest`). With `realFileWatcher`, each watch gets
  the app's `FileChangesWatcher` instead (`RefreshingOnChangesTest`). `SwitchingWorktreesTest`,
  `WatchingWorktreesTest`, `RemovingWorktreesTest` and `CreatingWorktreesTest` use it; the last two run the steps that
  the worktree dialogs show (`runWorktreeSteps`, `createWorktree`). Its `close()` cancels the tab and waits for its
  refreshes, which still run git and JGit in the temp folder that JUnit deletes.
  - A task's refresh runs after the task's job ends, so joining the task doesn't wait for it. Wait for the data with
    `awaitLoaded`'s predicate (a state other than the one before the task), not for any loaded value, which may still
    be the old one. Two tests did, and failed once the refresh ran `git var` before the repository state.
- A view model's state that `combine`s several flows can show one of them before another arrives. A test waits for a
  state that has everything it asserts, not for the first one that has part of it:
  `ComparisonViewModelExtenderTest.reviewLoaded()` waits for the comparison and for the worktree list's count, which
  failed once in a full run (in the review's own test, before it became a comparison).
- Shared helpers live in `data/src/test/kotlin/dev/app/leaf/data/git/TestGit.kt`:
  - `IsolatedSystemReader` keeps JGit away from the developer's `~/.gitconfig` and JGit config. Install it with
    `SystemReader.setInstance` and restore the original in `@AfterEach`.
  - JGit measures a file store's timestamps once per JVM when its config has no measurement, which an isolated config
    never has: for 3 seconds it rewrites a `.probe-<uuid>` file in the folder of the first file it reads, and creates
    that folder again when it's gone. `git worktree remove` failed to delete a linked worktree's git dir that way
    ("Directory not empty"). So `MeasureJGitFileStore`, next to `TestGit.kt`, has it measure before the first test,
    in a temporary folder with an isolated config. It's a JUnit Platform `LauncherSessionListener`, registered in
    `data/src/test/resources/META-INF/services`, and needs `junit-platform-launcher` as `testImplementation`.
  - `TestGitCli` runs the git CLI with global and system config ignored. JGit can't create linked worktrees, so use
    the CLI to set them up. `run(dir, env, args)` adds environment variables, for example `GIT_COMMITTER_DATE` to fix
    commit, tag and reflog dates (`GetRefDatesGitActionTest`). `runFailing` expects git to fail and returns its
    output in English, to compare Leaf with git's own refusals (`BranchWorktreesTest`).
  - `testGitCli(shellVariables, configuredPath)` builds a `GitCli`. Credential tests always give it the variables
    that keep git away from the developer's config, even when the helpers run without them.
    `isolatedGitCli(globalConfig)` builds one that reads `globalConfig` and no system config, as `TestGitCli` does.
    Every test that builds `DoCommitGitAction`, `CreateTagGitAction`, `StashChangesGitAction` or `LoadAuthorGitAction`
    needs one, as they run git.
  - `testJGit(shellVariables)` builds a `JGit` whose login shell environment is the given map. Hook tests use
    `File.writeExecutable`, and `createHookTool`, which makes a `leaf-hook-tool` command that is on no PATH
    (`PosixFsTest`, `GitCliTest`).
  - `File.symlinkTo(target)` creates a symbolic link. Tests that use it are `@DisabledOnOs(OS.WINDOWS)`, where links
    need Developer Mode or admin rights (`DeleteFileGitActionTest`, `DeleteSubmoduleGitActionTest`).
  - `WindowsFsTest` runs `WindowsFs` on macOS and Linux, with `/bin/sh` standing in for Git Bash
    (`GitBash("/bin/sh", quoteArgument = { it })`), through `Git.open(gitDir, fs)` rather than `JGit`.
  - See `OpenRepositoryGitActionTest` for the pattern.
- `HunkActionsTest` loads hunks through the real `FormatDiffGitAction`, as the diff pane gets them, and reads the
  index with `git cat-file blob :<path>`, so files in Latin-1 or with CRLF are compared byte for byte.
- Remote operation tests (`data/.../git/cli/askpass/`, `cli/remote/`):
  - `builtAskpassHelper()` finds the helper in `app/src/main/resources`. Tests that run it are skipped without it.
  - `answeringDialogs` plays the user: it answers each `CredentialsRequest` in turn and returns the dialogs shown.
  - `TestRemoteCommand` builds a `GitCliRemoteCommand` with git kept away from the developer's config.
  - `GitCliPushBranchGitActionTest`, `GitPullTest` and `GitCliFetchTest` use bare repositories on disk, which another
    clone changes. `GitPullTest` checks each pull against what `git pull` does in a terminal, and `GitCliLfsTest` and
    `PartialCloneTest` have a `git pull` each.
    `GitCliCloneTest` clones, and adds and updates submodules, from repositories on disk; its global config sets
    `protocol.file.allow=always` for the local submodules.
  - `GitCliHttpsTest` runs `git http-backend` as CGI behind Basic authentication in a JDK `HttpServer`. The clone
    tests cancel while git waits for a dialog (`awaitDialog`), which is when git has made the folder.
  - `GitCliSshTest` runs sshd with forced commands, and sets `core.sshCommand` (`-F /dev/null`, its own known_hosts,
    `IdentityAgent=none`, `-i <key>`), so that ssh never reads the developer's `~/.ssh`. A clone has no repository
    yet, so its test sets `core.sshCommand` in the test's global config. The forced command answers
    `git-lfs-authenticate` with a `FakeLfsServer`'s URL, as an LFS host does over SSH, and logs every command to
    `commands.log`, which compares the built-in LFS client's command with git-lfs's.
  - `SshProgramSignerRealSshKeygenTest` (skipped without ssh-keygen) makes keys per test, and points `SSH_AUTH_SOCK`
    at a socket that doesn't exist, or at an ssh-agent it starts in a short temp folder. A commit it signs is byte for
    byte what `git commit -S` makes from the same tree and dates (ED25519 signatures are deterministic).
  - `GitCliLfsTest` (skipped without git-lfs) clones, pulls and pushes LFS files through `FakeLfsServer`, a Git LFS
    server (batch API, basic transfer, optional Basic authentication) on 127.0.0.1. Leaf's built-in LFS is in the app
    module, so `LocalObjectsSmudge` stands in for its smudge filter and notes the objects it would have downloaded. A
    `git-lfs` wrapper on the PATH that Leaf's git gets logs each run; a PATH of `/usr/bin:/bin` leaves git-lfs out.
