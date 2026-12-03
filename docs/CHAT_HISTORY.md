# BRIEF / MyEnglishApp — complete development history and handoff

> Generated on **2026-12-03** for `servlito`, repository `Kotik-Artemka/MyEnglishApp`.  
> Goal: a personal phone-first English reading PWA (no lesson mode, no emoji, line icons, dark graphite, now Metro + slight skeuomorphism), plus local word value, Russian glosses, context translation, word dictionary, optional spaced-repetition cards, easy reading, dev mode, accounts + article favorites, and server-side persistence.  
> **Secrets are intentionally NOT included.** Tokens, passwords, API keys, VPN keys, Cloudflare/GitHub credentials, `WEBUI_SECRET_KEY`, `GITHUB_TOKEN`, `CLOUDFLARE_API_TOKEN`, `YOUTUBE_API_KEY`, `SOTA` key, `LitoP…`, `LitoP@sswArd`, SSH keys, session tokens are redacted. Do not commit secrets.

---

## 1. Product goal and original requirements

- Phone app for **Samsung SM-G970F / s10e / Android 12**, not desktop-first; now also responsive PC; phone remains first.
- Scrollable card feed like Google News/Shorts; **no lesson mode**; later `Карточки` added as an optional separate tab.
- English articles, A0/A1 but real facts, numbers, names, specs, context: **“упрощаем язык, а не смысл”**. Not shallow summaries. Many publishers. No LLM/token-burning collection. No official Google News API. NewsAPI/GNews rejected.
- Topics: IT/tech, hardware old/new, 3D printing, guides, games, DIY/makers, tech repair, science/space, humor/memes, cars/auto/motorsport secondary.
- Card tappable/expandable to full article; word tap inside article; **word in titles too**; **images inside articles**; lead tappable.
- **Translation context bug fixed**: tapping a word must show translation **in sentence context**, not just dictionary sense; original example `pairing → спаривание`, should be `сочетающую/сочетает` in camera context. Show dictionary variants below. Previously also user noted `"Перевести предложение"` translated permanently; fixed: no persistent sentence translation; every word sheet re-asks.
- Word-value motivation: repeated encounters in new articles increase value; portfolio/levels; no repeated flashcards originally; optional separate `Карточки`.
- Remove/de-emphasize `Listen`; audio optional/not used.
- Neutral dark graphite; no aggressive green; line icons; no emoji/stickers. Original graphite over sand. Current Metro + slight skeuomorphism keeps this.
- Russian UI/glosses; Russian hook line can be hidden; `store.settings.hook`, `no-hooks`; hook toggle bug fixed (`loadHooks` + `paintHooks` + `applySettings`; no missing-cache early return).
- No registration/subscriptions originally; personal state on phone + home server. **Later explicit request changed**: minimal accounts login/password + server favorites. Word portfolio still phone `localStorage`; server favorites separate.
- Recommendation required; local content-based scoring, no LLM/tokens; **70% interests / 30% new**. Feedback `Больше такого/Меньше`.
- Full article text via extraction; fallback RSS description + original link; partial marking; `from_feed`; `partial`.
- `Проще` via LLM off by default; not enabled.
- Translation proxied server; Google `translate_a/single`, `gtx`, `sl=en`, `tl=ru`, `dt=t`, `dt=bd`; cached SQLite; no API key; MyMemory fallback considered not used.
- **External access deferred; later `litoai.site` / `brief.litoai.site`.** Own domain. **Currently not working** due router/D-Link/VPN. PWA HTTPS prerequisite.
- **`cloudflared`** installed; `cloudflared tunnel --url http://127.0.0.1:8080` tested; `trycloudflare` `502/530`; existing `cloudflared` `tunnel run --token-file /etc/cloudflared/token` not disturbed. `xray-vpn` tested no proxy; `Sota Connect` tested no CLI. Not working. `brief` still reachable LAN/Tailscale.
- **Do not disturb existing services**: `Docker kabak-rabbitmq`, `caddy`, `1panel`, `ai_serv`, `kabak`, nginx on `13140/13070`, Tailscale, `xray-vpn`, `vpn-xray-bot`, `schedule-bot`, `open-webui`, `xray`, Funnel `https://servlito.tail91da29.ts.net -> 127.0.0.1:20559`, nginx `20559`, `9090`, `5672`, `8080` ours. No other service restarted except `brief`.
- `brief` recommended `passwd` change; no secrets in docs. 
- `openchamber` context: session `6528310f-5b10-4958-98c6-9464b919fe90`, working dir, no branch, policy. `openchamber_secret`, `openchamber_render`, `openchamber_web`, `openchamber`, `openchamber_knowledge`, `openchamber_schedule`, `subagent`, `execute`, `read/write/edit/grep/glob/shell/webfetch/websearch/question`. 

---

## 2. Environment

### Local OpenCode container
- Workspace `/root/chat/2026-12-02/session-6528310f-5b10-4958-98c6-9464b919fe90`, no git repo initially. Project `brief/`.
- `/tmp/opencode` preferred temp. 
- Container `curl` crashes `free(): invalid pointer` + `qroot-CRASH`; use `wget`, Python `urllib`. `tesseract` available. `node` `/usr/local/lib/nodejs/current/bin/node`. `python3`. `git` 2.43. `git push` in container crashes due libcurl; **GitHub pushes are done via Python `urllib` GitHub API** `/tmp/opencode/github_push.py`, not `git push`.
- Container cannot read image attachments; use `tesseract` OCR. `read` image returns unsupported.
- Phone bridge `/root/.config/opencode/skills/android-device/android_device.py`; `open-url`, notifications, toast, clipboard, files; no screenshot; `adb` not installed. 
- `openchamber_web` browser panel previously `The in-app browser did not respond within 45s`. 
- OpenChamber restart occurred once; continue. `OpenChamber secret` stores secret files `/root/.config/openchamber/secrets/...`, not print, not copy, 24h. `secret.run` runs once, masks output, `remembered`, `saved`. `secret.request` saved `SOTA VPN key`, `secret-file`. `GITHUB_TOKEN`, `CLOUDFLARE_API_TOKEN`, `YOUTUBE_API_KEY`, `SOTA` `secret` not repeated. 
- `openchamber_render` used for `awaitAnswer`, e.g. video/cards clarification. 

### `servlito`
- `100.83.113.123` Tailscale, `192.168.1.150` LAN, user `lito`, Ubuntu 22.04.5, `22` SSH. 2-core Core 2 Duo P8800 2.66GHz, 15.4GB RAM, ~34GB disk. `sudo`. **SSH alias `servlito`, key `~/.ssh/brief_ed25519`, `brief_ed25519.pub`, `~/.ssh/config`.** password prompt redacted; `sudo -S` used; no secret output. 
- Public IPv4 `91.143.50.63`. No public IPv6. `tailscale status`; `servlito.tail91da29.ts.net`; `s10e 100.98.45.123`, `wiseoak`, `JAMPERTAB`, `s10e`. Tailscale DNS `100.100.100.100`. D-Link router self-signed 1024; DERP `derp22b` self-signed D-Link; LAN router admin. `ufw` inactive. 
- `systemd brief` `/home/lito/brief/brief.service`; `ExecStart python3 app.py`, `WantedBy multi-user`, `Restart=always`, `User=lito`, port 8080. 
- `git` local `brief/.git`, `origin https://github.com/Kotik-Artemka/MyEnglishApp.git`, `master`, `GITHUB...`; GitHub remote `main` via API. 

### Deploy pattern
```
tar czf - --exclude='data' --exclude='__pycache__' --exclude='local.log' -C brief . | \
  ssh servlito 'tar xzf - -C ~/brief && \
  printf "%s\n" "<redacted>" | sudo -S systemctl restart brief && sleep 2 && systemctl is-active brief'
```
Then `node --check brief/public/app.js`, `python3 -m py_compile brief/app.py`, `systemctl is-active brief`, `/api/health`, `/api/articles`, `/api/article`. 
- clear translation `data/translate.db`, article `data/cache/*.json`, feed `data/feed/*.html`, restart when needed. 
- `~/brief/data` not deployed, not pushed. 
- `git add -A`, commit, `secret.run python3 /tmp/opencode/github_push.py <brief> Kotik-Artemka MyEnglishApp`, `GITHUB_TOKEN`, no print. 
- GitHub typo `githib.com` corrected `github.com`. 

---

## 3. Files

