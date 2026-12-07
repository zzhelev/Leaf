# Updating Leaf from Leaf

| | |
|---|---|
| Question | Can Leaf update itself in a click, without making GitHub the only thing that decides what gets installed? What does the user see on each system? |
| Verified against | `main` at `ec73cdbb`; Leaf 1.10.0 installed in `/Applications`; the files of release `leaf-1.10.0` |
| Date | 2026-11-22, and 2026-11-26 for where the key lives |
| Status | Decided with the user on 2026-11-22: the recommended answer to each of D1 to D10, and D11. On 2026-11-26 the user moved the signing key to GitHub (D12), and kept signing on a computer as the other way (D13, section 9). Step 0 done (section 10), step 1 built, but for the keys and the environment, which the user sets up (section 11), step 2 built on 2026-11-27 (section 12): Leaf checks and downloads, step 3's macOS part the same day (section 13), and step 4, the UI, the same day too, option A of the mockups (section 14); Linux's jar and `.deb` on 2026-12-07 (section 17), and Windows' installer and portable ZIP the same day, tested on GitHub's Windows runner, not yet on a Windows PC (section 18) |

Path prefixes: `A/` = `app/src/main/kotlin/dev/app/leaf/`, `D/` = `domain/src/main/kotlin/dev/app/leaf/domain/`.

## Summary

- **Today:** Leaf finds a new release on its own, every 5 minutes (when it starts and every 4 hours since 2026-12-04,
  section 16), and its "Update 1.10.0 available" button opens the
  release page. The user downloads the file and installs it by hand. On macOS they also run `sudo xattr` to clear the
  quarantine flag.
- **Proposed:** "Update" in Leaf downloads the file for the system that Leaf runs on, checks it, and puts it in place when
  Leaf restarts or quits. Nothing installs without a click.
- **Trust:** the builds stay on GitHub. Each release gets a manifest of its files' hashes, signed either by a job of the
  release workflow, which waits for the user's approval, with a key kept as a GitHub secret (D12), or on one of the
  user's computers with that computer's key (D13). Leaf installs only what enough of the keys built into it signed: one,
  for now. That stops anyone who can only change a release's files, but not someone who controls the GitHub account or
  the release workflow (section 2).
- **Per system** (section 3): macOS swaps `Leaf.app` itself, with no Finder window and no `xattr`. The Windows installer
  runs silently after one administrator prompt. The portable ZIP and the Linux jar swap themselves. The `.deb` installs
  through the desktop's password prompt (`pkexec`), or Leaf shows the `apt` command to run.
- **Cost per release:** an approval on GitHub, after the builds; or, instead, one command on a computer, which downloads
  the release's files (about 1 GB) and asks for its key's passphrase.
- **Step 0** (section 10): macOS 27 lets an app signed as Leaf is replace itself, in `/Applications` too, without a
  prompt, and the files that it downloads get no quarantine flag.
- **Linux** updates itself since 2026-12-07 (section 17).
- **Open:** Windows, built on 2026-12-07 (section 18): its tests pass on GitHub's Windows runner, and a real Windows
  PC is next.

## 1. What Leaf has today

- **The check** (`A/updates/UpdatesRepository.kt`): reads `latest.json` from `main` every 5 minutes (when Leaf starts
  and every 4 hours since 2026-12-04, section 16), and compares
  `appCode` with `AppConstants.APP_VERSION_CODE`. It goes through the proxy rules that git-lfs would use. A newer release
  shows as the bottom bar's "Update 1.10.0 available" (`A/ui/components/BottomInfoBar.kt`), and in
  `CheckForUpdatesDialog`, whose Download opens the release page (`latest.json`'s `downloadUrl`).
- **The release** (`.github/workflows/release.yml`): GitHub's own runners (`macos-latest`, `windows-latest`,
  `ubuntu-latest`, `ubuntu-22.04`, `ubuntu-22.04-arm`) build the files and attach them to a draft release, each with a
  `.sha256` file. The user reviews it and publishes it. The files of 1.10.0:

  | File | Size |
  |---|---|
  | `Leaf-1.10.0-macos-arm64.dmg` | 182 MB |
  | `Leaf-1.10.0-windows-x64-setup.exe` | 138 MB |
  | `Leaf-1.10.0-windows-x64-portable.zip` | 169 MB |
  | `Leaf-1.10.0-linux-x86_64.jar` | 108 MB |
  | `Leaf-1.10.0-linux-arm_aarch64.jar` | 120 MB |
  | `Leaf-1.10.0-linux-amd64.deb` | 147 MB |
  | `Leaf-1.10.0-linux-arm64.deb` | 146 MB |

