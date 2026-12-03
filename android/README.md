# BRIEF Android

Native Android app (Kotlin + Jetpack Compose) for the existing BRIEF server. The web app in `public/` and the Python backend in `app.py` are intentionally left untouched.

The Android UI follows the web version: dark graphite surfaces, square corners, uppercase meta labels, pivot tabs, a top brand row, feed cards with 16:9 images, and a compact bottom navigation bar.

## Build

Android SDK must be installed. On this machine `local.properties` points to:

```properties
sdk.dir=C\:\\Users\\skorp\\AppData\\Local\\Android\\Sdk
```

`local.properties` is ignored by git.

```bash
cd android
./gradlew assembleDebug
```

Debug APK output:

```text
android/app/build/outputs/apk/debug/app-debug.apk
```

Current build result: `app-debug.apk`, package `com.lito.brief`, versionName `2.2.0` (versionCode `3`), minSdk `26`, targetSdk `35`. `./gradlew assembleDebug` and `./gradlew lintDebug` pass. No Android device/emulator was attached for runtime smoke-testing.

## Screens

- **Статьи** — cache-first feed, category pivots, search-free web-like layout, article reader with tappable words, original link, favorites.
- **Карточки** — 10 word cards per day, four translation choices, spaced-repetition weighting, daily progress.
- **Словарь** — portfolio level and points, level distribution, grouped word list by part of speech, manual word add, search and POS filters.
- **Аккаунт** — register/login/logout, persistent session, favorites sync, clear server errors.
- **Настройки** — endpoint discovery, manual server address, background article sync, offline notes.

## What works offline

- Articles are saved into local SQLite after a successful sync. The feed and saved paragraphs open without network access.
- Sync is cache-first: cached cards appear immediately, then one article-list request runs in the background, followed by up to 24 detail prefetches with 3 parallel requests. There is no blocking progress screen and no 120-detail burst.
- Word translation first checks the bundled offline English→Russian dictionary (`core:dictionary`, 20,036 lemmas). If the server is reachable, remote translation/context improves it; if not, the app falls back to offline data.
- Offline glossing can produce a word-for-word sentence gloss from the dictionary.
- Word storage and spaced-repetition stats are local.
- Manual words can be added even if they are not in the bundled dictionary, as long as a translation is supplied.
- Settings keep the selected server in SharedPreferences.
- Favorites are cached locally. When signed in, they also sync through `/api/favorites` and `/api/favorite`.

Online sync needs network access and a reachable BRIEF server. Article images still require network if the image is not already cached by Coil.

## Accounts

The native app uses the existing server endpoints:

- `POST /api/register`
- `POST /api/login`
- `POST /api/logout`
- `GET /api/me`
- `GET /api/favorites`
- `POST /api/favorite`

The session token is stored in private SharedPreferences and sent as `Authorization: Bearer ...`. The server also accepts its `brief_session` cookie, but the native client does not need cookies. Passwords are only sent to the server over the selected endpoint and are never written to local storage.

## Server discovery

The app saves the last working endpoint and tries candidates in this order:

1. saved/manual endpoint;
2. `https://brief.litoai.site`;
3. home LAN `http://192.168.1.150:8080`;
4. Tailscale `http://100.83.113.123:8080`;
5. Tailscale Funnel `https://servlito.tail91da29.ts.net`.

Each candidate is probed once with a 3-second health timeout. Health is considered good when `GET /api/health` returns `ok=true`. If nothing is reachable, cached articles are shown and no crash occurs. HTTP is allowed for LAN/Tailscale addresses; prefer HTTPS when it is available.

Manual endpoint can be entered in **Аккаунт → Настройки сервера**, for example:

```text
http://192.168.1.150:8080
https://brief.litoai.site
http://100.83.113.123:8080
```

## In-app updates

The app checks `GET /api/update` on startup and from **Настройки → Обновление**. The server reads `public/download/brief-update.json`, serves the referenced APK from `public/download/`, and returns an absolute download URL built from the current `Host` / `X-Forwarded-Proto`. The same mechanism therefore works through `https://brief.litoai.site`, `http://192.168.1.150:8080`, Tailscale, and a manual endpoint.

`/api/update` response fields:

```json
{
  "ok": true,
  "version_code": 3,
  "version_name": "2.2.0",
  "url": "https://brief.litoai.site/download/brief-2.2.0.apk",
  "size": 18078127,
  "sha256": "...",
  "changelog": "Что нового",
  "published": "2026-12-03",
  "min_sdk": 26,
  "mandatory": false
}
```

The client downloads the APK with a long read timeout, verifies `size` and `sha256`, stores it in the app-specific `updates/` directory, and opens the system package installer through `FileProvider`. Android asks the user to allow installs from BRIEF (`REQUEST_INSTALL_PACKAGES` / `ACTION_MANAGE_UNKNOWN_APP_SOURCES`) and then to confirm the update. Accounts, articles, words, favorites, and settings are not touched.

To publish a new version:

1. Bump `versionCode` and `versionName` in `android/app/build.gradle.kts`.
2. Build `./gradlew assembleDebug`.
3. Copy the APK to `public/download/brief-<version>.apk`.
4. Update `public/download/brief-update.json` (`version_code`, `version_name`, `apk`, `size`, `sha256`, `changelog`, `published`).
5. Deploy/pull the server files. The server computes the SHA-256 itself, so the hash field is informational.

If `/api/update` or the metadata file is missing, the app simply shows an update check error and continues working offline. The update feature never blocks startup or cached content.

## API used

- `GET /api/health`
- `GET /api/update`
- `GET /api/articles?cat=all`
- `GET /api/article?id=...`
- `GET /api/hooks?ids=...`
- `GET /api/translate?mode=word&q=...&ctx=...`
- `GET /api/translate?mode=sentence&q=...`
- `POST /api/register`
- `POST /api/login`
- `POST /api/logout`
- `GET /api/me`
- `GET /api/favorites`
- `POST /api/favorite`

The server change for updates is limited to `GET /api/update`, the `.apk` content type/streaming in the static handler, and the `public/download/` files.

## Module structure

```text
app/                    Android shell, navigation, AppContainer
core/model              article, paragraph, word, account, endpoint models
core/network            OkHttp client, health checks, endpoint discovery, auth/session, favorites
core/storage            SQLite schema, article cache, favorites, word/spaced-repetition storage
core/dictionary         bundled 20,036-word English→Russian dictionary and offline glossing
core/update             APK download, SHA-256 verification, FileProvider install flow
core/ui                 BRIEF theme and shared Compose components
feature/articles        offline feed, article reader, word sheet, translator, repository, view model
feature/vocabulary      wordbook, manual add, search/filters, word cards, repository, view models
feature/account         register/login/logout, account state, favorites count
feature/settings        server discovery, manual endpoint, update check/download, sync controls, app info
```

Feature modules do not depend on `app/`; `app/` wires dependencies.

## Notes

- Debug APK is signed with the Android debug key. It is not a release keystore/signing setup.
- App backup is enabled. It contains articles, words, stats, endpoint info, favorites, and the account session token. Disable backup or exclude the token preference for a hardened production build.
- HTTP LAN/Tailscale access is allowed with `android:usesCleartextTraffic="true"`. Restrict this in a hardened production build.
- Dictionary source/license note is in `core/dictionary/ASSET_LICENSE.md`. Upstream currently has no verified explicit license; confirm terms before redistribution.