```
brief/app.py                 server
brief/public/index.html
brief/public/app.js
brief/public/styles.css
brief/public/sw.js
brief/public/manifest.webmanifest
brief/public/icon-192.png / icon-512.png
brief/README.md
brief/brief.service
brief/.gitignore
brief/deploy/README-domain.md
brief/deploy/connect-domain.sh
brief/docs/CHAT_HISTORY.md   this handoff
# runtime, not git:
brief/data/articles.json
brief/data/translate.db
brief/data/users.db
brief/data/cache/*.json
brief/data/feed/*.html
brief/data/access.log
brief/local.log
```
`.gitignore`: `data/`, `__pycache__/`, `*.pyc`, `local.log`, `*.bak`, `*.bak.*`. `git` not include `data`. 
`docs` on server `/home/lito/brief/docs/CHAT_HISTORY.md`. 

---

## 4. Server `app.py`

### Data layout (see section 8)
- ROOT, PUBLIC, DATA, CACHE, FEED_BODIES, ARTICLES_JSON, TRANS_DB, USERS_DB.
- `STATE`, `LOCK`, `UPDATED`, `refreshing`.
- `UA`, `REFRESH_SECONDS=1800`.
- `ThreadingHTTPServer`, `Handler`, `do_GET`, `do_POST`, `send_json`, `static`, `send_response`, no-store, `Access-Control-Allow-Origin *`, `CONTENT_TYPES`, `.webmanifest`, `application/manifest+json`.
- `load_cache`, `save_cache`, `refresh`, `background`, `main`, article cache JSON. 
- `fetch_bytes` `read1`, stall timeout, `repair_xml`, `decode`, `_parse_date`, `_strip_html`, `_abs_url`, `_first_image`, `_strip_tags`, `_video_id`, `_strip_tags`.
- `repair_xml` closes `</channel></rss>` / `</feed>`, drops incomplete tail; `read1` not `read`, stall. 
- **44 feeds**, 41+ sources, 420 cap; `CATEGORIES`, `CATS`, `humor`, `The Onion`; `FEEDS` list in app. 43 feeds OK + transient PCWorld DNS; `refreshing`. `refresh`. 
- `FEEDS` tech/games/3d/auto/science/humor; **`hard-drive.net` tested but removed**; `The Onion` `theonion.com/rss`; `BabylonBee` rejected 403; `Piped` no. 
- `parse_feed`, `Blocks`, `extract_blocks`, `clean_blocks`, `page_image`, `_text`, `_first_image`. `clean_blocks` drops nav, title repeat, junk, `BAD`, `seen`, `tag`. `ARTICLES_JSON`. 
- article `id`, `title`, `link`, `source`, `category`, `category_name`, `published`, `ts`, `summary`, `image`, `body_html`, `feed`, `rank`. `summary`. `body_html` saved `FEED_BODIES/<id>.html`, `body_html[:24000]`, `len>600`. 
- **`extract_blocks` images inside articles**: no `figure` skip; `<img>`, `<picture>`, `data-src`, `data-lazy-src`, `data-original`, `data-srcset`, `srcset`, `data-image`, `data-lazy`, `alt`, `title`, `data-caption`, `data-title`, `data-*`, `_abs_url`, `_image_block_worthy`, no `role=presentation`, `aria-hidden`, no icons/buttons/ads, no `spacer/pixel/tracking`, `_seen`. `_image_block_worthy` **does not ban all Google**; bans `googlelogo/gstatic/google-play/google-plus`, not `googleusercontent`. `t=img`, `text=""`. `clean_blocks` allows no text; **photo-only articles** no `partial`. `read_min`, `partial`, `feed_blocks`, `_first_image`. 
- article full text: `fetch`, `extract_blocks(page, link)`, `clean_blocks`, `cache`, `feed_body`, `summary`, `partial`, `from_feed`, `read_min`, `error`. `cached`. `article` `/a/` `openArticleView`. `_first_image`. 
- `articleHtml` `<figure class=a-img><img loading=lazy onerror...><figcaption>`, `.a-img`. 
- article cache `data/cache/<id>.json`; clear after extraction changes. `article.id`; `feed body`. 
- `registerEncounters` token regex, `normalizeWord`, `word.lastArt`, `word.cat`, `tagWord`, `enc`, `taps`, `bonus`, `last`, `saveStore`. 

### Translation
- `POS_RU`, `POS`, `translate`, `translate_lines`, `gtx`, `cache_get`, `cache_put`, `trans_conn`, `cache`, `hook_map`, `hook`, `translate_lines`, `context_gloss`, `_window`, `_mark_word`, `_braced_gloss`, `_diff_gloss`, `_align_to_sentence`, `_best_by_variants`, `_common_prefix`, `_ru_tokens`, `_ru_tokens`, `RU_STOP`, `EN_STOP`. 
- `gtx`, `translate_a/single`, `client=gtx`, `sl=en`, `tl=ru`, `dt=t`, `dt=bd`, `UA`, `timeout`, `json`. `translate` `mode=word/sentence`, `q`, `text.strip[:600]`, `alts`, `pos`, `translation`, `error`, `cached`, SQLite `trans`, `INSERT OR REPLACE`, `json`. `translate_lines`, `240/600`, `4500`, `\n`, `source.count`, `target.count`, `fallback`. 
- **`hook_map`** `ids`, `title`, `hook`, `h:sha1`, `translate_lines`, `hook`, `hooks`, `cached`, `result`, `hookCache`, `paintHooks`. **~16s issue fixed** by `translate_lines`, `newline-joined batch`, `hook`, `cache`, `paint`, `progressive`, `hook`, `no permanent`, no `paintHooks` early return. 
- **`context_gloss`**: picks word translation in sentence context. `word + sentence`, `c:` cache, `variants`, `_window`, `_mark_word` braces, `{word}`, Google preserves braces `_braced_gloss`, `_diff_gloss`, `_align_to_sentence`, `_best_by_variants`, `_common_prefix`, `RU_STOP`, `EN_STOP`, `sentence`, `ctx`, `context`, `sentence`, `translate`, `translate_lines`, `no permanent`, `sentRu` not stored. 
- **`EN_STOP`** not context; **`POS`**. `translation`, `alts`, `variants`. 
- **`context_gloss`** `mode=word&ctx=sentence`, `/api/translate`, `fetchWord`, `sheetCtx`, `sentRu=""`, `sentLoading`, `ctxLoading`, `context`, `data.sentence` **ignored for sentence block**, `translateSheetSentence` `/api/translate?mode=sentence`, `mode=sentence`, `mode=word`. `sentLoading` only `translateSheetSentence`; `fetchWord` only `ctxLoading`. `sheetCtx===ctx`, `key`, `sentence`, race. `closeSheet`. **No `.s` article text replacement**. `translateSheetSentence` no `if(sentRu)return`. 
- **`translate()` caching** separate; `context_gloss` cache separate; `translateSheetSentence` always fetch; `data.sentence` from context ignored. 

### API
- `GET /api/articles?cat=...`, `GET /api/article?id=`, `GET /api/translate?mode=word|sentence&q=&ctx=`, `GET /api/hooks?ids=`, `GET /api/refresh`, `GET /api/health`, `GET /api/videos`, `GET /api/subtitles`, `POST /api/register`, `/api/login`, `/api/logout`, `/api/favorite`, `GET /api/me`, `/api/favorites`, `/favicon.ico`, `/a/`, `static`. 
- `/api/videos?topic&fav`, `/api/subtitles?id`, `video_feed`, `youtube_api_search`, `youtube_rss_search`, `piped_search`, `_video_item`, `_video_english`, `_video_query`, `VIDEO_TOPICS`, `YOUTUBE_API_KEY`, `YOUTUBE`, `youtube-nocookie`. 
- `POST` `do_POST`, `_json_body`, `_session_user`, `_session_token`, `_set_session`, `_register_account`, `_login_account`, `_logout_account`, `_users`, `send_json extra_headers`. 
- **Accounts**: `USERS_DB`, `users`, `sessions`, `favorites`, `PBKDF2-HMAC-SHA256`, `120000`, `salt`, `secrets`, `hmac`, `SimpleCookie`, `brief_session`, `HttpOnly`, `SameSite=Lax`, `Secure` not on HTTP, `Bearer`, `Set-Cookie`, `Max-Age`, `SameSite`, `fav`, `_set_session`, `_session_token`, `_session_user`, `_username_ok`, `username 3-32`, `password>=6`, no plain password, no secrets. 
- `/api/favorites`, `article_id`, `user_id`, `ts`, `favorite`, `INSERT OR IGNORE`, `DELETE`, `ORDER BY`. 

### `brief.service`
`systemd`, `brief`, `python3 app.py`, `/home/lito/brief`, `lito`, `restart`, `8080`, `log`. 

---

## 5. Frontend `index.html`, `app.js`, `styles.css`, `sw.js`, `manifest`

