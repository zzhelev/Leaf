---
name: leaf-release
description: Cut a Leaf release from origin/main, from the version bump to latest.json. Only the user starts it.
disable-model-invocation: true
argument-hint: "[patch | minor | major | X.Y.Z]"
allowed-tools: Bash("${CLAUDE_SKILL_DIR}/scripts/release-state.sh"), Bash("${CLAUDE_SKILL_DIR}/scripts/release-state.sh" *), Bash("${CLAUDE_SKILL_DIR}/scripts/next-version.sh" *), Bash("${CLAUDE_SKILL_DIR}/scripts/check-draft.sh" *), Bash("${CLAUDE_SKILL_DIR}/scripts/bump-version.sh" *), Bash("${CLAUDE_SKILL_DIR}/scripts/announce.sh" *), Bash(gh run list *), Bash(gh run view *), Bash(gh run watch *), Bash(gh release view *), Bash(gh release list *)
---

# Release Leaf

Release Leaf from `origin/main`. The argument says which version: `$ARGUMENTS`. Empty is the next patch version;
`minor` and `major` are the next of those; a version such as `1.12.0` is that version.

Where Leaf's releases stood when this skill loaded:

!`"${CLAUDE_SKILL_DIR}/scripts/release-state.sh"`

The scripts below are in `${CLAUDE_SKILL_DIR}/scripts/`. Each says what it does at its top, checks what it needs, and
fails with a sentence that says why. `gh` always gets `-R zzhelev/Leaf`: Leaf has an `upstream` remote, and `gh`
without it may pick upstream's repository.

## Rules

- **Commits:** the user's rules stand. They see each commit message before `git commit`, and the messages carry no
  trailers. Step 3 asks once for both of this release's commits and its notes; anything else to commit is asked
  separately.
- **One approval:** after step 3's yes, go through to the end without asking again, unless something fails or differs
  from what was approved. Then stop, say what happened, and ask.
- **Not yours to do:** never approve the `release-signing` environment's deployment, never change its protection,
  never move or delete a tag that was pushed, never rebase `main`. The release workflow's sign job waits for the user.
- **Your own worktree:** work in a worktree of your own at `origin/main` (step 2), never in the main checkout, which
  other sessions leave half-edited. Push with the repository's own `core.sshCommand` (CLAUDE.md, Branches and remotes).
- **Waiting:** CI and the Release Build take minutes. Wait with a command that ends when they do, run in the
  background, never by polling in the foreground.
- **Text for the user:** the notes and every message follow the user's writing rules: plain, short sentences, no
  marketing words.

## 1. Check

Stop and say why, before anything is changed, when the state above shows that:

- **CI on `origin/main` didn't succeed.** While it runs, wait for it (`gh run watch <id> -R zzhelev/Leaf
  --exit-status` in the background), and go on when it succeeds.
- **A release is under way:** a Release Build run hasn't ended, or a draft release exists. Say which, and ask whether
  to finish it (steps 5 to 7 for its version) rather than start another.
- **The last release wasn't finished:** `latest.json` doesn't announce the last tag's version. Look at that release
  (`gh release view <tag> -R zzhelev/Leaf --json isDraft`) and offer to finish it.
- **There's nothing to release:** no commits since the last tag, unless the user named a version.

Then work the version out: `next-version.sh <version on origin/main> $ARGUMENTS`.

## 2. Prepare

From the repository (any checkout of it):

```bash
git fetch origin
git worktree add -b release/<version> "$(git rev-parse --path-format=absolute --git-common-dir)/../.claude/worktrees/release-<version>" origin/main
```

Then `bump-version.sh <worktree> <version>`, which sets the four version fields (CLAUDE.md, Releases) and the version
code one higher, and refuses a version that isn't newer or whose tag exists. Look at `git -C <worktree> diff`: four
lines, in `app/build.gradle.kts` and `AppConstants.kt`.

## 3. Write the notes, and ask once

Read the last two releases' notes (`gh release view <tag> -R zzhelev/Leaf --json body --jq .body`) and write this
release's in their form, to a file in your scratchpad:

- **First paragraph:** what's new or fixed, for the people who use Leaf: what they can do now, what works that didn't.
  No class names, files or commit hashes.
- **`## Downloads`:** the last release's table and the paragraph under it, with the version changed. Change them only
  if the release workflow's files changed.