- **The installed macOS app:** signed ad hoc (`Signature=adhoc`, no Team ID). Its `Info.plist` has no
  `LSFileQuarantineEnabled`, so the files that Leaf itself downloads get no quarantine flag (step 0).
  `/Applications/Leaf.app` belongs to the user, every folder in it can be written, 48 files (the JDK's licences) are
  read-only, and macOS gave it a `com.apple.provenance` attribute.
- **The Windows installer** (`leaf.iss`, Inno Setup): installs into Program Files, so it asks for administrator rights.
  Its `[Run]` entry starts Leaf after an interactive install only (`postinstall skipifsilent`).
- **Quitting clears `<app data>/tmp`** (`TempFilesManager.clearAll` in `App.kt`), so an update can't wait there.
- **Dev runs** are told from packaged ones already (`AppStorage`: the `jpackage.app-version` property, or the
  `Leaf-Packaged` attribute of the Linux jar).

## 2. Trust: what Leaf will install

**The rule:** Leaf installs a file only when a manifest that lists its SHA-256 is signed by enough of the keys built into
Leaf (`REQUIRED_SIGNATURES`, 1 for now). A release is signed by the release workflow, with a key that is a secret on
GitHub (D12, the user's choice on 2026-11-26), or on one of the user's computers, with that computer's key (D13, the same
day). A backup key is kept offline.

| Who | What they can do today | With this plan |
|---|---|---|
| Someone with the GitHub account (a session, a token that can push, phished 2FA) | Replace files, edit `latest.json`; users download the bad files by hand | Push a commit and a `leaf-*` tag, approve the sign job as the account, and every Leaf installs what it built. Replacing files alone isn't enough: their hashes don't match the signed manifest |
| Someone who changes a file after publishing (a token that can only upload) | Users download it by hand | Its hash doesn't match the signed manifest: refused |
| A compromised action or dependency in a build job | Users download what it built | The sign job signs what it built: the same risk as today, but it reaches users faster. The key isn't in those jobs. Pinned actions narrow it |
| A compromised action in the sign job, or a breach or an insider at GitHub | | Can take the key, and sign anything until a release drops it (below). The sign job runs only GitHub's own actions and the shell, to keep this narrow |
| Someone with one of the user's computers and its key's passphrase | | Can sign too. Leaf downloads only from Leaf's GitHub releases, so they also need GitHub |

With keys on the user's computers only (the plan of 2026-11-22), the first row and the fourth were refused too: a key
would have had to be stolen from a computer as well. The user chose GitHub, so that a release needs no step on a
computer, and kept signing on a computer as the other way. With one signature enough, a computer's key adds a way to
sign, not safety: an attacker takes whichever key is easier to get.

**The manifest** (`leaf-update.json`, with a signature per key that signed it, `leaf-update.json.<key>.sig`, all attached
to the release):

```json
{
  "format": 1,
  "appVersion": "1.11.0",
  "appCode": 38,
  "releasePage": "https://github.com/zzhelev/Leaf/releases/tag/leaf-1.11.0",
  "files": {
    "macos-arm64": { "name": "Leaf-1.11.0-macos-arm64.dmg", "size": 182289753, "sha256": "…" },
    "windows-x64-setup": { "name": "Leaf-1.11.0-windows-x64-setup.exe", "size": 138204884, "sha256": "…" },
    "windows-x64-portable": { "…": "…" },
    "linux-x86_64-jar": { "…": "…" },
    "linux-aarch64-jar": { "…": "…" },
    "linux-amd64-deb": { "…": "…" },
    "linux-arm64-deb": { "…": "…" }
  }
}
```

A signature covers the file's bytes as uploaded, so Leaf checks it before it reads the JSON. The script writes it the
same way every time: its fields in a fixed order, the files sorted by kind, no time stamps.

**Signing on GitHub** (the `sign` job of `.github/workflows/release.yml`, on `leaf-*` tags, after every build job):

1. It runs in the `release-signing` environment: only `leaf-*` tags may use it, and it waits for the user's approval
   (the run's Review deployments). The environment's secret `LEAF_RELEASE_KEY` is the private key.
2. It checks out only the script, the trusted keys file and `AppConstants.kt`, at the tag, and takes the files from the
   run's own artifacts, as the build jobs left them, not from the draft.
3. It checks that `APP_VERSION` is the tag's version, and takes `APP_VERSION_CODE`.
4. `release-manifest/sign-manifest.sh` hashes each file itself (the `.sha256` files aren't read), writes the manifest,
   signs it (`ssh-keygen -Y sign -n leaf-release`), and checks the signature with `ssh-keygen -Y verify` against the key
   that Leaf trusts as `github`. A missing file, or a key that isn't that one, stops it, and it writes nothing.
5. The manifest and `leaf-update.json.github.sig` go as an artifact to the `attach` job, which attaches them to the
   draft (`release-manifest/attach-manifest.sh`) once the `release` job has made it. The draft doesn't wait for signing.

Nothing that could read the key runs in the sign job but GitHub's own actions (`checkout`, `download-artifact`,
`upload-artifact`, pinned to commits) and the script, which uses the shell's tools and ssh-keygen: no Gradle, no
dependency, no third-party action. The key is in one step's environment only, written to a file that only the runner's
user can read, and deleted when the step ends. The job's token can only read; the attach job's can write, and has no
key.

**Signing on a computer** (`release-manifest/sign-release.sh 1.11.0`, after rejecting the sign job, or instead of
waiting for it; needs git, ssh-keygen and `gh` logged in as zzhelev, nothing else):

1. The key is `~/.ssh/leaf-release` (`--key` names another), and its name is the one that `trusted-release-keys` gives
   its public half, so nothing is set up per computer but the key. A key that isn't there stops it, with the line to add.
2. It checks that the tag is the same commit here and on GitHub, and that `APP_VERSION` at the tag is the version.
3. It downloads the release's files from the draft (about 1 GB for 1.10.0) and checks GitHub's attestation of each:
   `gh attestation verify <file> --repo zzhelev/Leaf --signer-workflow zzhelev/Leaf/.github/workflows/release.yml
   --source-ref refs/tags/leaf-1.11.0 --source-digest <the tag's commit> --deny-self-hosted-runners`, so a file that
   someone put on the draft, which Leaf's workflow didn't build from that commit, stops it.
4. `sign-manifest.sh`, as on GitHub, writes the manifest and signs it; ssh-keygen asks for the key's passphrase.
5. `attach-manifest.sh` attaches them. When the draft has a manifest already, signed on GitHub or another computer, it
   must be the same bytes, and only the signature is added: the script writes the same bytes for the same files.

Nothing is attached unless every check passes. The downloads go to a temporary folder, deleted at the end (`--keep`
keeps them).

**The keys (D1, D12, D13):** Ed25519 SSH keys, used only for this. Each has a short name, which names its signature
file.

- `github`: made once, without a passphrase (the workflow can't type one), stored as the `LEAF_RELEASE_KEY` secret, and
  deleted from the computer that made it. GitHub never shows a secret again.
- **A computer's** (`mac`, and one per computer that signs): made on that computer, with a passphrase, as
  `~/.ssh/leaf-release`; its private half never leaves it. A release adds its public half; it signs from the release
  after that one. A computer lost or stolen: the next release drops its key.
- `backup`: made once, with a passphrase, kept offline (a password manager), never on GitHub. It signs only when no
  other key can: `sign-release.sh 1.11.0 --key <backup key>`.
- **In Leaf:** `trusted-release-keys`, a resource of `release-manifest` that the sign job reads too, lists each key's
  name and public half; `REQUIRED_SIGNATURES` is in code. Leaf counts the signatures that check out, each from a
  different trusted key, and installs when there are at least that many.
- **The `github` key leaked** (a compromised action, an incident at GitHub): make a new one, replace the secret, and
  release a Leaf whose `trusted-release-keys` drops the old key and adds the new one. A computer's key signs that
  release too (`sign-release.sh`), as Leafs before it don't trust the new key. A Leaf that hasn't installed that release
  still trusts the old key, so whoever has it can reach those users until they update.
- **The secret lost** (the environment deleted): the same, without the leak.
- The namespace `leaf-release` keeps a signature made for anything else, such as a commit, from passing as a release's.

**What Leaf checks**, in order:

1. `latest.json`'s `appVersion` is three numbers. The manifest's address is made from it:
   `https://github.com/zzhelev/Leaf/releases/download/leaf-<version>/leaf-update.json`, so `latest.json` keeps its
   format, and an older Leaf reads it as before.
2. The signatures, for each trusted key's name in turn (`leaf-update.json.<key>.sig`; a missing one counts as none),
   with the JDK's own Ed25519 (`Signature.getInstance("Ed25519")`): no new library, and no ssh-keygen on the user's
   machine. Leaf parses the SSHSIG format (OpenSSH's `PROTOCOL.sshsig`): the key in it must be the one the file is named
   after, the namespace `leaf-release`, the hash SHA-512. At least `REQUIRED_SIGNATURES` must check out.
3. `appCode` is greater than Leaf's own and equal to `latest.json`'s, so nobody can hand out an older release.
4. The file for Leaf's kind (section 4) is downloaded from the same release's folder (GitHub redirects to its file
   servers over HTTPS), no further than its size, and its SHA-256 must match.
5. On macOS, the copied `Leaf.app` must pass `codesign --verify --deep --strict` and have Leaf's bundle ID and the
   manifest's version.

Any failure stops the update, says why in `ErrorDialog`, and offers the release page. A release without a manifest (one
from before this, or one the user forgot to sign) gets today's button, which opens the release page.

**In the release workflow:** the sign job above; `actions/attest` after each build job collects its files (with
`id-token: write` and `attestations: write`), which nothing in Leaf checks, but anyone can with `gh attestation verify`,
for free on a public repository; and the third-party actions pinned to a commit hash (`softprops/action-gh-release`,
which uploads the files, and `dtolnay/rust-toolchain@stable`, which follows a branch).

## 3. What the user sees

### The same on every system

1. The bottom bar says "Update 1.11.0 available", as now. "Check for updates" (the Actions list, the Welcome page, the
   Help menu on macOS) finds it too.
2. A click opens the update dialog: "Leaf 1.11.0 is available. You have 1.10.0.", a link to what's new (the release
   page), and Update or Later.
3. **Update** downloads the file, with its size and progress ("64 of 182 MB") and Cancel. The dialog can be closed: the
   download goes on, and the bottom bar shows its progress. The file goes to `<app data>/updates/`, which quitting
   doesn't clear.
4. Leaf checks it (section 2), which takes a second or two. A failure shows `ErrorDialog` with the reason, and the
   release page.
5. **Ready:** "Restart now" or "When Leaf quits". Restart now quits as any quit does: a conflict resolver with changes
   that aren't saved asks first. When Leaf quits installs at the next quit, without starting Leaf again.
6. **After the restart:** a strip under the toolbar says "Leaf was updated to 1.11.0", with what's new and ×. A failed
   install opens the old Leaf with `ErrorDialog`, which says what failed; the old Leaf was put back.

Leaf installs nothing without a click on Restart now or When Leaf quits. A setting can make it download in the
background once it finds an update, so that the bottom bar says "Restart to update 1.11.0" (D3).

### macOS (Apple Silicon)

| | |
|---|---|
| File | `Leaf-1.11.0-macos-arm64.dmg`, 182 MB |
| Prepared while Leaf runs | Mounted out of sight (`diskutil image attach --mountOptions nobrowse --readOnly`; `hdiutil attach -nobrowse -readonly` where macOS has no `diskutil image`, as macOS 27 calls it deprecated), `Leaf.app` copied with `ditto` next to the installed one as `.Leaf-1.11.0.app` (hidden, and on the same volume, so the swap is a rename), unmounted, checked (section 2, step 5). The DMG is deleted. About 5 seconds for 1.10.0, whose app takes 294 MB |
| Installed | Yes, by Leaf. At restart, Leaf starts a small script and quits. The script waits for Leaf to end, renames `Leaf.app` to `.Leaf-1.10.0-old.app` and the new copy to `Leaf.app`, registers it with LaunchServices (as `installMacApp` does) and opens it. The new Leaf deletes the old copy once it has started; when it hasn't started within 30 seconds, the script puts the old copy back and opens that. A rename that fails puts the old copy back too. Deleting the old copy while macOS still looked at it made a restart late once in step 0 (section 10) |
| Prompts | None. Step 0's test app, signed as Leaf is, replaced itself in `/Applications` with no prompt and nothing in the TCC log (section 10). A later macOS, or a Developer ID signature, could bring macOS's App Management check in |
| The user sees | Leaf's window closes and opens again a few seconds later, on 1.11.0, with the same tabs. No Finder window, no dragging to Applications, no password, no `xattr` |
| When it can't | `Leaf.app`'s folder can't be written (installed by another user), macOS refuses (App Management), or Leaf runs from a translocated copy (a quarantined app opened from Downloads): "Open the update" shows the DMG in Finder. The user drags Leaf to Applications as before, without the `xattr` step, as Leaf downloaded the DMG |

Where Leaf is installed doesn't matter: it updates the bundle that runs it, found from `jpackage.app-path`, which
jpackage's launcher sets to `<bundle>/Contents/MacOS/Leaf`, or else from `java.home`
(`<bundle>/Contents/runtime/Contents/Home`).

### Windows: the installer

| | |
|---|---|
| File | `Leaf-1.11.0-windows-x64-setup.exe`, 138 MB |
| Prepared while Leaf runs | Nothing to unpack: the installer stays in the updates folder, and Leaf notes its SHA-256 |
| Installed | Yes, by the installer, without its pages. At restart, Leaf starts a helper (Windows PowerShell) and quits. The helper waits for Leaf to end, checks the installer's SHA-256 again while it holds the file open, runs it with `/SILENT /SUPPRESSMSGBOXES /NORESTART /NOCLOSEAPPLICATIONS /LOG=…`, waits for it, checks the version that it installed, and starts Leaf itself, as the user. `leaf.iss` is unchanged (D7, section 18) |
| Prompts | One: Windows' administrator prompt (UAC), as the installer writes to Program Files. It says the publisher is unknown, as the installer isn't signed. No SmartScreen page, which shows only for files that a browser downloaded (to check on Windows) |
| The user sees | Leaf closes, the UAC prompt, Inno Setup's small progress window for a few seconds, then Leaf opens on 1.11.0 |
| When it can't | No to the UAC prompt: the installer ends with exit code 2, and the helper starts the old Leaf, which says "Windows wasn't given permission to install Leaf 1.11.0." with Try again, which finds the installer downloaded already. A policy that stops PowerShell from running scripts: the release page, before anything is downloaded |

"When Leaf quits" shows the UAC prompt after Leaf's window has closed. The dialog says so.

### Windows: the portable ZIP

| | |
|---|---|
| File | `Leaf-1.11.0-windows-x64-portable.zip`, 169 MB |
| Prepared while Leaf runs | Unpacked by Leaf next to its folder, as `<folder>.update-1.11.0`, and checked: `Leaf.exe`, and the version in `app\Leaf.cfg`. The ZIP is deleted |
| Installed | Yes, by Leaf. At restart, the helper waits for Leaf to end, renames Leaf's folder to `<folder>.old-1.10.0` and the new one to Leaf's folder's name, and starts `Leaf.exe`. The new Leaf deletes the old folder once it runs; when it hasn't within 30 seconds, and nothing runs from the folder (2 minutes more for one that starts slowly), the helper moves the new folder to `<folder>.failed-1.11.0`, puts the old one back and starts it |
| Prompts | None |
| The user sees | Leaf closes and opens again a few seconds later, on 1.11.0 |
| When it can't | Leaf's folder, or the one it's in, can't be written (unpacked into Program Files): the release page, as today. A file in the folder that something holds open (another program, a virus scan): the helper tries again for 30 seconds, then starts the old Leaf, which says why |

Leaf tells the two apart by Inno Setup's uninstaller, `unins000.exe`, which only an installed copy has next to `Leaf.exe`
(`jpackage.app-path`).

### Linux: the `.deb`

| | |
|---|---|
| File | `Leaf-1.11.0-linux-amd64.deb` (or `arm64`), 147 MB |
| Installed | By apt, as root, as the package belongs to the system (`/opt/leaf`) and Leaf runs as the user. Install runs `pkexec apt-get install -y <file>` while Leaf is open, then restarts Leaf |
| Prompts | The desktop's password prompt ("Authentication is required…") |
| The user sees | The password prompt, a few seconds of installing, then Leaf restarts on 1.11.0 |
| When it can't | No `pkexec`, or no polkit agent to ask for the password (WSL, a minimal system, a bare window manager): the dialog shows `sudo apt install <path of the downloaded file>` with Copy command |

There is no "When Leaf quits" here: a password prompt after the window has closed would make no sense. An apt repository,
so that `apt upgrade` updates Leaf with the system, is the usual way on Debian and Ubuntu, and would be work of its own
(D5).

### Linux: the jar

| | |
|---|---|
| File | `Leaf-1.11.0-linux-x86_64.jar` (or `arm_aarch64`), 108 to 120 MB |
| Prepared while Leaf runs | Saved next to the running jar, as a hidden file |
| Installed | Yes, by Leaf. At restart, Leaf renames the new file over the running jar (Linux lets a running program's file be replaced), starts it with the same `java` and options, and quits |
| Prompts | None |
| The user sees | Leaf closes and opens again on 1.11.0 |
| When it can't | The jar's folder can't be written: the release page, as today |

The file keeps its path, so the launchers and scripts that start it still work, though its name keeps the old version
(D6).

### Not offered

Dev runs (`./gradlew :app:run`), and a system that the manifest has no file for (such as an Intel Mac): the button opens
the release page, as today.

## 4. How Leaf knows what it is

| Kind | How Leaf knows | Manifest entry |
|---|---|---|
| macOS app | macOS, packaged, `os.arch` `aarch64` | `macos-arm64` |
| Windows, installed | Windows, packaged, `unins000.exe` next to `Leaf.exe` | `windows-x64-setup` |
| Windows, portable | Windows, packaged, no `unins000.exe` | `windows-x64-portable` |
| Linux `.deb` | Linux, `jpackage.app-version` set (only the `.deb`'s launcher sets it on Linux) | `linux-amd64-deb`, `linux-arm64-deb` |
| Linux jar | the `Leaf-Packaged` jar, found from the code's location | `linux-x86_64-jar`, `linux-aarch64-jar` |
| Dev run | anything else | none |

## 5. The release steps after this

`CLAUDE.md`'s Releases, steps 3 and 4, become:

3. The Release Build workflow builds everything, attests each file and makes the draft release. The sign job waits:
   approve it (the run's Review deployments, `release-signing`), and the draft gets `leaf-update.json` and its
   signature. Or reject it, and sign on a computer: `release-manifest/sign-release.sh 1.11.0`. Review the draft and
   write the notes.
4. Publish, then update `latest.json` as now.

Once, before the first signed release: the keys, the environment and its secret (section 11), the public halves in
`trusted-release-keys`, and a Leaf release that checks manifests. That release is installed by hand; the ones after it
update themselves.

## 6. What gets built

- **The manifest, the trusted keys and the signature check** (the module `release-manifest`, built in step 1): the
  model, which file a kind takes, the addresses, SSHSIG parsing and Ed25519 with the JDK, and the count. The signing
  script reads the same keys file, and its tests check that Leaf reads and accepts what it writes.
- **The download** (`A/updates/`): Leaf's Ktor clients (`HttpClients`, proxies as for the check), progress, Cancel, the
  size limit, SHA-256, a `.part` file renamed once it checks out.
- **Installing** (`A/updates/`): one per kind, the helper scripts (shell on macOS, PowerShell on Windows) written into
  `<app data>/updates/` when needed, and an outcome file that the next start reads for the strip or `ErrorDialog`.
- **Quitting:** `App.kt`'s quit starts the helper before `exitApplication`, after the quit dialog's answers.
- **The UI:** the update dialog's states, the bottom bar's ("Downloading 37%", "Restart to update"), the strip after an
  update, and the setting. Mockups first (step 4).
- **The workflow:** the sign and attach jobs, and `release-manifest/sign-manifest.sh` and `attach-manifest.sh`,
  attestations and pinned actions (step 1).
- **Signing on a computer:** `release-manifest/sign-release.sh` (step 1).

## 7. Steps

0. **Spikes on this Mac**, before anything is built: (a) an app signed ad hoc as the release is replaces itself from a
   script that it started, first in a folder of its own, then in `/Applications`, with App Management as macOS ships it;
   (b) a file that the app writes has no `com.apple.quarantine`; (c) `java.home` gives the bundle; (d) mounting, `ditto`
   and `codesign --verify` on the 1.10.0 DMG. Done on 2026-11-22, with a test app rather than Leaf, so that the user's
   install stayed as it was (section 10).
1. **The release side:** the manifest, the signing scripts and their tests (the real ssh-keygen, Leaf's own reading and
   check of what they write, a missing file, a key that Leaf doesn't trust, a failed attestation and the tags through a
   stand-in for `gh`), the workflow's sign and attach jobs, attestations and pins. It can ship with the next release:
   the manifest is one more file, which older Leafs don't read. Built on 2026-11-22 to sign on the user's computers,
   changed on 2026-11-26 to sign on GitHub or on a computer; the keys are the user's (section 11).
2. **Checking and downloading,** without a UI: fetching the manifest and its signatures (checked as step 1 built it),
   the manifest's checks, the download, the kind. Tests with a local server (as `FakeLfsServer`) and signatures from
   real ssh-keygen; mutations of each check. Built on 2026-11-27 (section 12).
3. **Installing,** one kind at a time: macOS first (the script tested against a bundle in a temporary folder, then end to
   end with a test build, D9), then the jar and the `.deb` in the Linux container used for the window frame, then
   Windows: the portable ZIP and the installer on GitHub's Windows runner (install the previous release silently, update
   it, check the version), and on a real Windows machine for the UAC prompt and SmartScreen. macOS built on 2026-11-27,
   but for the end to end run (section 13); the Linux jar and `.deb` on 2026-12-07, with D9's test build (section 17);
   Windows the same day, its tests passing on GitHub's Windows runner (section 18).
4. **The UI:** mockups of the dialog, the bottom bar and the strip; the user picks; then build it, with the quit and the
   setting. Built on 2026-11-27, option A (section 14).
5. **Docs:** `CLAUDE.md` (Releases, and a section of its own), the README's Download/Install, `docs/fork/CHANGELOG.md`.

Each step is done as `PLAN.md` defines it: built, tested, run on macOS, logged in the changelog.

## 8. Risks

- **App Management** didn't stop an ad hoc signed app from replacing itself on macOS 27.2 (section 10), but a later macOS,
  or a Developer ID signature, may bring it in. Then macOS keeps "Open the update", which still saves the `xattr` step,
  unless the user allows Leaf under Privacy & Security. `docs/fork/probes/auto-update-probe.sh` checks it again on a
  new macOS.
- **Windows hasn't run Leaf** on a real machine yet: the UAC prompt's wording, SmartScreen, Defender scanning a new
  `.exe`, files held open.
- **A bad release reaches everyone faster.** The way back is a newer release; older ones stay on the releases page.
- **Size:** 108 to 182 MB per update, with no smaller patches.
- **A swap that stops halfway:** the scripts rename, which is all or nothing on one volume, and delete the old copy only
  once the new one is in place.
- **The key is in GitHub** (D12): whoever controls the account, the release workflow or the sign job can sign an
  update that every Leaf installs. The environment's approval slows that down, and a computer's key or the backup lets
  a release drop a leaked key, but a Leaf that hasn't updated yet still trusts it. Each computer that can sign is one
  more place to steal a key from (D13).

## 9. Decisions

Each with the recommended answer first. The user took every recommended answer on 2026-11-22, and on 2026-11-26 chose
D12, which replaces D2's program and D11, and D13.

- **D1. The signing keys and format:** dedicated Ed25519 SSH keys and `ssh-keygen -Y sign`, which macOS ships and Leaf
  can check with the JDK alone; a backup key offline. Or minisign, which needs installing on each computer and its own
  parser in Leaf.
- **D2. Where the signing program and the manifest live:** a Kotlin program in the repository, run by a Gradle task,
  sharing the manifest's model with Leaf, in `common` if its dependencies allow, else a small module of its own (a build
  change, so asked here). Or a shell script with `jq`, which would describe the manifest a second time. With D12, the
  signing is a shell script after all (without `jq`), so that no build tool runs where the key is; its tests check it
  against Leaf's own reading.
- **D3. When Leaf downloads:** after the user clicks Update. A setting, off by default, downloads in the background once
  an update is found. The files are 108 to 182 MB, and connections can be metered.
- **D4. When Leaf installs:** Restart now, or When Leaf quits. Never on its own.
- **D5. The `.deb`:** `pkexec apt-get install`, with the `sudo apt` command to copy where there's no `pkexec`. An apt
  repository later, as work of its own: it needs hosting (GitHub Pages) and a GPG key, also kept off GitHub.
- **D6. The jar:** keep its path, with the old version in its name. Or save the new file under its own name, which breaks
  whatever starts the old one.
- **D7. `leaf.iss`:** start Leaf after a silent install, as the user (a change to packaging, so asked here). Not needed
  after all (2026-12-07, section 18): the helper waits for the installer and starts Leaf itself, as the user.
- **D8. The workflow:** attestations, and third-party actions pinned to commit hashes (CI config, so asked here).
- **D9. Testing end to end:** a test build that trusts a test key and reads a local `latest.json`, through Gradle
  properties that the release workflow refuses, and that Leaf logs at start.
- **D10. Checking attestations:** by downloading the files (about 1 GB a release). Checking them by hash alone could
  come later. With D12 the sign job hashes its own run's files; signing on a computer (D13) still downloads them.
- **D11. A second computer** (asked by the user on 2026-11-22): a key per computer, each private key staying on its own,
  and any one signature enough, with the count built into Leaf from its first version (`REQUIRED_SIGNATURES`, 1), so that
  requiring 2 later is a Leaf release. The others: both computers must sign (an attacker needs both, every release needs
  both, and the backup as a third key keeps a lost computer from stopping releases); the same key copied to both (it then
  exists twice, and one computer's copy can't be dropped alone); a hardware key that goes from computer to computer
  (ssh-keygen's `ed25519-sk`, a slightly different signature for Leaf to check, a touch at each release). Superseded
  by D12.
- **D12. Where the key lives** (asked by the user on 2026-11-26, after the recommendation to keep it on their
  computers): in GitHub, as the secret of an environment that only `leaf-*` tags may use and that waits for the user's
  approval, used by a job that runs no build tool and no third-party action; a backup key offline, to sign the release
  that drops a leaked key. The user chose it knowing that whoever controls the GitHub account or the release workflow
  can then sign an update, which a key on their computers prevented at the cost of one command and a 1 GB download per
  release. The count stays (`REQUIRED_SIGNATURES`, 1).
- **D13. Signing on a computer as well** (asked by the user on 2026-11-26, after D12): either way signs a release, as
  Leaf counts a signature from any trusted key. The draft no longer waits for the sign job, and `sign-release.sh` signs
  on a computer, with the same script as the workflow and the checks of the program of 2026-11-22 (the tags,
  `AppConstants`, every file's attestation), in shell rather than Kotlin, so a computer needs no JDK. The user was told
  that with one signature enough this adds a way to sign, not safety; requiring both would, at the cost of a computer's
  step at every release.

## 10. Step 0 (2026-11-22)

On macOS 27.2.1, with `docs/fork/probes/auto-update-probe.sh`: a small Java app, packaged and signed as Leaf is
(jpackage from the JBR SDK 25.0.4.1, ad hoc, hardened runtime, Leaf's three entitlements, no Team ID), built as version
1 and version 2. Leaf's own install wasn't touched.

- **(a) It replaces itself, in `/Applications` too.** Version 1 copied version 2 next to its own bundle with `ditto`,
  started a shell script and exited. The script waited for it to end, renamed the bundle aside and version 2 into its
  place, ran `lsregister -f` and `open`, and removed the old copy. Every step succeeded each time, and macOS showed no
  prompt: from a folder of its own, and from `/Applications`.
  - Version 2 started from the same path in 5 of 6 runs in `/Applications`, and in every run from the folder. The sixth
    run looked for it only 2 seconds after the script ended, and its TCC log had `open` refused Apple Events: the old
    copy, still responsible for the script, has the hardened runtime without `com.apple.security.automation.apple-events`,
    and TCC couldn't read its binary ("spooky magic") while the script deleted it. In no other run did TCC check Apple
    Events. So the new Leaf deletes the old copy once it runs, and the script puts the old copy back when the new one
    hasn't started within 30 seconds (section 3).
  - Not tried: a bundle that Finder copied from a DMG, as users install it (the test bundles were copied by `ditto`), one
    that another user installed, and a build signed with a Developer ID, where App Management compares Team IDs.
- **(b) No quarantine.** A file that the app wrote and one that it downloaded over HTTPS (`java.net.http`) have
  `com.apple.provenance` only, no `com.apple.quarantine`, as its `Info.plist` has no `LSFileQuarantineEnabled`. The
  flag depends on the app, not on the HTTP library, so a DMG that Leaf downloads with Ktor gets none either, and the
  `xattr` step isn't needed.
- **(c) The bundle.** `java.home` is `<bundle>/Contents/runtime/Contents/Home`, and jpackage's launcher sets
  `jpackage.app-path` to `<bundle>/Contents/MacOS/<name>`, though `Leaf.cfg` doesn't list it. Leaf takes
  `jpackage.app-path`, and `java.home` without it. jpackage's Windows launcher should set it to `Leaf.exe`, which section
  4 needs: to check on Windows.
- **(d) The release DMG.** 1.10.0's DMG mounted out of sight, its `Leaf.app` copied with `ditto` and unmounted in about
  5 seconds; the copy takes 294 MB, passes `codesign --verify --deep --strict` ("valid on disk", "satisfies its
  Designated Requirement"), and has the bundle ID `io.github.zzhelev.leaf` and the version 1.10.0. macOS 27 warns that
  `hdiutil attach -nobrowse -readonly -mountpoint` is deprecated, for `diskutil image attach --mountOptions nobrowse
  --readOnly --mountPoint`, which works the same; Leaf uses `diskutil image` where macOS has it.
- **Room on the disk:** the prepared copy (294 MB) sits next to the installed app until the swap, and the old copy until
  the script removes it.

So macOS needs no fallback in the usual case. "Open the update" stays for a folder that can't be written and a
translocated copy.

## 11. Step 1 (2026-11-22, changed on 2026-11-26)

Built on the branch `feature/auto-update`. The first version signed on the user's computers only, with a Kotlin program
(`release-signing`); on 2026-11-26 the key moved to GitHub (D12) and signing on a computer stayed as the other way (D13),
in shell. The Kotlin program was removed before it was committed.

- **`release-manifest`** (`dev.app.leaf.releasemanifest`, kotlinx.serialization only), a module of its own (D2), as
  `common` has no serialization. Leaf will use it in step 2:
  - `ReleaseManifest.kt`: the manifest (`ReleaseManifest`, `ReleaseFile`, `parse`), `ReleaseFileKind` with each kind's
    key and file name as the release workflow names it, the addresses (`releaseFileUrl`, `releasePage`,
    `signatureFileName`), and `isReleaseVersion`.
  - `SshSignatures.kt`: `Ed25519PublicKey` from a `.pub` line, and `verifySshSignature`, the SSHSIG check with the JDK's
    Ed25519: the signer's key, the namespace `leaf-release`, SHA-512, and the signature.
  - `ReleaseSignatures.kt`: `TRUSTED_RELEASE_KEYS`, read from the resource `trusted-release-keys` (no keys until the
    user makes them; a file that can't be read trusts none), `REQUIRED_SIGNATURES` (1), and `checkReleaseSignatures`,
    which counts each different trusted key whose file holds its valid signature, and never takes fewer than one.
- **The scripts,** next to the module's build file, POSIX shell:
  - `sign-manifest.sh` writes and signs the manifest (`sha256sum` or `shasum`, `printf`, `awk`, ssh-keygen). It checks
    the version, the code and the key name before they go into file names and the manifest, and writes nothing unless
    every file is there and the signature checks out against `trusted-release-keys`.
  - `attach-manifest.sh` attaches a signed manifest through `gh`, only the signatures when the release has the same
    manifest, and nothing when it has another.
  - `sign-release.sh` signs on a computer (section 2), with the other two.
  - Each makes its temporary folder from `TMPDIR` itself: macOS's `mktemp -d` ignores it.
- **The workflow:** the `sign` job and the `attach` job (section 2); `release` makes the draft without waiting for them,
  from the build jobs' artifacts only (`leaf-*`). Each build job attests its files before writing the `.sha256` files
  (`actions/attest@v4`, `id-token: write` and `attestations: write` for those jobs only). `dtolnay/rust-toolchain`,
  `softprops/action-gh-release`, and the sign and attach jobs' actions are pinned to commits.
- **Tests** (44): `ReleaseManifestTest`, `SshSignaturesTest`, `ReleaseSignaturesTest` (signatures from the real
  ssh-keygen, with `ssh-keygen -Y verify` as a second opinion: another namespace, another key, SHA-256, an RSA key,
  broken armour, 1 and 2 required, a key under two names, a signature in another key's file; the keys file, and that
  it's the one Leaf reads), `SignManifestScriptTest` (the script as the workflow runs it: Leaf reads its manifest and
  accepts its signature, a missing file, a key that Leaf doesn't trust under that name, no key, versions, codes and
  names that can't go into a file name, Leaf's own keys file by default) and `SignReleaseScriptTest` (signing on a
  computer against a release in a folder, through a stand-in for `gh`, and a repository with the tag: a release without
  a manifest, one that the workflow signed, where both signatures count, one with another manifest, a failed
  attestation, a file the workflow didn't build, a missing file, the tags, `APP_VERSION`, an untrusted key, the
  downloads deleted or kept, a signature file not named after a key). 25 mutations of the checks: 24 were each caught by a
  named test; the 25th took out the parser's skipping of comments, which changed nothing, as `#` starts no key name,
  and that code went.
- **Not tried yet:** the jobs on GitHub, which need the keys, the environment and a tag.

### Setting up the keys and the environment

Once, by the user, as the private keys go through nobody else:

1. **The environment**, before the secret: GitHub → zzhelev/Leaf → Settings → Environments → New environment,
   `release-signing`. Required reviewers: zzhelev. Deployment branches and tags: Selected branches and tags, with a tag
   rule `leaf-*`. A workflow that names an environment that doesn't exist creates it without these rules.
2. **The `github` key**, without a passphrase, in a folder of your own:
   `ssh-keygen -t ed25519 -N '' -C 'leaf-release github' -f <folder>/leaf-release-github`.
3. **The secret:** `gh secret set LEAF_RELEASE_KEY --env release-signing --repo zzhelev/Leaf <
   <folder>/leaf-release-github`, then delete `<folder>/leaf-release-github`, keeping its `.pub`.
4. **Each computer that signs**, with a passphrase: `ssh-keygen -t ed25519 -f ~/.ssh/leaf-release -C
   'leaf-release mac'`.
5. **The backup**, with a passphrase: `ssh-keygen -t ed25519 -C 'leaf-release backup' -f <folder>/leaf-release-backup`,
   then keep the private key in a password manager and delete it from the disk.
6. **Leaf's trusted keys:** add a line per key to
   `release-manifest/src/main/resources/dev/app/leaf/releasemanifest/trusted-release-keys`: `github`, `mac` (a name per
   computer) and `backup`, each followed by its `.pub` line. Public halves are safe to share. From the commit that adds
   them, a tag's sign job signs, and so does `sign-release.sh` on those computers.

Done: `github` since 1.11.0, and `mac` and `backup` since 2026-12-07, in the first release after 1.11.4. A copy of Leaf
trusts only the keys of its own list, so until most copies have that release, a release that the Mac signs should be
signed by `github` too (attach-manifest.sh attaches both signatures to the one manifest).

## 12. Step 2 (2026-11-27)

Built on `feature/auto-update`, in `A/updates/`, next to the update check. Step 4's updater calls it (section 14).
`app` now depends on `release-manifest`.

- **Which file** (`ReleaseFileKinds.kt`: `RunningLeaf`, from the JVM's properties and the jar that Leaf's classes come
  from, and `releaseFileKindOf`), section 4's rules: a packaged macOS app on Apple Silicon takes the DMG; a packaged
  Windows app on x64 the installer when `unins000.exe` is next to its launcher (`jpackage.app-path`), else the portable
  ZIP; on Linux, jpackage's launcher (the `.deb`) or the packaged jar, for its CPU (`amd64` or `x86_64`, `aarch64`).
  A dev run, an Intel Mac, another CPU, and a Windows launcher without a folder get none.
- **Checking** (`ReleaseUpdates.verify`, from `latest.json`'s release), in order:
  1. a file for this Leaf, or `ByHand(NOT_FOR_THIS_LEAF)`, and nothing is fetched;
  2. `appVersion` three numbers, or refused, and nothing is fetched;
  3. a trusted key at all, or `ByHand(NO_TRUSTED_KEYS)`: until `trusted-release-keys` has keys, every release is
     downloaded by hand, as today;
  4. the manifest: none (404) is `ByHand(NO_MANIFEST)`, over 64 KB refused;
  5. each trusted key's signature file: a missing one counts as none, and so does one over 8 KB; then
     `checkReleaseSignatures`, which must find `REQUIRED_SIGNATURES`;
  6. a later `format` is `ByHand(NEWER_FORMAT)`;
  7. the manifest's version and version code are `latest.json`'s, and the code is newer than this Leaf's;
  8. the kind's file, or `ByHand(NO_FILE_FOR_THIS_LEAF)`: its name must be the kind's for that version, as it goes
     into the address and the updates folder, its SHA-256 64 lower-case hex digits, its size from 1 byte to 1 GiB.

  It ends as `Verified` (the manifest, the kind, the file and its address), `ByHand(reason)` (today's button, which
  opens the release page), `Refused(reason)` (the user will be told why, and offered the release page) or
  `Failed(reason)` (the network, a proxy, the server: try again).
- **Downloading** (`ReleaseUpdates.download`): into `<app data>/updates/`, which keeps only that file, deleting what an
  earlier update left there; a complete file already there isn't downloaded again. It's written as `<name>.part`, at
  most one byte past the manifest's size, so that an answer that doesn't end can't fill the disk, hashed as it's
  written, then: larger, or another SHA-256, is refused and deleted; shorter is a failure (a dropped connection, which Ktor's CIO engine ends without an error), and deleted too;
  otherwise it's renamed into place. Cancelling deletes the `.part`. Progress is the bytes written and the size.
- **Requests** go through Leaf's own clients, with the proxy that git-lfs would use for each address
  (`ProxySettings.forRequestWithoutRepository`, as the update check), TLS certificates checked. GitHub answers a release
  file with a redirect to its file servers, which the same client follows, so a redirect to a host that `NO_PROXY`
  lists still goes through the proxy, as with LFS.
- **Tests** (26): `ReleaseUpdatesTest` (a local server that serves release folders, with releases signed by
  `sign-manifest.sh` and keys that the real ssh-keygen makes: each check, each kind's file, the download and its
  progress, a changed, larger, shorter or missing file, an answer that doesn't end, one downloaded before, what an
  earlier update left, a redirect, Cancel, the proxy asked for each address) and `ReleaseFileKindsTest`. 23 mutations
  of the checks were each caught by a named test, one after a test was added: reading on past the manifest's size,
  which only an answer that doesn't end shows.
- **Not tried yet:** a real release, which needs the keys, and Windows, where `jpackage.app-path` and `unins000.exe`
  are still to be seen.

## 13. Step 3, macOS (2026-11-27)

Built on `feature/auto-update`, in `A/updates/MacUpdates.kt`, as section 3 has it, with what step 0 proved. Step 4's
Restart now and When Leaf quits start an install (section 14).

- **Where Leaf is** (`macBundleOf`, `macInstallPlace`): the bundle from jpackage's layout only, the launcher
  `<bundle>/Contents/MacOS/Leaf` (`jpackage.app-path`), else `java.home`, `<bundle>/Contents/runtime/Contents/Home`. A dev
  run on IntelliJ's runtime (`IntelliJ IDEA.app/Contents/jbr/Contents/Home`) has none. A translocated copy and a folder
  that can't be written are installed by hand, from the DMG.
- **Preparing** (`MacUpdates.prepare`): mounts the DMG out of sight, at a folder of its own in the updates folder
  (`diskutil image attach --mountOptions nobrowse --readOnly --mountPoint`, or `hdiutil attach -nobrowse -readonly` where
  macOS has no `diskutil image`), copies its Leaf.app with `ditto` next to the installed one as `.Leaf-<version>.app`,
  and checks the copy: `codesign --verify --deep --strict`, the bundle ID `io.github.zzhelev.leaf` and
  `CFBundleShortVersionString`. It unmounts (`hdiutil detach`, forced when it must) whatever happens, deletes the DMG
  once the copy checks out, and otherwise keeps no copy.
- **Installing** (`MacUpdates.startInstall`): writes `install.json` (both versions and the paths) and
  `install-macos.sh` into the updates folder, and starts the script with Leaf's process; the caller then quits. The
  script, each step in `install.log`:
  1. waits for Leaf to quit, 2 minutes at most; after that it says that Leaf didn't quit, and moves nothing;
  2. renames the bundle to `.Leaf-<from>-old.app` and the copy into its place; a rename that fails puts the old one
     back and opens it;
  3. `lsregister -f`, then `open`; at When Leaf quits (step 4, `reopen = false`, `LEAF_UPDATE_REOPEN=0`) it stops here,
     opens nothing, and the new Leaf finishes the install when the user next opens it; a rename that fails then opens
     nothing either;
  4. waits for the new Leaf to delete the old copy: 30 seconds, then for as long as anything runs from the new bundle
     (`pgrep`), 2 minutes more, so that a slow start isn't undone. When nothing runs from it, the new app goes to
     `.Leaf-<to>-failed.app`, the old one comes back, and it's opened.

  A line `failed: <reason>` in the log is what the next start tells the user.
- **The next start** (`MacUpdates.finishAtStart`, early in `App.start`, on macOS): the new version, from the same
  bundle, deletes the old copy, which tells the script that it runs, and a failed copy; the old version, back, deletes
  the prepared and the failed copies and takes the reason from the log. Both keep what came of it in
  `install-outcome.json`, which `takeOutcome` gives once, for step 4's strip or dialog. Another version, or
  another copy of the same one, leaves the install as it is.
- **Tests** (11): `MacUpdatesTest`. Preparing runs against DMGs that `hdiutil create` makes, holding an app signed ad
  hoc as jpackage signs Leaf: the copy and its checks, another bundle ID, another version, a resource changed after
  signing, a DMG without Leaf.app, a file that isn't a DMG, nothing left mounted. The script runs against app folders in
  a temporary folder, with stand-ins for `open` and `lsregister`, so that LaunchServices never sees a test's app, and
  the test playing the new Leaf: updated, a new Leaf that doesn't start, one that starts slowly, a bundle that can't be
  moved, a Leaf that doesn't quit; and the next start's records. 19 mutations of the checks and the script were each
  caught by a named test.
- **Gatekeeper and fake apps:** nothing may run from inside a folder named `*.app` that isn't a signed app. Gatekeeper
  kills such a program and tells the user that "“Leaf” is damaged" and should go to the Trash, as it did three times on
  2026-11-27 while the slow start's stand-in ran a launcher inside its fake bundle, and a manual check ran a copy of
  `sleep` inside one. The stand-in now starts a shell whose command line only names the launcher's path, which is what
  the script's `pgrep` looks for; a run of all the tests then had no Gatekeeper rejection. A script that outlives its
  test, as some of step 4's mutations made it, calls stand-ins that are being deleted, which Gatekeeper rejects too,
  without a dialog, as they aren't in a bundle; each test now stops what it started, by its folder (`pkill -f`).
- **Not yet:** the end to end run with a test build that trusts a test key and reads a local `latest.json` (D9), which
  wants step 4's way to start an update; then the Linux jar and `.deb`, and Windows.

## 14. Step 4, the UI (2026-11-27)

Option A of the Design artifact "Leaf updates from Leaf" (https://claude.ai/artifact/YRtwnGtuXnFEfEyDUaccDx), chosen by
the user over B (a popover and the bottom bar's button) and C (a strip under the toolbar): one dialog walks through the
update, and the bottom bar shows where it is. The user renamed the download's "Hide" to "Run in background" on the
mockup. Built on `feature/auto-update`.

- **The updater** (`A/updates/AppUpdater.kt`, an app singleton): `UpdateProgress` is where the update stands, one for
  every tab: `Checking` the manifest, `Offered` (the size), `Downloading`, `Preparing` (the file's check and macOS's
  copy), `Ready` (with `atQuit` for When Leaf quits), `ByHand`, `Refused` and `Failed` (with whether it was the download,
  for Try again). `offer` checks a release unless it's under way for it or a newer one (a failed one is checked again);
  `download`, `cancelDownload`, `tryAgain`, `installAtQuit` and `restartNow` move it on. Each step has a number, so that
  a step that was cancelled or replaced changes nothing; a newer release starts over and deletes the older one's prepared
  copy. A download shows its progress about every half percent, and its end.
- **Installers** (`A/updates/UpdateInstaller.kt`): `MacInstaller` wraps step 3's `MacUpdates`, and says why Leaf can't
  install (`macInstallPlace`), which turns a release that checks out into `ByHand`. Windows has `ByHandInstaller`
  until step 3 builds its installers: "Leaf can't install an update itself on Windows yet.", and the dialog offers the
  release page, as before. Linux had it too, until section 17, and Windows until section 18. `ReleaseUpdates` is behind
  `UpdateReleases`, for the tests.
- **Restart and quit:** Restart now asks the app to quit (`restartRequests`), as any quit, so the quit dialog asks first
  about a conflict resolver's unsaved work; Cancel there clears the request (`restartCancelled`). The app's exit
  (`App.kt`'s `quitNow`) calls `installAtExit`, which starts the install only when the user asked: a restart
  (`reopen = true`) or When Leaf quits (`reopen = false`, step 3's script then opens nothing). `App.start` calls
  `AppUpdater.start`, which finishes the last run's install and keeps its outcome.
- **The dialog** (`CheckForUpdatesDialog`, `UpdateDialogContent` for tests, `CheckForUpdatesViewModel`): every way in
  (the bottom bar, Check for updates in the Actions list, the Welcome page, the macOS Help menu, Settings › Updates)
  opens it. It checks when it opens, unless a release is known or under way, and hands a release to the updater, which
  checks its manifest at once, so that the size or the reason to install by hand shows before Update. Its states:
  "Leaf 1.11.0 is available. You have 1.10.0." with What's new (the release page) and "182 MB download", Later or Update;
  the download's bar and "64 of 182 MB", Cancel download or Run in background; "Checking Leaf 1.11.0…" while the file is
  checked and copied, which nothing cancels; "Leaf 1.11.0 is ready.", When Leaf quits or Restart now; by hand, with why,
  and Open the release page; refused or failed, with why in red. Closing it stops nothing.
- **A failed install** opens the dialog once, in the tab that shows (`App.kt`), with "Leaf 1.11.0 wasn't installed, so
  Leaf 1.10.0 is back." and the script's reason, Close or Try again, which checks again. The plan had `ErrorDialog`; the
  update dialog has Try again. Step 3's script now says "Leaf 1.11.0 didn't start." for a new Leaf that doesn't, as the
  dialog says the rest.
- **The bottom bar** (`UpdateButton`, `updateButtonOf`, `UpdateBarButton`): "Update 1.11.0 available", "Downloading
  1.11.0" with a bar and the percent, "Preparing 1.11.0…", and "Restart to update to 1.11.0" in the main action's
  colours. A click opens the dialog, where it opened the release page. The percent is as wide as "100%", in digits of
  one width (`DownloadPercent`, 2026-12-04): the bar keeps the button at its right, so its left edge moved a few pixels
  each time the number got wider or narrower.
- **After an update:** a strip under the toolbar of every repository tab, "Leaf was updated to 1.11.0." with What's new
  and ×, the success strip's colours (`UpdatedStrip`), until it's closed. The Welcome page has none.
- **The setting** (D3): Settings › Updates, a page under Network: "Download updates in the background", off
  (`AppConfig.DownloadUpdatesInBackground`, key `download_updates_in_background`), and Check now, which opens the dialog.
  On, a release that is found is checked, downloaded and prepared, and the bottom bar says Restart to update; it still
  installs only at a restart or a quit that the user asked for.
- **Tests** (56): `AppUpdaterTest` (17: each step with stand-ins for the server and the installer, a cancelled download
  that reports later, refusals and failures and Try again, installing only when asked and how, a newer release, the
  setting, the last run's outcome, macOS's installer's reasons and discard), `UpdateDialogTest` (14, rendered: every
  state's texts and what its buttons do; PNGs in both themes with `LEAF_RENDER_DIR`), `UpdateUiTest` (5: the button's
  states, its colours from pixels, the strip, Settings › Updates), `CheckForUpdatesViewModelTest` (5, against a local
  server: the check handed to the updater, a known release that isn't checked again, a failed install said once),
  `MacUpdatesTest` (2 more: When Leaf quits swaps without opening, and a swap that fails then opens nothing) and
  `DownloadUpdatesInBackgroundSettingTest` (2). 31 mutations of the updater, the dialog, the button, the script and
  the setting were each caught by a named test, one after its test waited for the script to end: a swap that fails at
  When Leaf quits opening Leaf, which the test had checked before the script got there.
- **Not covered by a kept test:** `App.kt`'s part (a restart's quit, the install at exit, the failed install's dialog in
  the tab that shows), the repository page's strip and button, and Settings opening the dialog over itself, which need
  the window or the Dagger graph.
- **Not yet:** the end to end run with a test build that trusts a test key and reads a local `latest.json` (D9), now
  that the dialog can start an update; "Open the update" for a macOS copy that can't update itself (the plan shows the
  DMG in Finder; it opens the release page); Windows and Linux installers; the docs of step 5.

## 15. Downloads that take longer than 15 seconds (2026-12-04)

The first real update, 1.11.0 and 1.11.1 to the next release, failed on the user's Mac: each try stopped 15 s into the
183 MB DMG, with Ktor's `HttpRequestTimeoutException` and GitHub's signed download link, over a thousand characters,
as the dialog's error.

- **The cause:** Ktor's CIO engine gives up on a request 15 s after it starts, the body included
  (`CIOEngineConfig.requestTimeout`), unless the client has the `HttpTimeout` plugin. Leaf's direct clients
  (`createHttpClient`, `createHttpClientWithoutTlsVerification`) had none, so every download that took longer failed:
  the update's DMG on a connection slower than about 100 Mbit/s, and a large Git LFS object too. The clients through a
  proxy run on OkHttp, which has no such limit.
- **The fix:** both direct clients install `HttpTimeout`: no limit on a whole request, 10 s to connect, and
  `HTTP_IDLE_TIMEOUT_SECONDS` (30) without a byte either way, as the clients through a proxy already had.
- **The message** (`updates/RequestFailures.kt`, option A of the two drawn for the user): a sentence for an address that
  isn't found, a connection that isn't made, one that goes quiet for 30 s, and a request that takes too long; else the
  exception's message without Ktor's `[url=…]` details and with any other URL cut to its host. The dialog stayed 360 dp
  wide; it's 380 dp since 2026-12-04, as 360 left "tabs." alone on the ready note's second line. The log keeps the
  exception.
- **1.11.0 and 1.11.1 keep the bug:** on a slower connection, they can't download the release that fixes it, which has
  to be installed by hand once. Its release notes say so.
- **Show details** (the user's idea, 2026-12-04, as mocked up: a log nobody finds tells no one about a bug like this):
  under a failed check's or download's message, "Show details", closed at first (`ErrorDetails`, `ui/dialogs/`), opens
  what a bug report needs in the code font, selectable, at most 160 dp before it scrolls, with Copy ("Copied" for 2 s).
  `requestFailureDetails` writes it: what Leaf runs on (`runtimeDescription`, the log's first line), what it was doing
  ("Downloading <url>", "Fetching <url>", "Checking <url>"), what the server answered, and for a download how far it got
  (`downloadStoppedAt`: "Stopped after 15.0 s, at 41.2 of 183.3 MB", which would have shown this bug at a glance), then
  the exception with up to three causes, every URL without its query. `UpdateCheck.Failed`, `ReleaseVerification.Failed`,
  `UpdateDownload.Failed`, `UpdateProgress.Failed` and `UpdateDialogState.CheckFailed` carry it as `details`; a refusal
  or a failed install has none, as their reasons say all Leaf knows. `ErrorDialog`'s stack trace, behind a double-click
  on its icon, could take the same row.
- **A download that Leaf stops early** (2026-12-04, found when CI failed on `d46fea70`): Leaf reads the file on
  `Dispatchers.IO` and stops one byte past its size. Ktor's cleanup after `execute` then sometimes waited for the rest
  of the body: in about one of ten tries against a body that doesn't end, until CIO's 15 s limit before the fix, and
  with no limit after it (the probes stopped it at 20 s). Cancelling the response once Leaf stops (`downloadTo`) ends
  it. Reading on the caller's own coroutine, as the manifest's `fetch` does, didn't hang in 600 tries.
  `ReleaseUpdatesTest` refuses such a file 200 times in a row, about 1 s, which met the hang in each of 4 runs without
  the cancel.
- **Tests:** `ReleaseUpdatesTest` (a download that takes 17 s finishes; a dropped one's and a 500's details),
  `HttpClientsTest` (both direct clients have the plugin), `RequestFailuresTest` (each message, Ktor's own and OkHttp's;
  the details, queries left out, causes), `UpdatesRepositoryTest` (a check's details), `UpdateDialogTest` (Show details,
  Hide details, Copy onto the clipboard, a failed check's; a PNG of it open with `LEAF_RENDER_DIR`).

## 16. How often Leaf checks (2026-12-04)

- **Request:** the user's: every 5 minutes is too often for such software; when Leaf starts and every 4 hours is
  enough.
- **Now** (`UpdatesRepository`): a check when Leaf starts (when the first tab looks at the update, as before), then one
  every 4 hours (`UPDATE_CHECK_INTERVAL`). A check that fails, as at a start before the network is up, is tried again
  after 30 minutes (`FAILED_UPDATE_CHECK_RETRY`), until one gets an answer. "Check for updates" checks at once, as
  before, and doesn't move the next check.
- **Time asleep counts** (`waitFor`): the 4 hours pass on the system's clock or while Leaf runs, whichever comes first,
  looked at once a minute. A delay alone may not count the time that the computer sleeps, so a Leaf left open overnight
  would check hours after the Mac wakes up. The time that Leaf runs makes up for a system clock that is set back.
- **Releases:** an installed Leaf shows a new release at its next check, up to 4 hours after `latest.json` names it, or
  at once with Check for updates. 1.11.4 and older check every 5 minutes until they're updated. `/leaf-release` says
  so.
- **Tests:** `UpdatesRepositoryTest`: the intervals, a failed check tried again sooner while the one that finds the
  update waits the whole interval, the system's clock moving on as while the computer sleeps, and one that is set back.
  3 mutations (no system clock, no time that Leaf ran, no retry) were each caught by a named test.

## 17. Step 3, Linux (2026-12-07)

Section 3's plan for the jar and the `.deb`, built in `A/updates/LinuxUpdates.kt`, with the two installers in
`UpdateInstaller.kt` (`LinuxJarInstaller`, `LinuxDebInstaller`). `installerFor` picks the `.deb`'s when
`jpackage.app-version` is set, which on Linux only the `.deb`'s launcher does, and the jar's otherwise. What both
systems' installers share (the record, the outcome, the log, running a command, deleting without following links) moved
from `MacUpdates.kt` to `InstallFiles.kt`, unchanged; `MacInstallWaits` is `InstallWaits`.

- **The jar** (D6, its path kept):
  - **Where** (`linuxJarOf`, `linuxJarPlace`): the jar that Leaf's classes come from, when its manifest says
    `Leaf-Packaged`, followed to its file when it's a link, so that the link goes on pointing at Leaf. A folder that
    can't be written is installed by hand ("Leaf can't write to /opt/apps."), with the release page.
  - **Preparing** (`prepareJar`): the download is copied next to the jar as `.Leaf-<version>.jar`, with the jar's POSIX
    permissions, and checked: a jar whose manifest has `Leaf-Packaged: true`, Leaf's `Main-Class` and the release's
    `Implementation-Version`. The download is deleted once the copy checks out; otherwise no copy is kept.
  - **Installing** (`startJarInstall`, `install-jar.sh` in the updates folder): as macOS's script, step for step. It waits
    for Leaf to quit (2 minutes at most; a process that ended but that nothing has reaped yet, a zombie, counts as quit,
    by `ps -o stat=`, as `kill -0` still finds it), renames the jar to `.Leaf-<from>-old.jar` and the copy into its place (a rename
    that fails puts the old one back and starts it), then, at a restart, starts the jar with Leaf's java and options
    (`javaCommandOfThisLeaf`: `java.home`'s `bin/java` and the JVM's input arguments, which include what JBR's launcher
    adds, such as `-Dawt.toolkit.name=XToolkit`, then `-jar <jar>`, without Leaf's own arguments, as a path given there
    would open a second tab), out of the script's way, and notes its process.
    The new Leaf deletes the old jar when it starts; when it hasn't after 30 seconds and its process has ended, the new
    jar goes to `.Leaf-<to>-failed.jar`, the old one comes back, and it's started. When Leaf quits, the script swaps and
    starts nothing.
  - **The next start** (`finishAtStart`): as macOS's, with the jar's path in place of the bundle's.
- **The `.deb`** (D5):
  - **Where:** jpackage's launcher (`jpackage.app-path`, `/opt/leaf/bin/Leaf`). Without one, or without `apt-get`, it's
    installed by hand.
  - **Preparing** (`prepareDeb`): `dpkg-deb --field <deb> Package Version Architecture` must say `leaf`, the release's
    version (jpackage writes it as it is, `1.12.0`; a release number, `1.12.0-1`, counts too), and `amd64` or `arm64` as
    the kind. The `.deb`
    stays in the updates folder, where apt installs it from, and `install.json` keeps it (`recordDeb`), so that the
    next start of that version, however it was installed, says Leaf was updated and deletes it. A newer release that
    starts over deletes both.
  - **Installing** (`installDeb`, `UpdateInstaller.installNow`): Install and restart runs
    `pkexec <apt-get> install -y -o DPkg::Lock::Timeout=120 <deb>` while Leaf runs; the desktop's polkit agent asks for
    the password. apt waits up to 2 minutes for another apt (an unattended upgrade) to let go of dpkg's lock. Then
    `dpkg-query` must say the package is the release's version. pkexec's 126 (the prompt closed) goes back to ready, and
    nothing changed. Its 127 with "No authentication agent", or, from Ubuntu 24.04's polkit 124 when Leaf has no
    terminal, "Error creating textual authentication agent", means that nothing can ask for the password, and goes to
    the terminal's command. Any other 127 ("Not authorized", as when an agent ends while it asks) is a failure with
    pkexec's message; anything else is a failure with apt's last `E:` line. Show details has everything printed, and Try
    again installs again without downloading.
  - **The restart** (`startRestart`, `restart-after-apt.sh`): once installed, Leaf asks to quit as Restart now does; at
    the quit, a script waits for Leaf to end and starts the launcher, which is now the new version's. There's nothing to
    put back: apt replaced the files. A quit that the user cancelled (unsaved work in the conflict resolver) leaves
    "Leaf 1.12.0 is installed." with Restart now; a plain quit starts nothing, and the next start is the new version.
  - **Without pkexec** (WSL, minimal systems), or without a polkit agent: the dialog shows
    `sudo apt install ~/.config/leaf/updates/Leaf-1.12.0-linux-amd64.deb` (`aptInstallCommand`: `~/` for the home
    folder, quotes only when the shell needs them), with Copy command. apt asks nothing more for it, as nothing but
    Leaf changes. The restart script waits for a zombie as the jar's does.
- **The updater** (`AppUpdater`): `UpdateInstaller.wayOf` says how a prepared update installs (`InstallWay`: `AtRestart`
  for macOS and the jar, `Now` for the `.deb` with pkexec, `ByCommand`), and `installNow` installs it while Leaf runs.
  `UpdateProgress` has `Ready(installsNow)`, `Installing`, `Installed`, `ByCommand`, and `Failed(whileInstalling)`. An
  update that installs now has no When Leaf quits, starts nothing at exit until it's installed, and asks for the
  restart only once it is; the request comes before `Installed` shows, so that a cancelled quit is seen as one. While it
  installs, or once it's installed, a newer release waits, and a failed install isn't checked or downloaded again when
  the dialog opens.
- **The dialog** (`CheckForUpdatesDialog`): the `.deb`'s ready state says "Leaf asks for your password to install it,
  then opens again on 1.12.0, with the same tabs.", with Later and Install and restart; then "Installing Leaf 1.12.0…"
  with a moving bar, "Enter your password when your system asks for it." and Run in background; "Leaf 1.12.0 is
  installed." with Restart now; and where Leaf can't ask for the password, "Leaf can't ask for your password on this
  system. Install it from a terminal, then restart Leaf:", the command in the code font, selectable, and Copy command
  ("Copied" for 2 s). A failed install says "Leaf couldn't install 1.12.0.". The bottom bar says "Installing 1.12.0…"
  meanwhile, and Restart to update once it's installed.
- **The test build (D9)** (`TestUpdates`, the `writeTestUpdates` task in `app/build.gradle.kts`):
  `-PleafTestUpdates=<address> -PleafTestReleaseKey=<a key's .pub file>` writes `test-updates.properties` next to
  `TestUpdates`, and such a Leaf reads `<address>/latest.json` and `<address>/releases/download/leaf-<version>/<file>`,
  and trusts that key alone, as `test`. A build on GitHub Actions (`GITHUB_ACTIONS=true`) fails with it, a build without
  the properties drops the file, and Leaf logs it at start ("A test build: it updates from …").
- **Tests:** `LinuxUpdatesTest` (23: the jar's place, a link, a folder that can't be written; the copy and its checks;
  the script with a stand-in java that notes its options and plays the new Leaf: updated, When Leaf quits, a new Leaf
  that doesn't start, one that starts slowly, a jar that can't be moved, a Leaf that doesn't quit, a Leaf whose ended
  process nothing reaps, another Leaf; the
  `.deb`'s checks with a stand-in dpkg-deb; pkexec and apt-get stand-ins: installed, another version installed, the
  prompt closed, both of pkexec's ways of saying there's no agent, no pkexec, not authorized, a held lock, a silent
  failure; the command; the restart; the record), `AppUpdaterTest` (9 more: install now and the restart, a declined restart, no When Leaf quits, the prompt
  closed, the terminal's command at once and after pkexec, Try again without a download, a newer release while
  installing, the installers' reasons and ways), `UpdateDialogTest` (4 more, and PNGs of the new states),
  `UpdateUiTest` (the bar's Installing), `TestUpdatesTest` (3). 28 mutations of the checks, the scripts, the updater, the
  installers, the dialog and the test build: 27 were each caught by a named test; the 28th took out a guard in
  `installAtExit` against starting a `.deb` that isn't installed yet, which nothing can reach (such an update is never
  asked to restart or to wait for the quit before it's installed), and that code went.
- **End to end** (2026-12-07, Docker on the user's Mac: Ubuntu 24.04 arm64, Xvfb, xfwm4, a system D-Bus and polkitd,
  driven with xdotool, screenshots with ImageMagick). Two test builds (D9) of the real jar and `.deb`, 1.11.4 and 1.11.5,
  trusting a key made for the run and reading a local `latest.json` that names 1.11.5; the release folder signed with
  `sign-manifest.sh`. Gradle compiled on the Mac against Linux arm64's dependencies into a shared build cache, and the
  container took the classes from it, as Docker's VM, shared with other projects' containers, had too little memory to
  compile Leaf (`dpkg-deb` needed `DPKG_DEB_THREADS_MAX=1` too).
  - **The jar**, run as `java -Xmx768m -jar ~/apps/Leaf-1.11.4-linux-arm_aarch64.jar`: the bottom bar's update, Update,
    Restart now. The jar kept its path with 1.11.5 in it, the hidden copy went, the new Leaf ran with the same options,
    and said "Leaf was updated to 1.11.5." in the same tab. The first run found that Leaf's ended process, which nothing
    in the container reaped, kept the script waiting: the zombie rule above.
  - **The `.deb`**, installed with `apt-get install` and started as `/opt/leaf/bin/Leaf`: without a polkit agent, Install
    and restart showed the command (the first run found the second no-agent message above), which, run in a terminal,
    installed 1.11.5, and the next start said so and deleted the `.deb`. With polkit's text agent (`pkttyagent`)
    registered for Leaf's process, on a pseudo-terminal that typed the password: "Installing Leaf 1.11.5…", polkit's
    request, apt, and Leaf back from its launcher on 1.11.5 with the strip. An agent stopped while it asked gave "Not
    authorized", and Try again installed without downloading again.
  - **Not tried:** a desktop's graphical polkit agent, and closing it (126, tested with stand-ins); x86_64; a Wayland
    session; Debian 12.

## 18. Step 3, Windows (2026-12-07)

Built in `A/updates/WindowsUpdates.kt` and `WindowsInstallers.kt`, with the helper as a resource,
`app/src/main/resources/updates/install-windows.ps1`, as section 3 has it. **It hasn't run on a real Windows PC yet**:
the code that runs on any system was tested on macOS; the helper's tests and a real Inno Setup upgrade pass in a
workflow on GitHub's Windows runner; the administrator prompt needs a real Windows PC (below).

- **Which kind** (`windowsInstallKindOf`, from `releaseFileKindOf`): the installer when `unins000.exe` is next to the
  launcher (`jpackage.app-path`), else the portable ZIP. **Where** (`windowsFolderOf`, `windowsInstallPlace`): the
  launcher's folder. The installer needs nothing else, as it writes as administrator into the folder that it installed;
  the portable copy needs its folder and the one it's in to be written, tried by making a file there
  (`canCreateFileIn`), as UAC and Defender's Controlled folder access aren't all in a folder's ACL. Otherwise, by hand,
  with why ("Leaf can't write to C:\Program Files.").
- **PowerShell may run the helper** (`whyHelperCantRun`): asked once per run, when Leaf first checks a release, by
  running the helper with `LEAF_UPDATE_CHECK=1`. A policy that stops scripts sends the update to the release page before
  anything is downloaded ("Windows PowerShell, which installs the update, can't run scripts on this computer.", 6b of
  the mockups, chosen by the user over failing after the download). The helper runs with Windows PowerShell 5.1, from
  `%SystemRoot%\System32\WindowsPowerShell\v1.0`, which every Windows 10 and 11 has, `-ExecutionPolicy Bypass -File`,
  its instructions in `LEAF_UPDATE_*` variables rather than arguments. It must stay ASCII (a test checks), as Windows
  PowerShell reads a script without a byte order mark in the system's code page.
- **Preparing** (`WindowsUpdates.prepare`): the installer must start with `MZ`, and its SHA-256 is noted. The portable
  ZIP is unpacked next to the folder as `<folder>.update-<version>` (entries with `\` too, as Windows PowerShell's
  `Compress-Archive` writes them; one that would land outside, with `..`, a drive or an absolute path, refuses the ZIP),
  and must have `Leaf.exe` and the version in `app\Leaf.cfg`, where jpackage writes
  `java-options=-Djpackage.app-version=<version>`. Then the ZIP is deleted.
- **Installing** (`WindowsUpdates.startInstall`): writes `install.json` and the helper into the updates folder, and
  starts it in that folder, never in Leaf's, its output in `install-windows.out`. The helper, each step in its log:
  1. waits for Leaf to quit: its process, and every `Leaf.exe` that runs from the folder, as jpackage's launcher runs a
     second copy of itself, which runs Java, and waits for it. 2 minutes; then "Leaf 1.10.0 didn't quit.", or "Another
     Leaf from <folder> is still open." (which starts the old Leaf, to say so);
  2. installer: opens it so that nothing can write to it (`FileShare.Read`), checks its SHA-256 against the one noted
     when it was prepared, runs it (`ShellExecute`, so that Windows asks for permission if it must), waits, checks the
     version in `app\Leaf.cfg`. Exit code 2 is a declined prompt (below); any other failure says its exit code;
  3. portable: renames the folder aside and the new one into its place, each tried again for 30 seconds while a file is
     in use; a rename that fails puts back what moved, and starts the old Leaf. Then, as on macOS, it waits for the new
     Leaf to delete the old folder, and puts the old one back when the new one doesn't start;
  4. starts Leaf (`Start-Process`, as the user, as the helper runs as the user), unless it was When Leaf quits, and
     without the `LEAF_UPDATE_*` variables.
- **The next start** (`WindowsUpdates.finishAtStart`), for the copy in the same folder only: the new version deletes the
  installer, or the old folder, and records that it was updated; the old one, back, deletes the unpacked or failed
  folder, keeps the installer (Try again's download finds it complete, checks its SHA-256, doesn't download it again),
  and takes the reason from the log. `InstallOutcome` as on macOS.
- **The dialog** (mockups of 2026-12-07, chosen by the user): the installer's ready note "Leaf closes, Windows asks you
  to allow the installer, and Leaf opens again on 1.11.5, with the same tabs." (1a), and at When Leaf quits "Leaf 1.11.5
  installs when Leaf quits. Windows asks you to allow the installer once Leaf's window has closed." (2). The installer's
  way is `InstallWay.AtRestartAfterPermission` (`WindowsInstaller.wayOf`), which the updater carries into
  `UpdateProgress.Ready` as `asksPermission`, and which installs as `AtRestart` does. The portable ZIP keeps today's
  note. The reasons, as drawn: "Windows wasn't given permission to install Leaf 1.11.5.", "Leaf couldn't move <folder>
  aside, as a file in it is in use.", "Leaf can't write to <folder>.".
- **Shared with macOS and Linux** (`InstallFiles.kt`): the outcome, the log's reason and deleting without following
  links. Not `runCommand`, which sends `/dev/null` to a program's input, and the helper's check needs its output in a
  file, so that a PowerShell that doesn't end can't keep Leaf waiting.

**What the sources settled** (read on 2026-12-07; none of it run):

- **The helper outlives Leaf.** jpackage's Windows launcher (JDK 25's `WinLauncher.cpp`) starts a second copy of itself
  in a job object with `JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE`, which kills every process in the job when the first copy
  ends, but also `JOB_OBJECT_LIMIT_SILENT_BREAKAWAY_OK`, so a process that Leaf's JVM starts is outside the job.
- **No console window**: the JDK starts a child with `CREATE_NO_WINDOW` when its standard streams are redirected
  (`ProcessImpl_md.c`), which Leaf does, and the helper runs with `-WindowStyle Hidden` as well.
- **The installer elevates itself and passes on its exit code**: Inno Setup's `RespawnSetupElevated` starts an elevated
  copy with `ShellExecuteEx` and the `runas` verb, waits for it and exits with its code; a declined prompt makes it exit
  with 2 (`ecCancelledBeforeInstall`), which a silent install gives for nothing else. So the helper needn't run as
  administrator, and starts Leaf as the user without `runasoriginaluser` (D7).
- **`/NOCLOSEAPPLICATIONS`**: a silent install otherwise closes the programs that hold its files and restarts them, as
  administrator. The helper waits for every Leaf from the folder first, so it has none to close; the flag keeps a Leaf
  that started meanwhile from being restarted elevated.

**Tests:** `WindowsUpdatesTest` (31: 21 on any system, the 10 others on Windows only) and `WindowsInnoSetupTest` (1,
Windows and the workflow only). On any system: the folder, the kind, the version, where an update can go, the write
check, the helper check once per run, the ZIP's entries, preparing each kind, what the helper is told, the next start's
records, each kind's way. On Windows, with a `Leaf.exe` that Windows PowerShell compiles (`Add-Type`), a `.cmd` file
standing in for the installer and one noting where Leaf starts: each kind updated, When Leaf quits, a new Leaf that
doesn't start, a file held open within the wait and past it, a Leaf that doesn't quit, a declined prompt, an installer
that fails or installs another version, an installer changed after it was checked, the installer's arguments.
`WindowsInnoSetupTest` installs 1.0.0 of a stand-in Leaf, built with `leaf.iss` as it is, into a folder of its own, then
updates it with 1.0.1 through the helper. 8 mutations of the code that runs on any system were each caught by a named
test, and 4 more of the way and the dialog's notes.

**The workflow** (`.github/workflows/windows-updates.yml`, "Windows updates", chosen by the user over a VM or a
friend's PC): on `windows-latest`, by hand and on changes to the update code, the helper, its tests or `leaf.iss`. It
builds the two stand-in installers with Inno Setup, then runs `:app:test` for these tests only, and keeps the reports.
Its first run passed on 2026-12-07 (run 47813977460, 7.5 minutes): 35 tests, of which the 3 that need a POSIX shell
were skipped. Saving the Gradle cache failed there (`tar` exited with 2), so later runs start without it.

**Not verified, for Windows to show:**

- shown by the workflow on 2026-12-07: the helper as a whole, which Windows PowerShell parsed and ran in each case;
  `unins000.exe` next to the `Leaf.exe` that `leaf.iss` installs; that the runner installs into a folder without a
  prompt; that a file open in Java (`FileInputStream`, which doesn't share delete) stops a folder's rename until it's
  closed; Inno Setup's "Installation process succeeded." in its log;
- on a real PC: `jpackage.app-path` as a packaged Leaf sets it (the workflow's `Leaf.exe` is a stand-in, and the test
  gives its path); the prompt's wording, Yes, and No bringing the old Leaf back with Try again; whether the new window
  comes to the front (the helper isn't the foreground program); SmartScreen and Defender with a downloaded installer and
  a freshly unpacked folder; a portable copy in Downloads, in Program Files (by hand) and on another drive; a company PC
  whose policy stops scripts; the roaming `%APPDATA%\leaf\updates`, where the installer waits.

**Testing it on a real PC**, once a release has this and a newer release is signed (or with D9's test build): install
the older release with its installer; check for updates, Update, Restart now; say No to the prompt (the old Leaf says
why, Try again doesn't download again), then Yes (Inno Setup's window, Leaf opens on the new version, Task Manager shows
it not elevated). Then When Leaf quits. Then the portable ZIP, unpacked in Downloads, with a file of its folder open in
an editor during the restart. Keep `%APPDATA%\leaf\updates` (`install.log`, `install-windows.out`, `setup.log`) from
each run.