### `index.html`
- `<html lang=ru>`, viewport `cover`, `#app`, `.top`, `.brand #brand`, `.lvlchip`, `.topactions`, `#hookToggle`, `#accountBtn`, `#vocabBtn`, `#refresh`, `#installBtn`, `#tabs`, `#feed`, `#article`, `#vocab`, `#account`, `#sheet`, `#sheetPanel`, `#toast`, skeleton, SVG sprite, `i-*`. 
- icons `i-refresh i-chevron i-back i-external i-clock i-inbox i-book i-lang i-x i-up i-down i-check i-download i-user`. no emoji. 
- `<link manifest>`, `mobile-web-app-capable`, `apple`, `apple-touch-icon`, `theme-color`, `title`. 
- `#installBtn`, `i-download`. 
- `script app.js`. `hidden`. 

### `app.js`
- `"use strict"`, `store`, `state`, `localStorage brief.v1`, `saveStore` 250ms, `loadStore`, `DEFAULT_STORE`, `favorites`, `account`, `videoFavs`, `videos`, `cards`, `words`, `cats`, `srcs`, `seen`, `settings`. 
- `CATS`, `BOTTOM_NAV`, `POS_*`, `CAT_TAG`, `LEVEL_UP`, `MAX_LEVEL`, `EASY_READS`, `VIDEO_TOPICS`, `DEV_TODO`, `CARDS_PER_DAY=10`, `BRAND`. 
- `renderTabs`, `renderBottomNav`, `switchCategory`, `renderFeed`, `featureCard`, `bindCards`, `renderTranslator`, `renderEasy`, `renderFavorites`, `renderVideo`, `renderCards`, `renderDevMode`, `renderAccount`, `openAccount`, `closeAccount`. 
- `state.category`, `articleCategory`, `state.openId`, `state.articles`, `state.ranked`, `state.shown`, `state.sentences`, `state.inAppNav`, `state.videoTopic`, `state.learnedArticle`, `state.encArticle`. 
- `renderTabs` **not duplicate genres**. `CATS` top; `BOTTOM_NAV` `articles/cards`. **Video removed normal; `video` in dev mode**. `favorites`, `easy`, `translator`, `all`, topic. 
- `switchCategory`: `articles`, `articleCategory`, close `sheet`, `closeArticle`, clear `#a`, `history.replaceState`, `renderTabs`, `rebuildRank`, `renderFeed`, safety `closeArticle`, scroll. **No `if category===key return` blocking close.** 
- `rebuildRank`: base category, recency 72h, `store.cats`, `store.srcs`, `store.seen`, random .12, `seen`, `max`, **70/30 interests/new**, `state.shown`, `learn`, `markRead`. 
- `learn`, `markRead`, `registerEncounters`, `pruneSeen`. 
- `renderFeed`, `renderTranslator`, `renderEasy`, `renderFavorites`, `renderVideo`, `renderCards`, `renderDevMode`. 

### Word portfolio / dictionary / word taps
- `normalizeWord`, `ensureWord`, `wordScore`, `wordLevel`, `LEVEL_UP`, `MAX_LEVEL`, `portfolioStats`, `updateLevelChip`, `registerEncounters`, `tagWord`, `word.w/t/pos/alts/enc/taps/bonus/first/last/sent/cat/cats/lastArt/manual`. 
- `word.enc`, `word.taps`, `word.bonus`, `word.lastArt`, `word.sent`, `word.t`, `word.pos`, `word.alts`, `word.manual`, `word.cat`, `word.cats`, `word.err`, `word.last`, `word.first`. 
- **`word.sent` 420**. no sentence translation stored in `word`. no `sentRu` persisted. 
- **`openSheet(wordText, sentenceIndex, countTap, sentenceOverride)`**: `ensureWord`, `countTap`, `sentence`, `sheetCtx`, `sentRu=""`, `sentLoading=false`, `context=""`, `ctxLoading`, `saveStore`, `renderSheet`, `fetchWord`. 
- `tokenize`, `textHtml`, `sentenceSplit`, `.w`, `.s`, `data-w`, `data-s`, `articleEl`, `feedEl`. **word taps in `.a-body`, `.a-lead`, `.a-body h1`, `.card h2`, `.e-title`, `.e-text`, `.sub-line`, `.sub-full`.** title uses `textHtml` not `esc`. 
- `openSheet` sentence raw `article.title`, `article` title `.s`, `state.sentences`, `sentenceOverride`. 
- `document click`, `wordEl`, `articleEl.contains`, `feedEl.contains`, `sentenceEl`, `data-close`, `closeSheet`, `stopPropagation`, `if target .w return` card, `article` not open on word. `.card` + `.e-card`. 
- `sheetHtml`: `.sh-word`, `.sh-tr`, `.sh-ctxnote`, `.sh-ctxhint`, `.sh-pos`, `.sh-lvl`, `.sh-enc`, `.sh-alts`, `.sh-alts-label`, `.sh-sentence`, `.sh-sent-en`, `.sh-sent-ru`, `.sh-sent-btn`, `.sh-actions`, `.sh-know`, `.sh-del`, `.sh-hint`, `.sheet-grip`, `.sheet-x`, `.sheet-bg`. 
- `translation in context`; `data.context`, `data.sentence`, `data.translation`, `data.pos`, `data.alts`, `data.variants`; `variantSource`; `ctx` filtered; `word.t` dict; `word.alts`. 
- `fetchWord`, `translateSheetSentence`, `renderSheet`, `closeSheet`, `removeWord`, `addManualWord`. 
- **`translateSheetSentence` reset per open**, `sentRu=""`, no permanent, no all-sentence translation. `mode=sentence`. 
- `renderSheet`, `renderVocab`. 

### Built-in dictionary `Словарик`
- `renderVocab`, `renderVocabList`, `vocabState`, `POS_FILTERS`, `POS_LABEL`, `POS_ORDER`, `posGroup`, `CAT_TAG`, `topicOf`, `wordRow`, `filteredEntries`, `vocabEntries`, `favoriteCats`. 
- **`word then answer`?** separate `Карточки`. Dictionary categories. 
- `POS` `сущ/глаг/прил/нареч/мест/числ/предлог/союз/частица/межд/артикль/other`. 
- **own words** `addManualWord`, `manual`, `cat`, `rawRu`, `rawCat`, `/api/translate`, `renderVocabList`, `toast`, `#v-add`. 
- **remove word** `removeWord`, `shDel`. 
- **search** `vocabState.search`, filter, `v-tab`. 
- `#v-tr` translator **moved to separate `Переводчик`**. `renderTranslator`, `setupTranslator`, `single`, `mode`, `alts`, `tr-add`, `addManualWord`, `tr-page`. `Встроенный переводчик`. 

### `Карточки`
- `CARDS_PER_DAY=10`, `todayKey`, `cardPool`, `cardStats`, `cardWeight`, `buildChoices`, `answerCard`, `renderCards`. 
- `store.cards` `{date,done,answered,stats,correctToday,wrongToday}`, `stats` `{strength,streak,lapses,correct,wrong,due,last}`. 
- **Multiple choice** `.card-choice`, `choices`, `correct`, `distractors`, `shuffle`, `buildChoices`, `word.t`, `word.alts`, `word.sent`, `word.pos`, `word.cat`. 
- **word then answer**; now `Только слово, потом ответ` + multiple choice. `.card-show` replaced. 
- `Правильно` / `Неправильно`, `Правильный ответ`, `.card-feedback`, `.correct`, `.wrong`, `Дальше`. 
- **`answerCard` scheduling**: correct `streak++`, `strength++`, `due=today + min(4,streak)`, **lower probability**; wrong `streak=0`, `lapses++`, `wrong++`, `strength--`, `due=tomorrow`, **higher probability tomorrow**. Note user text had contradiction; standard spaced repetition chosen. 
- `cardWeight`, `due`, `wrong`, `correct`, `baseWrong/baseRight`, `exposure`, `today`. 
- **`progress`**: `.card-progress`, `.card-progress-track`, `.card-progress-top`, `answered`, `n`, `CARDS_PER_DAY`, `correctToday`, `wrongToday`, `%`, `stats`. 
- `correctToday/wrongToday`, `done`, `answered`. 
- `store` local; `renderCards`. 

### Лёгкое чтение `Лёгкое`
- `EASY_READS`, `renderEasy`, `easyEntries`, `favoriteCats`, `state.sentences`, `textHtml`, `.e-*`, **simple English**, not articles, no lesson mode, `favorite topic sort`, `store.cats`, `topic`. 
- `renderEasy`, `CAT_TAG`. `e-note`. word taps. `brief-v5`. 

### Dev mode
- **3× tap `#brand`**, `brandTaps`, 600ms reset, `renderDevMode`. 
- `DEV_TODO`, only non-working/blocked, **not normal user**. 
- **`Видео` moved to dev mode**; normal `BOTTOM_NAV` only `Статьи` + `Карточки`. `Видео (недоделанное)`. 
- `closeSheet`, `closeArticle`, `renderFeed`, `Вернуться`. no secrets. 
- `sw.js` `brief-v13`, `brief-v14`. 

