# BRIEF Android

Native Android app (Kotlin + Jetpack Compose) for the existing BRIEF server. The web app in `public/` and the Python backend in `app.py` are intentionally left untouched.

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

Current build result: `app-debug.apk`, package `com.lito.brief`, versionName `2.0.0`, minSdk `26`, targetSdk `35`, built with `./gradlew assembleDebug`. No Android device/emulator was attached for runtime smoke-testing.

## What works offline

- Articles are saved into local SQLite after a successful sync. The feed and saved paragraphs open without network access.
- Re-sync uses one article request plus up to 4 parallel article-detail requests at a time, with local SQLite writes.
- Word translation first checks the bundled offline English→Russian dictionary (`core:dictionary`, 20,036 lemmas). If the server is reachable, remote translation/context can improve it; if not, the app falls back to offline data.
- Offline glossing can produce a word-for-word sentence gloss from the dictionary.
- Word storage and spaced repetition stats are local.
- Manual words can be added if they exist in the bundled dictionary.
- Settings keep the selected server in SharedPreferences.

Online sync needs network access and a reachable BRIEF server. Article images still require network if the image is not already cached by Coil.

## Server discovery

The app saves the last working endpoint and tries candidates in this order:

1. saved/manual endpoint;
2. `https://brief.litoai.site`;
3. home LAN `http://192.168.1.150:8080`;
4. Tailscale `http://100.83.113.123:8080`;
5. Tailscale Funnel `https://servlito.tail91da29.ts.net`.

Each candidate is retried twice. Health is considered good when `GET /api/health` returns `ok=true` and `articles>0`. If nothing is reachable, cached articles are shown and no crash occurs. HTTP is allowed for LAN/Tailscale addresses; prefer HTTPS when it is available.

Manual endpoint can be entered in **Настройки → Адрес сервера**, for example:

```text
http://192.168.1.150:8080
https://brief.litoai.site
http://100.83.113.123:8080
```

## API used

Read-only GET endpoints only:

- `GET /api/health`
- `GET /api/articles?cat=all`
- `GET /api/article?id=...`
- `GET /api/translate?mode=word&q=...&ctx=...`
- `GET /api/translate?mode=sentence&q=...`

No server changes were made.

## Module structure

```text
app/                    Android shell, theme, navigation, AppContainer
core/model              article, paragraph, word, endpoint models
core/network            OkHttp client, health checks, endpoint discovery, retries
core/storage            SQLite schema, article cache, word/spaced-repetition storage
core/dictionary         bundled 20,036-word English→Russian dictionary and offline glossing
feature/articles        offline feed, article reading, word translation, repository, view model
feature/vocabulary      wordbook, manual add, spaced repetition, drill UI, repository, view model
feature/settings        server discovery, manual endpoint, sync controls, app info
```

Feature modules do not depend on `app/`; `app/` wires dependencies.

## Notes

- Debug APK is signed with the Android debug key. It is not a release keystore/signing setup.
- App backup is enabled, but no sensitive credentials are stored; only articles, words, stats, and endpoint info are kept.
- HTTP LAN/Tailscale access is allowed with `android:usesCleartextTraffic="true"`. Restrict this in a hardened production build.
- Dictionary source/license note is in `core/dictionary/ASSET_LICENSE.md`. Upstream currently has no verified explicit license; confirm terms before redistribution.
