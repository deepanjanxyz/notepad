# GitHub Actions workflows

One file per job, so it is clear what runs, when, and why. Anything that writes
back to a pull request does so through one sticky comment or one label, never a
stream of new comments.

## Index

| File | Workflow | Trigger | What it does |
|---|---|---|---|
| [`ci.yml`](./ci.yml) | CI | push to `main`, manual | Unit tests and a debug build after a merge. PR checks live in `universal-pr-check.yml`, so nothing runs twice. |
| [`universal-pr-check.yml`](./universal-pr-check.yml) | Universal PR Check | PR to any branch (opened, synchronize, reopened) | Build, unit tests, lint, detekt, secret scan, a base-branch baseline and the simulation in parallel jobs, then one status table on the PR and in the run summary. |
| [`simulation.yml`](./simulation.yml) | Simulation | called by `universal-pr-check.yml`, manual | Installs the debug APK plus every configured companion APK on API 26 and API 35 emulators with seeded random clicks, opens every HTML page in Chromium, Firefox and WebKit, and checks local references, CSS, JavaScript and Python. Fails on a crash, ANR, console error or broken reference. Pull requests into `main` skip it by design, so the check shows as skipped there. Called once per PR, never posts its own comment. |
| [`pr-report.yml`](./pr-report.yml) | PR Report | after `universal-pr-check.yml` finishes, fork PRs only | Posts the report a fork pull request could not post itself, by downloading the `pr-report` artifact in the base repository. Never checks out or runs the pull request's code. |
| [`i18n-check.yml`](./i18n-check.yml) | i18n Check | PR to `main` or `dev` (opened, synchronize, reopened, ready) | Scans string coverage and labels the PR `translate: pending` or `translate: complete`. |
| [`i18n-translate.yml`](./i18n-translate.yml) | i18n Translate | push to `dev`, `/translate` comment | Translates the missing strings and opens a PR against `dev`. Never commits to an existing branch. |
| [`pr-lang.yml`](./pr-lang.yml) | PR Language | PR opened or edited | Adds an English translation of a non-English PR description, in a collapsed block below the original. |
| [`version-guard.yml`](./version-guard.yml) | Version Guard | PR to `main`, manual | Requires a `versionCode` and `versionName` bump only when shipping files change. |
| [`version-bump.yml`](./version-bump.yml) | Version Bump | `/bump-version` comment | Bumps the version on that PR branch, then re-fires the guard. |
| [`auto-release.yml`](./auto-release.yml) | Auto Release | push to `main` | Builds the signed APKs and publishes the GitHub release for the merged version. |
| [`mirror.yml`](./mirror.yml) | Multi-Platform Smart Auto Mirroring | push of any branch or tag | Mirrors branches and tags to GitLab and Codeberg, and opens one `bug` issue if both fail. |
| [`pr-review-commands.yml`](./pr-review-commands.yml) | PR Review Commands | `/review`, `/test`, `/force-review`, `/add-approve-user`, `/remove-approve-user` | Runs the tests, an automated review, or edits the reviewer allowlist. |
| [`store-screenshots.yml`](./store-screenshots.yml) | Store Screenshots | manual | Captures the store screenshots on a headless emulator and uploads them as artifacts. |

## Slash commands

Commands are read from the first line of a comment on a pull request.

| Command | Workflow | Who | Effect |
|---|---|---|---|
| `/review` | `pr-review-commands.yml` | anyone in `.github/pr-reviewers.yml`, or a member | Automated review of the diff. |
| `/test` | `pr-review-commands.yml` | same | Runs the unit tests. |
| `/force-review` | `pr-review-commands.yml` | owner only | Re-runs the review, ignoring the earlier result. |
| `/add-approve-user <login>`, `/add-reviewer <login>` | `pr-review-commands.yml` | owner only | Adds a login to the allowlist. |
| `/remove-approve-user <login>` | `pr-review-commands.yml` | owner only | Removes a login from the allowlist. |
| `/bump-version` | `version-bump.yml` | write access, branch in this repo | Bumps the version and pushes it to the PR branch. |
| `/translate` | `i18n-translate.yml` | reviewer allowlist or a member | Translates what is missing and opens a PR against `dev`. |

## Secrets

| Secret | Used by | Purpose |
|---|---|---|
| `KEYSTORE_BASE64` | `universal-pr-check.yml`, `auto-release.yml` | Base64 release keystore. |
| `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` | `universal-pr-check.yml`, `auto-release.yml` | Keystore and key credentials, so the release build is really signed. |
| `GITLAB_TOKEN`, `CODEBERG_TOKEN` | `mirror.yml` | Push access to each mirror. |
| `BUMP_TOKEN` | `version-bump.yml` | Optional. With it the bump raises a pull request event and the guard re-runs on its own. |
| `COPILOT_TOKEN` | `auto-release.yml` | Optional. Adds a Copilot summary to the release notes. |
| `COMPANION_TOKEN` | `simulation.yml` | Optional. Reads companion APK releases from a private repository; a public one works with `GITHUB_TOKEN`. |

## Companion APKs in the simulation

`simulation.yml` installs a companion app next to the app under test, from the
newest release of `deepanjanxyz/EliteMemoProAPI` by default, whatever that release
is called (alpha, beta or stable). The install is not optional: a companion that
cannot be downloaded or installed fails the simulation, on every device.

Set the `SIMULATION_COMPANION_APPS` repository variable to override the list, as
comma-separated `owner/repo` or `owner/repo@channel` entries, where the channel is
`latest` (the default, newest of any kind), `stable`, or `prerelease`.

`GITHUB_TOKEN` covers everything else. No workflow needs a secret to run on a
pull request from a fork except the keystore, which only the signing jobs use.

## How the pieces fit

**Pull request gate.** `universal-pr-check.yml` runs its jobs in parallel and
cancels the superseded run on a new push. The `baseline` job runs lint and
detekt on the base revision and compares, so an existing warning is not blamed
on the pull request; it is informational and never blocks. The final `report`
job writes one table and adds a thumbs up when everything passed.

**Versioning.** `version-guard.yml` and `auto-release.yml` share one `guard` job
that calls [`../scripts/shipping-changed.sh`](../scripts/shipping-changed.sh): a
file counts as shipping only when it lands in the APK or changes how it is
built, and whitespace or comment-only edits are ignored. The guard asks for the
bump, `/bump-version` makes it, and the release reads the committed version —
nothing rewrites it later. The release validates the version, renames each APK
to `<AppName>-v<version>-<code>-<abi>.apk`, verifies the signature with
`apksigner`, and appends SHA-256 checksums to the notes.

**Localisation.** `i18n-check.yml` only reads the PR's resource files and
labels the PR. `i18n-translate.yml` is the only workflow that loads a
translation model, cached under `i18n-models-v1`, and it always delivers a new
pull request against `dev` rather than pushing to a branch. `pr-lang.yml`
handles the same problem for a PR written in another language: detection runs
first and the model is only loaded when the text is not English.

**Mirroring.** `mirror.yml` pushes to GitLab and Codeberg as two jobs, so the
run shows which host failed. A force-push happens only when the remote refused
a ref because it genuinely diverged; an auth or network failure is reported and
never forced. It only ever opens or closes the issue it opened itself.

**Screenshots.** `store-screenshots.yml` is manual: it takes the app from
`main`, the scripts from the `ci/screenshots` branch, boots a Pixel 6 on API 34
with KVM, and uploads `screenshots` and `notes-and-logs` as artifacts. The
committed set lives in `fastlane/metadata/android/en-US/images/phoneScreenshots/`.