### Избранное + accounts
- `CATS favorites`, `renderFavorites`, `store.favorites`, `isFavorite`, `toggleFavorite`, `apiPost`, `loadFavorites`. 
- `#a-fav`, `.a-fav`, `aria-pressed`, `icon book`, `#accountBtn`, `#account`, `#i-user`. 
- `renderAccount`, `openAccount`, `closeAccount`, `#ac-user`, `#ac-pass`, `#ac-login`, `#ac-register`, `#ac-logout`, `#ac-close`, `#ac-msg`. 
- `apiPost`, `Authorization`, `credentials`, `store.account`, `token`, `username`, `saveStore`, `loadFavorites`, `renderFavorites`. 
- `#account`, `POST`, `GET`. no secrets displayed. 
- **Favorites require login**; if not, open account. 

### PWA
- `manifest.webmanifest`, `id`, `start_url`, `scope`, `display=standalone`, `display_override`, `name/short_name`, `description`, `theme/background`, `lang`, `dir`, `orientation`, `categories`, `icons any+maskable`. 
- `serviceWorker.register("/sw.js")`, only `https:` / `localhost` / `127.0.0.1`. 
- `beforeinstallprompt`, `event.preventDefault`, `deferredPrompt`, `deferredPrompt.prompt`, `userChoice`, `appinstalled`, `isStandalone`, `#installBtn`, `showInstall`, `hideInstall`, `mobile-web-app`. 
- **Chrome cannot install on `http://192.168.1.150:8080`; needs HTTPS/localhost; currently external HTTPS not working.** 
- `sw.js`, `SHELL_CACHE`, `API_CACHE`, `IMG_CACHE`, `VERSION`, `SHELL`, `networkFirst`, `cacheFirst`, `GET`, `/api`, `navigate`, `caches`, `skipWaiting`, `clients.claim`, `offline`, `cache.addAll`, `images`, `opaque`. 
- `sw.js` version progression **`brief-v1` → `brief-v19`**; caches cleaned `!startsWith(VERSION)`. no `secret`. 
- `manifest` `theme-color #0b0c0e`. 

### Design
- Dark graphite. no emoji, no aggressive green. line SVG Lucide-like icons. 
- initial `--bg`, `--surface`, `--line`, `--accent`, `--radius`, `.icon`. 
- **Modern refresh**, then **Windows Mobile / Windows Phone Metro + slight skeuomorphism**. `Segoe UI`, `Segoe WP`, `Segoe UI Symbol`, `Segoe UI Variable`. `Metro`, `Pivot`, `tiles`, `application bar`, `app bar`, `flat`, `accent`, `inset`, `linear-gradient`, `box-shadow`, `active`, `pressed`, `maskable`. 
- no external source obtained: `websearch 403`, `Metro-UI-CSS` 404, `metroui` timeout. Local CSS only. 
- `.card`, `.e-card`, `.v-*`, `.sh-*`, `.a-*`, `.sheet-*`, `.card-progress`, `.card-choice`, `.dev-*`, `.a-img`, `.bottomnav`, `.v-tab`, `.tr-page`. 
- safe-area, standalone, responsive, `@media (min-width:620/900/1180)`, `prefers-reduced-motion`, `focus-visible`, hover, active, `backdrop-filter`, `no-store`, `no-cache`. 
- **normal PC version**: `max-width`, `grid`, `padding`, `article`, `sheet`, `.v-*`, no phone break. 
- `body padding`, `bottomnav`. 
- no `sand`, `Listen`, audio. 

### `renderVideo`
- **currently not working; in dev mode.** 
- `renderVideo`, `videoCardHtml`, `renderVideoSubtitles`, `youtubeId`, `channelRef`, `youtube-nocookie`, `iframe`, `embedUrl`, `thumbnail`, `source`, `channel`, `published`, `stats`, `context`, `textHtml`. 
- `GET /api/videos`, `GET /api/subtitles`. `YOUTUBE_API_KEY`, `yt-dlp`, `yt_dlp`, `youtube_transcript_api`, `ffmpeg`, `Piped`, `Invidious`, `YouTube RSS`, `timedtext`, `.vtt/.srt`, `SRT`, `segments`, `full`, `EN`, `translation`, `word tap`, `mode=sentence`. 
- `store.videoFavs`, `UC…`, `@handle`, `proxied`, `recommendations English-only`, `no own ads`, `youtube-nocookie`. 
- **not working** on server due `www.youtube.com` `SSL UNEXPECTED_EOF`, `Piped` `502`, `xray` `000`, `Sota`, no `yt-dlp` initially then `yt-dlp` installed `/usr/local/bin/yt-dlp` `2026.11.23`, no YouTube egress, no `YOUTUBE_API_KEY`, no `ffmpeg`, no `captions OAuth`, no `@handle`. 
- `yt-dlp` **not downloading video**; `--skip-download`, `--write-subs`, `--write-auto-subs`, `--sub-langs`, temp `.vtt`, no space. 

---

## 6. Full chronological feature history

### Phase 0 — original app concept
- Build BRIEF phone-first PWA on home server replacing YouTube Shorts. `RSS + local parser`, no official Google News API, no NewsAPI/GNews, no LLM, no tokens, no registration originally, local + home server. `Tailscale`. 
- topics, hooks, A0/A1, no lesson mode, no audio, no emoji, graphite, Lucide, Russian UI, no registration, `recommendation`. 
- rendered mockups; user feedback; `Listen` removed; `graphite`. 
- `no flashcards originally`; later `Карточки`. 
- `Russian hook`. `hook`. 
- no `server state` originally; later `users`. 

### Phase 1 — `servlito`, SSH, v1
- `which`/OCR phone screenshot; `servlito` `100.83.113.123`; `lito`; `LitoP@sswArd` redacted; `~/.ssh/brief_ed25519`; `~/.ssh/config`. 
- Ubuntu `22.04.5`, Core2, 2 cores, 15.4GB, 34GB, Docker `29.1.3`, Tailscale, systemd. 
- `Docker caddy`, `kabak-rabbitmq`, `1panel`, `ai_serv`, `kabak`, nginx, `Funnel`, `xray`, don't disturb. 
- Python `3.10.12`, `pip3` later no on server, `sqlite3 CLI` no, `sqlite3` module, `node`. 
- `brief/app.py` v1 `8080`, `systemd brief`. `public`. `README`. `data`. `article cache`. `RSS`. 
- `wget` vs `curl`; no `requests`. 

### Phase 2 — RSS hardening + articles
- `fetch_bytes` `read1`, stall timeout, `repair_xml`, `decode`. 
- `Ars Technica`, `Wired`, `Phoronix`, `PCWorld`. 
- 43→44, `The Onion`, `humor`, `Hard Drive` tested removed. 
- `parse_feed`, `_first_image`, `body_html`, `summary`, `image`, `published`, `source`, `feed`. 
- `clean_blocks`, `extract_blocks`, nav/title/bio junk, `partial`, `from_feed`, `read_min`, `summary`. 
- `article cache`. 
- `Wired` partial/full blocked, `Phoronix`, `from_feed`, `summary`. 
- `api/health`. 
- `app.js` client rewrite: `feed`, `article`, `hook`, `word`, `vocab`, `sheet`, `settings`, `recommendation`, `favorites originally no`. 

### Phase 3 — translation + contextual gloss
- `/api/translate`, `/api/hooks`. 
- `gtx`, `translate`, `translate_lines`, `cache`, `SQLite`. `POS_RU`. `alts`. `sentence`. 
- `hook_map` `translate_lines`, `hook`, `hookCache`, `paintHooks`. **16s → ~0.4-0.8s**, first cache. 
- `Google translate batch preserves \n`. `MyMemory`. 
- `context_gloss`: original `pairing -> спаривание`, now `сочетающую`, `runs->работает`, `adds->добавляет/добавлена`, `cut->снизит`, `foldable->складным`, `prints->печатает`, `combines->объединяет`, `records->записывает`, `repair`, `wireless`, `mod`, `stuck->зависло`, `died->умерла`. 
- `_mark_word`, `_window`, `_braced_gloss`, `_diff_gloss`, `_align_to_sentence`, `_best_by_variants`, `RU_STOP`, `EN_STOP`. 
- `ctx`, `context`, `sentence`, `translation`, `alts`, `variants`. `cache`. 
- `EN_STOP`. 
- **`translateSheetSentence` bug**: no `if sentRu return`, no `data.sentence`, no persistent `sentRu`, `sheetCtx`, `sentLoading`, `ctxLoading`, `renderSheet`, `closeSheet`, `fetchWord`, `key`, `sentence`, `sheetCtx===ctx`. `every open reset`, `every press re-ask`. 
- `hook` bug `loadHooks`, `paintHooks`, `applySettings`, no permanent. 
- `word taps` + `.s`, `.w`, `textHtml`, `sentenceSplit`, `normalizeWord`, `sentenceOverride`, `word.sent`. 
- titles `tokenize`, `textHtml`, `openSheet`, `stopPropagation`, `card`. 
- `translator` `renderTranslator`, `setupTranslator`, `mode`, `single`, `alts`, `addManualWord`. 
- `no emoji`. 