- **`## Before you upgrade`:** who can let Leaf update itself and who installs by hand. Say so whenever a fix in this
  release means older versions can't update to it by themselves.

Where it comes from: `git log --no-merges --format='%h %s%n%b' <last tag>..origin/main`, leaving out `Docs:` commits
and the version and `latest.json` commits, and what `docs/fork/CHANGELOG.md` gained (`git diff <last tag>..origin/main
-- docs/fork/CHANGELOG.md`). Read a commit's diff when its message doesn't say what changes for users.

Then show the user, together, and ask once whether to release:

- the version and version code (`1.11.1 (39) -> 1.11.2 (40)`) and the commits it releases, as a count;
- the two commit messages, exactly:
  - `Set Leaf's version to <version>`
  - `Announced Leaf <version> in latest.json`
- the notes, whole.

A change the user asks for: make it, and show what changed before going on.

## 4. Commit, push, tag

In the worktree:

```bash
git add app/build.gradle.kts app/src/main/kotlin/dev/app/leaf/AppConstants.kt
git commit -m "Set Leaf's version to <version>"
git push origin HEAD:main
git tag leaf-<version>
git push origin refs/tags/leaf-<version>
```

A push that's refused means that `main` moved: someone pushed meanwhile. Don't tag. Fetch, show the user the new
commits, and start again from step 1, as the notes don't cover them.

The tag starts the Release Build. The new commit on `main` also starts CI, which the release doesn't wait for.

## 5. The Release Build

Find the run (`gh run list -R zzhelev/Leaf --workflow release.yml --branch leaf-<version> --limit 1 --json
databaseId,url`), give the user its link, and watch it in the background (`gh run watch <id> -R zzhelev/Leaf
--exit-status`).

- **The builds** take about 10 to 20 minutes. The `release` job then makes the draft.
- **The sign job** waits for the user once the builds are done: its status is `waiting` (`gh run view <id> -R
  zzhelev/Leaf --json jobs --jq '.jobs[] | select(.name == "sign") | .status'`). Tell the user then, with the run's
  link: "Review deployments", environment `release-signing`, Approve. The `attach` job then attaches the signed
  manifest to the draft.
- **Signing on the Mac instead:** if the user rejects the sign job, they run `release-manifest/sign-release.sh
  <version>` in a terminal, as it asks for the key's passphrase. Wait for them to say it's done.
- **A failure:** show what failed (`gh run view <id> -R zzhelev/Leaf --log-failed`, the end of it), stop, and ask.
  The tag stays.

## 6. Publish

`check-draft.sh <version>` says whether the draft has every file that its signed manifest lists, their checksums, the
manifest and its signature. When it does, `publish.sh <version> <notes file>` publishes the draft with the notes, as
the latest release.

## 7. Announce

```bash
"${CLAUDE_SKILL_DIR}/scripts/announce.sh" <worktree> <version>
git -C <worktree> add latest.json
git -C <worktree> commit -m "Announced Leaf <version> in latest.json"
git -C <worktree> push origin HEAD:main
```

`announce.sh` writes `latest.json` only for a published release. When the push is refused because `main` moved,
`git -C <worktree> pull --rebase origin main` moves this one commit onto it; push again. Installed copies of Leaf find
the release at their next check: when they start and every 4 hours (every five minutes up to 1.11.4), or at once with
Check for updates.

## 8. Finish

- Remove the worktree and its branch: `git worktree remove <worktree>`, then `git branch -D release/<version>`
  (its commits are on `main`).
- If the main checkout is on `main`, `git -C <main checkout> merge --ff-only origin/main` brings it up to date. When
  that fails, as with changes of another session in the way, leave it and say so.
- Tell the user: the release's link, that `latest.json` announces it, and that "Update <version> available" shows in
  an installed Leaf at its next check, or at once with Check for updates (in the Actions list, the Welcome page,
  Settings › Updates or the Help menu), where Update tries the updater on a real release.
