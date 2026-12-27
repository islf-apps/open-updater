# Open Updater

**Current version:** v1.3.1  
**Download latest APK:** [open-updater-1.3.1.apk](https://github.com/islf-apps/open-updater/releases/download/v1.3.1/open-updater-1.3.1.apk) · [Latest release page](https://github.com/islf-apps/open-updater/releases/latest)  
**Previous:** [v1.3.0](https://github.com/islf-apps/open-updater/releases/download/v1.3.0/open-updater-1.3.0.apk)

An Android app that scans GitHub releases for APK assets, compares them against the apps installed on your phone, and lets you update everything in one tap.

## Features
- **Public repos without a token:** Add GitHub users, organizations, or individual repositories and scan public releases with unauthenticated GitHub API requests.
- **Optional Personal Access Token:** Save a Fine-grained or Classic PAT for private repositories and higher API rate limits. The token stays on-device in Android Keystore-backed `EncryptedSharedPreferences`.
- **Account detection:** After you test or save a token, Open Updater reads your GitHub username and organizations so you can add them with one tap.
- **Owners and individual repos:** Track whole owners (`octocat`, `my-org`) and specific repositories (`owner/repo` or a GitHub URL). Duplicate matches are merged.
- **Version Comparison:** Compares release tags against installed Android package versions and groups apps into **Updates Available**, **Up to Date**, and **Not Installed**.
- **One-Click "Update All":** Sequentially downloads and installs all available updates (always updating Open Updater itself last). On Android 12+, apps originally installed through Open Updater update silently without per-app confirmation prompts.
- **Package matching:** Learns `owner/repo -> packageName` from downloaded APKs. If a repo is not matched yet, use **Link to installed app** to associate it with an app already on the device.
- **Hide repo:** Hide repositories you do not want in the list, then unhide them later from Settings.
- **Safe downloads:** Never forwards your GitHub token to external redirect hosts when downloading release assets.

## First-Time Setup
1. Download and install [open-updater-1.3.1.apk](https://github.com/islf-apps/open-updater/releases/download/v1.3.1/open-updater-1.3.1.apk) on your Android phone.
2. Open **Open Updater**. Optionally tap **Open Play Protect**, then the gear icon, and turn off **Scan apps with Play Protect** if Play Protect prompts or blocks sideloaded GitHub APKs. You can skip this step.
3. Add one or more GitHub owners (for example `octocat, my-org`) and/or individual repositories.
4. Optional: create a GitHub **Fine-Grained Personal Access Token** with the in-app **Create Fine-grained PAT** button, or at GitHub -> Settings -> Developer settings -> Personal access tokens -> Fine-grained tokens:
   - **Repository access:** All repositories (or select your Android repos)
   - **Permissions:** `Contents: Read-only` and `Metadata: Read-only`
   - *(Alternatively, tap **Create Classic PAT** for a classic token with `repo` scope. It is an easy one-click setup, though it grants broader access than Open Updater needs.)*
5. If you entered a token, tap **Test Connection**, then choose your detected username or organizations. Tap **Save & Scan**, or **Continue without token** for public repositories only.
6. When prompted, allow **Install unknown apps** for Open Updater.

Unauthenticated GitHub API requests have a low hourly rate limit. If a scan fails with a rate-limit error, add a token or wait and try again.

## Building from Source
Release builds require the four signing environment variables (`ANDROID_KEYSTORE`, `ANDROID_STORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`) and never fall back to the debug keystore.

```bash
./gradlew testDebugUnitTest
./gradlew assembleRelease
```

## License
This project is licensed under the MIT License — see the [LICENSE](LICENSE) file for details.

Copyright (c) 2026 Clint Maples