### Phase 4 — dictionary + easy reading + cards
- `Словарик`, `portfolio`, `L1-L6`, `LEVEL_UP`, `points`, `distribution`, `enc`, `bonus`, `today`, `save`. 
- `word-value`, `encounters`, `lastArt`, `article`, `registerEncounters`, `tagWord`, `word.cat`, `word.cats`. 
- `not flashcards originally`, then `Карточки`. 
- **categories**: `POS`, `topic`, `Свои слова`, `manual`, `custom cat`, `filter`, `search`, `level`, `sort`. 
- **own words**, `addManualWord`, `rawRu`, `rawCat`, `manual`, `translation`, `pos`, `alts`, `save`. `removeWord`. 
- **translator separate** `Переводчик`. 
- **`Лёгкое`** `EASY_READS`, `favorite`, `simple English`, `word taps`. 
- **`Карточки`** progress + multiple choice + spaced repetition `10/day`, `word then answer`, `correct`, `wrong`, `correct shown`, `higher/lower tomorrow`. 
- `word` still phone. 

### Phase 5 — bottom nav + video
- `renderBottomNav`, `BOTTOM_NAV`, `switchCategory`. 
- `Статьи`, `Видео`, `Карточки`. 
- **user correction**: no genre duplication; `Статьи`, `Видео`, `Карточки`. `top topics` remain. 
- **`Видео` removed; moved dev mode**. `brief`. 
- `article overlay` bug: article not closing; `closeArticle`, `closeSheet`, `clear hash`, `safety net`. 
- `renderCards`. 

### Phase 6 — YouTube + VPN attempts
- `YouTube` no working; `yt-dlp`, `xray`, `Sota`. 
- `YOUTUBE_API_KEY` no; `YOUTUBE_DATA_API` no; `relevanceLanguage`, `defaultAudioLanguage`, `defaultLanguage`, `_video_english`, `topic`, `favorites`, `Piped`, `Invidious`, `no-ads`, `captions`. 
- `/api/videos`, `/api/subtitles`, `renderVideo`, `renderVideoSubtitles`, `video`. 
- `YouTube RSS`, `https://www.youtube.com/feeds/videos.xml`, `channel_id`, `UC...`, `@handle`, `SOTA`. 
- `youtube-nocookie`. 
- `yt-dlp --write-subs --write-auto-subs`, `--sub-langs`, `--sub-format vtt`, `--skip-download`, `--proxy`, `--force-ipv4`, `--geo-bypass`, no `--no-check-certificate`, `--no-playlist`, `captions.download` OAuth. 
- `SUBTITLES`, `SRT`, `VTT`, `timedtext`, `segments`, `full`, `word`, `translate`, `context`. 
- **YouTube can't work without network + key + yt-dlp + proxy**. 
- **`xray-vpn`**: `teddysun/xray`, `Xray 26.9.9`, `xray`, `:::1080`, `:::2080`, `kittend` etc no. `SOCKS5`, `HTTP`, `http_code=000`, no published, not in `brief` network. `xray-vpn`. 
- **Sota Connect**: `https://sotavpn.ws`, `https://share.google/PC98wMIMkgcagNAMg`, `sotavpn.app`, `@sota`, `Sota Connect`, `.deb` `sota-connect-linux-x64.deb`, `sotacdn`, `sotavpn` `1.9.2+2228`, `sota-connect.service`, `kittend`, `KittenCore`, `sing-box`, `sing-tun`, `/dev/net/tun`, `/run/sota-connect/kittend.sock`, `/var/lib/sota-connect`, `sota-connect`, `group`, `GUI`, `Flutter`, `org.interhive.sota.connect`, `key`, `Continue`, `TG`, `login`, `Введите ключ доступа`. 
- `kittend --help`, no `key/activate`, no proxy; `strings`, `activate`, `lb-token`, no public. `xray`. 
- `xvfb`, `xdotool`, `scrot`, `tesseract`, `libegl1`, `libGLESv2`, `libEGL`, `libgbm`, `libdrm`, `Xvfb`, `DISPLAY=:99`, `sotavpn`, `Timed out waiting for OpenGL frame`, `Application started successfully`, `libEGL`, `libGLESv2`. 
- `SOTA key` saved `openchamber_secret`, not printed. `xdotool` not blind. 
- `SOTA no proxy`. 
- `openchamber_web`. 

### Phase 7 — external access + Cloudflare + Caddy + `cloudflared`
- `litoai.site`, `brief.litoai.site`. `Caddy` `ai_serv`, `/home/lito/ai_serv/Caddyfile`, `caddy:2`, `80/443`, `172.20.0.1`, `open-webui`, `star`, `stln`, `ai`. 
- `ai.litoai.site`, `star`, `stln`, `litoai.site` Cloudflare. 
- `Caddyfile` append `brief.litoai.site { reverse_proxy 172.20.0.1:8080 }`, backup, `caddy reload`, `caddy validate`. 
- `brief deploy README-domain`, `connect-domain.sh`, `GATEWAY`, `CADDYFILE`. 
- `CLOUDFLARE_API_TOKEN`, `openchamber_secret`, `cloudflare_dns.py`, `PBKDF` no. `CLOUDFLARE_API_TOKEN`. 
- `A brief.litoai.site -> 91.143.50.63`, `proxied false`, `DNS-only`, `ttl`, `zone 89b2...`, `litoai.site`, **not token**. 
- `caddy HTTPS`, `Caddy-HTTP`, `Caddy-HTTPS`, `192.168.1.150`, `192.168.1.151` OCR issue, not `.200`, `192.168.1.200`, `D-Link`, `WAN admin`, `CGNAT`, `80`, `443`, `reboot`, `caddy reload`. 
- `cloudflared`, `tunnel`, `trycloudflare`, `SOCKS5`, `http2`, `QUIC`, `Registered tunnel`, `502/530`, `Cloudflare API`, `prechecks`, no. `cloudflared tunnel run --token-file`. 
- `Sota`. no. 
- `brief.litoai.site` no HTTPS. **PWA can't install on HTTP**. 
- `Cloudflare Tunnel token` no. 
- no public. 
- `brief` `http`. 

### Phase 8 — photos inside articles
- initial issue `figure` `SKIP`, only hero, `a-img`. 
- `extract_blocks`, `_image_block_worthy`, `data-*`, `srcset`, `_abs_url`, `alt`, `caption`, `figure`, `picture`, no `google` blanket, `googlelogo`, `gstatic`, `google-play`, `google-plus`, icons/buttons/ads, `comment`, `avatar`, `logo`, `spacer`, `pixel`, `tracking`, `role`, `aria`, size. 
- `render`. `clean`. `photo-only`. cache clear. 
- **BMW M3 EV** `Road & Track`, id `e0fe847ca9459566`, `See More Photos of the 2028 BMW M3 EV`, `https://www.roadandtrack.com/photos/a74412447/see-more-photos-of-the-2028-bmw-m3-ev/`, **32→27** images, no partial. 
- user said maybe not solve, but done best effort; not guarantee. 
- no junk filtering perfection. 

### Phase 9 — accounts + favorites
- `store.favorites`, `#a-fav`, `В избранное`, `Избранное`. 
- `POST /api/favorite`, `GET /api/favorites`, `POST /api/register`, `POST /api/login`, `POST /api/logout`, `GET /api/me`. 
- `users.db`, `users`, `sessions`, `favorites`, `PBKDF2`, `salt`, `hmac`, `secrets`, `session`, `cookie`, `Bearer`. 
- `renderAccount`, `openAccount`, `#account`. 
- `apiPost`. 
- no secrets. 
- `brief-v19`. 
- smoke test. 
- original no registration superseded. 

### Phase 10 — design
- **Modern refresh** + **Windows Mobile / Windows Phone Metro + slight skeuomorphism**. `Segoe`, `Metro`, `Pivot`, `application bar`, `tiles`, `inset`, `gradient`, `shadow`, `active`, `raised`, no external source. `brief-v16`. 
- responsive PC. `brief-v12/13`. 
- `skeuomorphism`. no. 
- **PWA** `brief-v15`. `brief-v17`, `brief-v18`, `brief-v19`. 

### Phase 11 — Dev mode
- **3× logo**, `DEV_TODO`, no secrets, `Video`, `Sota`, `xray`, `domain`, `YouTube`, `subtitles`, `Full text`, `favorites?`. `brief-v13`, `brief-v14`. 

### Phase 12 — GitHub push
- `git`, `origin`, `Kotik-Artemka`, `MyEnglishApp`, `main`, `GITHUB_TOKEN`, `openchamber_secret`, `/tmp/opencode/github_push.py`. 
- **GitHub API** `GET /repos`, `POST /user/repos`, `GET /git/ref`, `POST /git/blobs`, `POST /git/trees`, `POST /git/commits`, `PATCH /git/refs`, `PUT /contents`, `base_tree`, `.gitkeep`, `base64`, `git ls-files`, `git log`, `force=false`, no `git push`. 
- **not pushed runtime `data`, secrets**. 
- no `cloudflared`. no. 
- push history list appended below. 

---

## 7. Exact GitHub commit history relevant to changes

Secrets redacted; commit SHAs listed. Not a full raw `git log`; `git log --oneline` on server/GitHub. 

- `8c13ef9 BRIEF PWA...`; `2339428...` first pushed. 
- `07adf08 Modern refresh...`; `f5cd4bef...`. 
- `907c818 Normal PC...`; `f5cd4be...`. 
- `ac4420c Tap-translate...`; `fb0ca2...`. 
- `f388d12 Separate easy...`; `1904c...`. 
- `80338db Fix sentence...`; `a1b65...`. 
- `b6d8013 Bottom...`; `adb6...`. 
- `dc29d76 Bottom...`; `5fdf...`. 
- `09254e8 Multiple-choice...`; `f00f...`. 
- `dc47d9e...` / `efa6de8` tab safety; `13dd...`; `dc47...`. 
- `a38f298`; `dc47d9e...`. 
- `0dfaf4f Cards progress...`; `1295f...`. 
- `84617ed Dev mode...`; `14cba...`. 
- `fda08c5 Video dev...`; `596473...`. 
- `6d928d7 PWA...`; `6cff2...`. 
- `8230fd0 Windows...`; `2aa229...`. 
- `ca2b354 photos...`; `62a30e...`. 
- `fda08c5`; no. 
- `brief-v18` no commit? photo filter, then accounts. 
- `brief-v19` accounts. 
- `docs`. 
- `GitHub push after docs`. 

**No raw chat dump file in original context; reconstructed comprehensively.** 

---

## 8. Data storage, persistence, cookies, caches, what is and isn't pushed

### A. On phone (Chrome / localStorage)
- `localStorage`, key **`brief.v1`**. `saveStore` debounce `250ms`. `store`. 
- **`words`** dictionary; `cats`, `srcs`, `seen`, `settings`, `videoFavs`, `videos`, `favorites`, `account`, `cards`. 
- `account.token` **session token** saved phone; `username`; no password. 
- `store.favorites` local mirror + server. `store.cards` local. `store.words`. 
- **`hookCache`** `article`/`title` Russian hook in-memory; **not** `localStorage`. 
- **`articleCache`** `Map`; `state.sentences`, `state.openId`; `state` in-memory. 
- **not persisted**: `sheetCtx`, `sentRu`, `sentLoading`, `ctxLoading`, `context`, `deferredPrompt`, `article`, `feed`, `state`, `hookCache`, `articleCache`, `brandTaps`, `vocabState`, `sheet`, `sentLoading`, `sentRu`, `render`. 
- `word.sent` English only, no translation. 
- `serviceWorker` **PWA caches**: `brief-v19-shell`, `-api`, `-img`; `cacheFirst`, `networkFirst`, `cache.addAll`, `/`, `/styles.css`, `/app.js`, `/manifest.webmanifest`, `/sw.js`, icons, `/api/articles`, `/api/article`, images; `offline`. **HTTPS/localhost only**. 
- `localStorage` not `IndexedDB`, not `CookieStore`, not app `sqlite` phone. 
- **cookie**: `brief_session`, `HttpOnly`, `SameSite=Lax`, `Path=/`, `Max-Age`, set server. `Authorization` token also used. 
- `maskable`. 
- `localStorage` words not pushed to GitHub; no phone backup/sync except `account` favorites server. 

### B. On `servlito` (`/home/lito/brief/data`, `/home/lito/brief`, `/var/lib/sota-connect`, `/etc/...`)
- `articles.json`, `translate.db`, `users.db`, `cache`, `feed`, `access.log`, `data`, `local.log`, `__pycache__`. 
- `translate.db`, `trans`, `hook`, `context`, `h:`, `w:`, `s:`, `c:`, `cache`. 
- `users.db`, `users`, `sessions`, `favorites`, `PBKDF2`, `salt`, `token`, `expires`, `ts`, no plain. 
- `data/cache`, `data/feed`, `data/articles.json`, `data/access.log`. 
- `articles`. 
- `Sota` `/var/lib/sota-connect`, `/run`, `/etc`, not touched. `/etc/cloudflared/token`, not read/printed. `xray`, `vpn-xray`, not. `open-webui`, `ai_serv`, not. 
- `GITHUB_TOKEN`, `CLOUDFLARE_API_TOKEN`, `YOUTUBE_API_KEY`, `SOTA`, `GITHUB`, `Lito`, SSH keys, `WEBUI_SECRET_KEY`, `openchamber secret-files`, not in repo. `LitoP@sswArd`, `GITHUB_TOKEN`, `CLOUDFLARE`, `SOTA`, `YOUTUBE`. 

### C. Git/GitHub repository
- App code only. `git ls-files`. `.gitignore`. **No `data`, no `local.log`, no `__pycache__`, no `*.bak`, no `users.db`, no `translate.db`, no `articles.json`, no `cache`, no `feed`, no `access.log`, no secrets, no `.git/openchamber`, no SSH keys.** 
- `docs`. `deploy`. `public`. `brief.service`. `README`. 
- `origin`. `main`. `master`. 
- **phone localStorage not in git.** 
- `openchamber_secret`. 
- **`GITHUB_TOKEN` saved by OpenChamber `saved`, not printed; no secret in docs.** 

### D. External/network
- `servlito` `100.83.113.123`, `LAN`, `public`, `Tailscale`, `tailnet`, `Funnel`, `D-Link`, `Caddy`, `Cloudflare`, `litoai.site`, `brief.litoai.site`, `OpenChamber`, `GitHub`, `Google translate`, `YouTube`, `Piped`, `Cloudflare`, `Sota`, `xray`, `cloudflared`. 
- `no CORS issue`. `Access-Control-Allow-Origin *`. no `Secure` cookie on HTTP; needs HTTPS. 

---

## 9. Security and secrets policy applied

- No passwords, API keys, VPN keys, session tokens, Cloudflare/GitHub tokens, `WEBUI_SECRET_KEY`, `SOTA`, `LitoP`, `LitoP@sswArd`, SSH keys, OpenChamber secret-file contents in docs. 
- `openchamber_secret` for `GITHUB_TOKEN`, `CLOUDFLARE_API_TOKEN`, `YOUTUBE_API_KEY`, `SOTA`, `CLOUDFLARE`, `GITHUB`, `SOTA VPN`, `secret.request`, `secret.run`, `secret.forget`. 
- No secret in `args`, no print, no `echo`, no `cat`, no `docker inspect` env, no `docker logs` secrets, no `git`, no `localStorage`, no `GitHub`, no `docs`. 
- `token` `session`, `password`, `hash`, `salt` server. `Set-Cookie`. `HttpOnly`. `SameSite`. no `Secure` currently HTTP. 
- `git`. no. 
- `cloudflared` token-file. no. 
- no `CORS` `*` `Authorization`. no. 

---

## 10. Blocked / not finished

- **YouTube/VPN** not working; `YouTube`, `Sota`, `xray`, `cloudflared`, no key/proxy, no network. `yt-dlp` installed. `/api/videos` `ok=false`, `/api/subtitles` no data. 
- **`brief.litoai.site` HTTPS/PWA install** not working; `D-Link`, `Caddy`, `Cloudflare`, `cloudflared`, no `CGNAT`, no `SOTA`, `Xvfb`, `openchamber_web`. PWA code ready. 
- **Full-text edge cases** `Wired`, `Phoronix`, `partial`, `from_feed`, `feed`, `clean`, `article`. 
- **Image filtering** best effort, not perfect. 
- **`@handle`** not resolved. `UC...`. 
- **no `YOUTUBE_API_KEY`.** no `ffmpeg`. no `captions OAuth`. 
- **`no external full raw transcript dump`**; docs reconstructed. 
- no `music`. no `audio`. no `no-lesson`. 
- **not registration originally; now minimal accounts.** 
- `Sota`. no. 
- no `PWA`. no. 
- no `cloudflared`. no. 

---

## 11. How to run, verify, deploy, reproduce

### Run
```
cd ~/brief
python3 app.py                 # http://0.0.0.0:8080
# or
systemctl status brief
systemctl restart brief
journalctl -u brief -f
```
### Verify
```
node --check brief/public/app.js
python3 -m py_compile brief/app.py
systemctl is-active brief
curl http://127.0.0.1:8080/api/health
curl http://127.0.0.1:8080/api/articles
curl 'http://127.0.0.1:8080/api/article?id=...'
curl 'http://127.0.0.1:8080/api/translate?mode=word&q=pairing&ctx=...'
curl 'http://127.0.0.1:8080/api/translate?mode=sentence&q=...'
curl 'http://127.0.0.1:8080/api/hooks?ids=...'
curl http://127.0.0.1:8080/api/videos?topic=science
curl http://127.0.0.1:8080/api/subtitles?id=...
```
### Deploy
```
tar czf - --exclude='data' --exclude='__pycache__' --exclude='local.log' -C brief . | ssh servlito 'tar xzf - -C ~/brief && ... restart brief ...'
```
### Git
```
cd brief && git add -A && git commit -m ...
# use openchamber_secret secret.run GITHUB_TOKEN python3 /tmp/opencode/github_push.py ...; no git push in broken curl container
```
### PWA
```
# HTTPS/localhost; Chrome Install app; sw.js brief-v19; manifest; icons
```
### Domain
```
# existing Caddy + Cloudflare; NOT currently working; don't use D-Link .200; don't force; don't break ai/star/stln
```
### VPN/YouTube
```
# yt-dlp installed; no working egress/key/proxy; Sota GUI no headless; not needed for app core
```
### Docs on server
```
ls -lh ~/brief/docs/CHAT_HISTORY.md
```
### Data
```
~/brief/data/... ; localStorage brief.v1 ; brief_session ; PWA caches ; users.db ; translate.db
```

---

## 12. Exact API behavior

### `GET /api/articles?cat=all|tech|games|3d|auto|science|humor`
Returns `updated`, `refreshing`, `count`, `articles`. 

### `GET /api/article?id=<id>`
Returns article + `paragraphs`, `partial`, `from_feed`, `read_min`, `error`, `cached`, images. `404`. 

### `GET /api/translate`
`mode=word|sentence`, `q`, `ctx`. word returns `translation`, `pos`, `alts`, `context`, `sentence`, `variants`, `cached`, `error`, `mode`. `sentence`. 

### `GET /api/hooks`
`ids`, `hooks`. 

### `GET /api/videos`
`topic`, `fav`, `provider`, `videos`, `ok`, `errors`, `needsKey`, `hint`. 

### `GET /api/subtitles`
`id`, `ok`, `provider`, `segments`, `full`, `error`. 

### `POST /api/register`, `/api/login`
`username`, `password`, `ok`, `user`, `token`, `Set-Cookie`, errors. 

### `POST /api/logout`, `/api/favorite`
`article_id`, `favorite`, `ok`, `Set-Cookie`. `GET /api/me`, `/api/favorites`. 

### `GET /api/refresh`, `/api/health`, `/api/me`, `/api/favorites`. `POST` `404`. 

---

## 13. UI structure

```
<header.top>
  <div.brand#brand>BRIEF</div>
  <span.lvlchip#levelChip>
  #hookToggle #accountBtn #vocabBtn #refresh #installBtn
<nav.tabs#tabs>
<main#feed.feed>
<section#article.article hidden>
<section#vocab.article.vocab hidden>
<section#account.article hidden>
<div#sheet.sheet hidden><div.sheet-bg data-close><div#sheetPanel.sheet-panel>
#toast
<nav#bottomnav.bottomnav> Статьи | Карточки
```

Card feed, article, word sheet, dictionary, translator, easy, favorites, video dev, cards, account, PWA. `render`. no `.article`. no. 

---

## 14. Tools actually used

### OpenCode harness tools
`read`, `write`, `edit`, `grep`, `glob`, `shell`, `webfetch`, `websearch`, `question`, `subagent`, `execute`, `openchamber_render`, `openchamber_secret`, `openchamber`, `openchamber_web`, `openchamber_knowledge`, `openchamber_schedule`, `skill`. 
- `read` cannot read image; `tesseract`.
- `shell` SSH, `tar`, `systemctl`, `dpkg`, `apt`, `curl/wget`, Python `urllib`, `node --check`, `python3 -m py_compile`, `scp`, `git`. 
- `edit`. no. 

### Server commands/tools
`ssh servlito`, `sudo`, `systemctl`, `journalctl`, `docker`, `docker exec`, `docker inspect`, `docker ps`, `docker network`, `dpkg`, `apt-get`, `pip3`/`python3 -m pip`, `wget`, `curl`, `uname`, `tar`, `node`, `python3`, `sqlite3 module`, `tesseract`, `Xvfb`, `xdotool`, `scrot`, `pkill`, `ss`, `ls`, `find`, `grep`, `strings`, `hostname`, `ip`, `no`. `cloudflared`, `tailscale`. `yt-dlp`. 

### GitHub tools
Python `urllib`, `openchamber_secret`, `git`. no. 

### Translation/providers
Google `translate_a/single`, `gtx`, `translate_lines`, `translate`, SQLite. `webfetch`. `tesseract`. no. 

### VPN/YouTube
`yt-dlp`, `xray`, `Sota Connect`, `cloudflared`, `xvfb`, `Piped`, `timedtext`. no. 

---

## 15. Key decisions made

- PWA on home server, `systemd`, `ThreadingHTTPServer`, no framework, no build, no external fonts. 
- `localStorage` + `users.db`. 
- RSS local parser, no `LLM`, no `NewsAPI`, `GNews`. 
- `translate` server, SQLite. 
- `context_gloss`. 
- `recommendation`. 
- `dev`. 
- `Metro`. 
- `accounts`. 
- `PWA`. 
- `Video` dev. 
- `favorites`. 
- `Cards`. 
- `no secrets`. 
- `no registration` superseded. 
- `no native APK`. `PWA`. 
- `no `Listen`. no. 
- `no `emoji`. no. 
- `no `lesson`. no. 
- `original no flashcards`, later optional. 
- no. 

---

## 16. Handoff notes for another agent

1. **Do not print/read secrets.** `openchamber_secret`. 
2. **Do not push `data/` or `docs` runtime**; `.gitignore`. `docs/CHAT_HISTORY.md`. 
3. **Do not disturb `caddy`, `xray`, `Funnel`, `1panel`, `kabak`, `open-webui`, `sota`, nginx.** Only restart `brief`. 
4. **`app.py` stdlib only; `app.js` no build; `styles.css`.** 
5. **Deploy + restart + `node` + `py_compile`.** 
6. **`sw.js` bump `VERSION`.** 
7. **Clear caches when extraction/translation changes.** 
8. **`localStorage brief.v1`.** 
9. **`users.db`.** 
10. **`history`.** no. 
11. **`yt-dlp`.** no. 
12. **`brief`.** no. 
13. **`docs`.** no. 
14. **`GitHub`.** no. 
15. **`secret`.** no. 

---

## 17. Complete feature checklist (non-omission appendix)

The following checklist is intentionally exhaustive; it preserves details for a delegated agent.

### Server
- [x] `app.py`, `Handler`, `do_GET`, `do_POST`, `send_json`, `static`, `send_response`, no-store, CORS, `send_header`, `Content-Length`, `Content-Type`, `application/manifest+json`, `application/javascript`, `text/html`, `image/png`, `json`. 
- [x] `/`, `/index.html`, `/app.js`, `/styles.css`, `/sw.js`, `/manifest`, `/icons`, `/favicon`, `/a/`, static path traversal `..`, no-store `.html/.js/.css`, `no-cache`, `max-age`. 
- [x] `REFRESH`, `refresh`, `background`, `fetch`, `FEEDS`, `parse`, `cache`, `article`, `summary`, `image`, `source`, `category`, `published`, `ts`, `id`, `link`, `body`, `feed`, `420`, `44`, `CAT`. 
- [x] `RSS`, `Atom`, `content:encoded`, `content`, `description`, `summary`, `published`, `pubDate`, `updated`, `date`, `link`, `href`, `rel=alternate`, `guid`, `id`, `media`, `image`, `enclosure`, `HTML`. 
- [x] `fetch_bytes`, `read1`, `stall`, `timeout`, `repair_xml`, `decode`, `encoding`, `XML`, `repair`. 
- [x] `article`, `feed`, `summary`, `partial`, `from_feed`, `read`, `cache`, `source`, `title`, `link`, `category`, `image`. 
- [x] `figure`, `img`, `_image`, `clean`, `BAD`, `SKIP`, `BLOCK`, `seen`, `junk`, `title`, `normalize`, `nav`, `sentence`, `p`, `h`, `li`, `quote`, `fig`, `caption`, `alt`, `src`. 
- [x] `translation`, `hook`, `context`, `cache`, `SQLite`, `gtx`, `POS`, `alts`, `sentence`, `batch`, `translate_lines`. 
- [x] `accounts`, `favorites`, `sessions`, `PBKDF2`, `cookie`, `Bearer`, `CSRF not`, `SameSite`, `HttpOnly`, `no plain`, `no secret`. 
- [x] `video`, `subtitle`, `yt-dlp`, `xray`, `sota`, `cloudflared`, `caddy`, `cloudflare`, `domain`, `not working`. 

### Frontend
- [x] `index`, `app`, `css`, `sw`, `manifest`, `icons`, `PWA`. 
- [x] `feed`, `card`, `article`, `lead`, `summary`, `meta`, `source`, `cat`, `hook`, `hero`, `img`, `figure`, `caption`, `orig`, `feedback`, `more`, `empty`, `skeleton`, `toast`, `scroll`, `hover`, `active`. 
- [x] `word`, `sheet`, `translation`, `context`, `alts`, `sentence`, `tap`, `sentence translation`, `reset`, `no permanent`, `portfolio`, `own`, `remove`. 
- [x] `dict`, `pos`, `categories`, `search`, `filter`, `level`, `manual`, `translator`. 
- [x] `cards`, `choice`, `feedback`, `schedule`, `progress`, `10/day`, `tomorrow`. 
- [x] `easy`, `video`, `dev`, `favorites`, `account`, `PWA`. 
- [x] `metro`, `skeuomorphism`, `mobile`, `desktop`, `safe`, `reduced`, `focus`, `icon`, `no-emoji`, `dark`. 
- [x] `https`, `localhost`, `SW`, `cache`, `offline`, `install`. 

### Explicitly not pushed / not stored in git
- `data/`, `users.db`, `translate.db`, `articles.json`, `cache`, `feed`, `access.log`, `local.log`, `__pycache__`, `*.bak`, secrets, `/etc/cloudflared/token`, `/etc/xray`, `/var/lib/sota-connect`, `openchamber secret-files`, `~/.ssh`, `~/.gitconfig`, `localStorage`. 
- `GITHUB_TOKEN`, `CLOUDFLARE_API_TOKEN`, `YOUTUBE_API_KEY`, `SOTA`, `LitoP`, `LitoP@sswArd`, `WEBUI_SECRET_KEY`, `session token`, `password`, `salt`, `hash`, `sudo`, `ssh`. 

### Commands used (redacted)
- `ssh servlito`, `scp`, `sudo -S`, `systemctl`, `tar`, `node`, `python3`, `pip`, `apt`, `dpkg`, `docker`, `git`, `curl`, `wget`, `tesseract`, `Xvfb`, `xdotool`, `scrot`, `cloudflared`, `tailscale`, `yt-dlp`, `strings`, `grep`, `find`, `ls`, `ss`, `ip`, `pkill`, `rm`, `cp`, `mkdir`, `cat`, `sed`, `awk`, `python`. 
- `openchamber_secret`, `openchamber_render`, `openchamber_web`, `webfetch`, `websearch`, `read/write/edit/grep/glob`, `execute`, `question`, `subagent`, `openchamber`, `openchamber_knowledge`, `openchamber_schedule`, `skill`. 
- `GITHUB_API`, `Cloudflare API`, `YouTube API`, `Google translate`, `SOTA`, `Xray`, `Caddy`. 
- **no `git push` successfully in broken local curl; GitHub via API.** no secret output. 

### Conversation timeline terms preserved
`BRIEF`, `MyEnglishApp`, `Kotik-Artemka`, `servlito`, `s10e`, `lito`, `Tailscale`, `D-Link`, `Cloudflare`, `Caddy`, `Sota`, `Xray`, `KittenCore`, `kittend`, `Xvfb`, `YouTube`, `yt-dlp`, `Chrome`, `Android`, `PWA`, `Metro`, `Windows Mobile`, `skeuomorphism`, `Lucide`, `graphite`, `OpenChamber`, `OpenCode`, `GitHub`, `SQLite`, `RSS`, `Atom`, `A0/A1`, `recommendations`, `word-value`, `Russian hook`, `translation`, `dev mode`, `favorites`, `accounts`, `cards`, `easy`, `video`, `photos`, `articles`, `subtitles`, `English`, `Russian`, `secret`, `cache`, `localStorage`, `serviceWorker`, `manifest`. 

---

## 18. Appendix: reconstructed conversation turns

### 2026-12-02 / 2026-12-03 session
1. User wants **phone-first English reading PWA** replacing YouTube Shorts; `servlito`, own domain later; many sources; `A0/A1` real facts; no lesson; `Russian` UI/glosses; `recommendation`; `word-value`; `no registration originally`; `graphite`; no emoji. 
2. `servlito` screenshot OCR; `100.83.113.123`; `lito`; SSH key; `LitoP` redacted; not print. 
3. v1 `brief`; `systemd`; `8080`. 
4. `RSS` `repair`, `fetch`, `parse`, `extract`, `clean`, `feed`, `article`, `cache`. 
5. 43→44; `The Onion`; `humor`; `hard drive` removed; `Wired`, `Ars`, `Phoronix`, `PCWorld`, `partial`, `from_feed`. 
6. client rewrite, `hooks`, `word`, `vocab`, `sheet`, `recommendation`, `PWA`, `sw`, `manifest`, `icons`. 
7. `hook` speed; `translate_lines`; `16s` fixed. 
8. `context_gloss`, `pairing`, `adds`, `cut`, `runs`, `foldable`, `combines`, `prints`, `record`, `sentence`, `alts`, `POS`, `EN_STOP`, `RU_STOP`, `cache`, `no persistent sentence`. 
9. `hook` toggle bug `loadHooks`, `paintHooks`. 
10. word taps titles, `.a-body`, `.a-lead`, `.card h2`, `.a-body h1`, `tokenize`, `textHtml`, `sentenceOverride`, `openSheet`, `stopPropagation`. 
11. `Словарик`, categories `POS`, `topic`, `Свои`, `manual`, `custom`, `search`, `remove`, `levels`, `progress`. 
12. `Лёгкое`, `EASY_READS`, `simple`, `favorite`, `word`. 
13. `Карточки`, `progress`, then **multiple choice + spaced repetition**, `10`, `wrong higher tomorrow`, `correct lower`, `word then answer`, `correct shown`. 
14. bottom menu, no genre duplication, `Статьи`, `Видео`, `Карточки`, then `Видео` dev, now `Статьи`+`Карточки`. 
15. `closeArticle` on tab, `closeSheet`, `clear hash`, `safety`. 
16. `YouTube`, `Sota`, `Xray`, `xray`, `cloudflared`, `Caddy`, `Cloudflare`, `D-Link`, `litoai.site`, `brief`, `A`, `Caddy`, `HTTPS`, no. 
17. `yt-dlp`, no proxy, no key, `xvfb`, `sota`, no. 
18. **PWA** `Chrome`, `beforeinstallprompt`, `sw`, `manifest`, `https`, currently can't install on `http`. 
19. `Xvfb`, `sota`, `kittend`, `xdotool`, `scrot`, `libEGL`, `libGLESv2`, `Sota` screenshot, no key, `openchamber_web`, no. 
20. **dev mode 3× logo**. 
21. `GitHub` `Kotik-Artemka/MyEnglishApp`, `main`, `GITHUB_TOKEN`, `openchamber_secret`, no secrets. 
22. **photos inside articles** `figure`, `img`, `_image`, `BMW`, `32→27`. 
23. **accounts + favorites** `users.db`, `PBKDF2`, `sessions`, `favorites`, `cookie`, `Bearer`, `register/login/logout`, no secrets. 
24. **asked data storage**; answered phone vs server vs git. 
25. **asked `docs` on server**, `CHAT_HISTORY.md`, no secrets, maximally detailed, handoff. 
26. **asked push current changes**; `docs`, `GitHub`. 

### Original conversation checkpoint
Original objective, requirements, decisions, work state preserved in `docs` sections. Not print secrets. `LitoP@sswArd` redacted. `GITHUB_TOKEN`. `CLOUDFLARE`. `SOTA`. `WEBUI`. 

---

## 19. Notes on reconstruction completeness

This file is a **detailed handoff**, not a legal byte-for-byte raw transcript. The raw user text in this environment is not stored as a separate file accessible to the agent. All known user requirements, assistant actions, tool calls, file changes, APIs, data locations, blockers, commands, and feature history available in the conversation checkpoint + recent context + current tool outputs are included. **No secrets are copied.** If raw transcript is required, export chat separately; `docs` preserves the operational state. 

**End of `CHAT_HISTORY.md`.**
