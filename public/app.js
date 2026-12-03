"use strict";

/* ------------------------------------------------------------------ basics */

const CATS = [
  ["all", "Все"],
  ["tech", "Железо"],
  ["games", "Игры"],
  ["3d", "3D и DIY"],
  ["auto", "Авто"],
  ["science", "Наука"],
  ["humor", "Юмор"],
  ["translator", "Переводчик"],
  ["easy", "Лёгкое"],
  ["favorites", "Избранное"],
];

const BOTTOM_NAV = [
  ["articles", "Статьи"],
  ["cards", "Карточки"],
];

const LEVEL_UP = [3, 7, 12, 20, 32];   // score needed for L2..L6
const MAX_LEVEL = 6;

const DEFAULT_STORE = () => ({
  words: {},
  cats: {},
  srcs: {},
  seen: {},
  videoFavs: [],
  videos: [],
  favorites: {},
  account: null,
  cards: { date: "", done: [], answered: 0, stats: {}, correctToday: 0, wrongToday: 0 },
  settings: { hook: true },
});

function loadStore() {
  const fallback = DEFAULT_STORE();
  try {
    const raw = JSON.parse(localStorage.getItem("brief.v1") || "null");
    if (!raw || typeof raw !== "object") return fallback;
    return {
      words: raw.words && typeof raw.words === "object" ? raw.words : {},
      cats: raw.cats && typeof raw.cats === "object" ? raw.cats : {},
      srcs: raw.srcs && typeof raw.srcs === "object" ? raw.srcs : {},
      seen: raw.seen && typeof raw.seen === "object" ? raw.seen : {},
      videoFavs: Array.isArray(raw.videoFavs) ? raw.videoFavs : [],
      videos: Array.isArray(raw.videos) ? raw.videos : [],
      favorites: raw.favorites && typeof raw.favorites === "object" ? raw.favorites : {},
      account: raw.account && typeof raw.account === "object" ? raw.account : null,
      cards: raw.cards && typeof raw.cards === "object"
        ? Object.assign({ date: "", done: [], answered: 0, stats: {}, correctToday: 0, wrongToday: 0 }, raw.cards)
        : { date: "", done: [], answered: 0, stats: {}, correctToday: 0, wrongToday: 0 },
      settings: Object.assign({ hook: true }, raw.settings || {}),
    };
  } catch (error) {
    return fallback;
  }
}

const store = loadStore();
let saveTimer = null;

function saveStore() {
  clearTimeout(saveTimer);
  saveTimer = setTimeout(() => {
    try {
      localStorage.setItem("brief.v1", JSON.stringify(store));
    } catch (error) { /* storage full or disabled */ }
  }, 250);
}

const state = {
  articles: [],
  ranked: [],
  updated: 0,
  category: "all",
  articleCategory: "all",
  shown: 18,
  loading: false,
  openId: null,
  pollTimer: null,
  inAppNav: false,
  sentences: [],
  encArticle: null,
  learnedArticle: null,
  hookBusy: false,
};

const feedEl = document.getElementById("feed");
const tabsEl = document.getElementById("tabs");
const articleEl = document.getElementById("article");
const vocabEl = document.getElementById("vocab");
const sheetEl = document.getElementById("sheet");
const sheetPanel = document.getElementById("sheetPanel");
const refreshBtn = document.getElementById("refresh");
const vocabBtn = document.getElementById("vocabBtn");
const hookToggle = document.getElementById("hookToggle");
const levelChip = document.getElementById("levelChip");
const skeletonTpl = document.getElementById("skeleton");

const esc = (value) => String(value == null ? "" : value)
  .replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;")
  .replace(/"/g, "&quot;").replace(/'/g, "&#39;");

function icon(name, cls = "icon") {
  return `<svg class="${cls}"><use href="#i-${name}"/></svg>`;
}

function relTime(iso) {
  const date = new Date(iso);
  if (isNaN(date)) return "";
  const seconds = Math.max(0, (Date.now() - date.getTime()) / 1000);
  if (seconds < 60) return "только что";
  if (seconds < 3600) return Math.floor(seconds / 60) + " мин";
  if (seconds < 86400) return Math.floor(seconds / 3600) + " ч";
  if (seconds < 86400 * 7) return Math.floor(seconds / 86400) + " дн";
  return date.toLocaleDateString("ru-RU", { day: "numeric", month: "short" });
}

function catLabel(article) {
  return article.category_name || "Новости";
}

/* ------------------------------------------------------------------ words */

function normalizeWord(word) {
  const key = String(word || "")
    .toLowerCase()
    .replace(/^[^a-z0-9]+/, "")
    .replace(/[^a-z0-9'’\-]+$/, "")
    .replace(/['’]s$/, "");
  return /[a-z]/.test(key) ? key : "";
}

function wordScore(word) {
  return (word.enc || 0) + (word.bonus || 0);
}

function wordLevel(word) {
  const score = wordScore(word);
  let level = 1;
  for (const step of LEVEL_UP) {
    if (score >= step) level += 1;
  }
  return Math.min(level, MAX_LEVEL);
}

function tagWord(word, category) {
  if (!word) return;
  const article = state.articles.find((a) => a.id === state.openId);
  const cat = category || (article && article.category) || "";
  if (!cat) return;
  word.cat = cat;
  if (!Array.isArray(word.cats)) word.cats = [];
  if (!word.cats.includes(cat)) word.cats.push(cat);
}

function ensureWord(wordText) {
  const key = normalizeWord(wordText);
  if (!key) return null;
  let word = store.words[key];
  if (!word) {
    word = {
      w: String(wordText).replace(/^[^A-Za-z0-9]+|[^A-Za-z0-9'’\-]+$/g, "") || wordText,
      enc: 1,
      taps: 0,
      bonus: 0,
      first: Date.now(),
      last: Date.now(),
      t: "",
      pos: "",
      alts: [],
      manual: false,
      cat: "",
      cats: [],
    };
    store.words[key] = word;
  }
  return word;
}

function portfolioStats() {
  const entries = Object.entries(store.words).map(([key, word]) => ({
    key,
    word,
    level: wordLevel(word),
    score: wordScore(word),
  }));
  let points = 0;
  const byLevel = [0, 0, 0, 0, 0, 0, 0];
  let today = 0;
  const dayStart = new Date();
  dayStart.setHours(0, 0, 0, 0);
  for (const item of entries) {
    points += item.level * 10;
    byLevel[item.level] = (byLevel[item.level] || 0) + 1;
    if ((item.word.first || 0) >= dayStart.getTime()) today += 1;
  }
  const level = Math.floor(points / 100) + 1;
  const floor = (level - 1) * 100;
  const progress = Math.min(100, Math.round(((points - floor) / 100) * 100));
  return { entries, points, byLevel, today, level, progress };
}

function updateLevelChip() {
  const stats = portfolioStats();
  levelChip.textContent = "L" + stats.level;
  levelChip.title = stats.points + " очков слов";
}

function pruneSeen() {
  const ids = Object.keys(store.seen);
  if (ids.length <= 1200) return;
  ids.sort((a, b) => store.seen[a] - store.seen[b]);
  for (const id of ids.slice(0, ids.length - 1200)) delete store.seen[id];
}

function learn(article, delta) {
  if (!article) return;
  const category = article.category;
  const source = article.source;
  store.cats[category] = Math.max(0, (store.cats[category] || 0) + delta);
  store.srcs[source] = Math.max(0, (store.srcs[source] || 0) + delta * 0.6);
  saveStore();
}

function registerEncounters(article) {
  if (!article || state.encArticle === article.id) return;
  state.encArticle = article.id;
  const chunks = [article.title, article.summary];
  for (const block of article.paragraphs || []) chunks.push(block.text);
  const tokens = new Set((chunks.join(" ").toLowerCase().match(/[a-z0-9][a-z0-9'’\-]{2,}/g) || []));
  let bumped = 0;
  for (const token of tokens) {
    const key = normalizeWord(token);
    const word = store.words[key];
    if (!word) continue;
    if (word.lastArt === article.id) continue;
    word.enc = (word.enc || 0) + 1;
    word.last = Date.now();
    word.lastArt = article.id;
    tagWord(word, article.category);
    bumped += 1;
  }
  if (bumped) {
    saveStore();
    updateLevelChip();
    toast("+" + bumped + (bumped === 1 ? " слово окрепло" : " слов окрепли"));
  }
}

/* ------------------------------------------------------------------ toast */

let toastTimer = null;

function toast(text) {
  let el = document.getElementById("toast");
  if (!el) {
    el = document.createElement("div");
    el.id = "toast";
    el.className = "toast";
    document.body.appendChild(el);
  }
  el.textContent = text;
  el.classList.add("show");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.classList.remove("show"), 2200);
}

/* ------------------------------------------------------------------ settings */

function applySettings() {
  document.body.classList.toggle("no-hooks", !store.settings.hook);
  hookToggle.classList.toggle("on", !!store.settings.hook);
  hookToggle.setAttribute("aria-pressed", String(!!store.settings.hook));
  updateLevelChip();
  paintHooks();
}

/* ------------------------------------------------------------------ ranking */

function rebuildRank(resetShown) {
  const now = Date.now();
  const base = state.articles.filter(
    (article) => state.category === "all" || article.category === state.category
  );
  const maxCat = Math.max(1, ...Object.values(store.cats));
  const maxSrc = Math.max(1, ...Object.values(store.srcs));

  const pool = base.map((article) => {
    const stamp = new Date(article.published).getTime() || 0;
    const ageHours = Math.max(0, (now - stamp) / 3600000);
    const recency = Math.exp(-ageHours / 72);
    const catWeight = store.cats[article.category] || 0;
    const cat = catWeight > 0 ? 0.45 + 0.55 * (catWeight / maxCat) : 0.38;
    const src = (store.srcs[article.source] || 0) / maxSrc;
    const seen = store.seen[article.id] ? -0.55 : 0.04;
    return {
      article,
      score: recency * 0.42 + cat * 0.36 + src * 0.08 + seen + Math.random() * 0.12,
    };
  }).sort((a, b) => b.score - a.score);

  // keep nearby cards from the same publisher, so the feed feels mixed
  const ranked = [];
  const recentSources = [];
  while (pool.length) {
    let index = pool.findIndex((item) => !recentSources.includes(item.article.source));
    if (index < 0) index = 0;
    const [item] = pool.splice(index, 1);
    ranked.push(item.article);
    recentSources.push(item.article.source);
    if (recentSources.length > 2) recentSources.shift();
  }

  state.ranked = ranked;
  if (resetShown) state.shown = 18;
}

function isFavorite(articleId) {
  return !!(store.favorites && store.favorites[articleId]);
}

async function apiPost(path, body) {
  const headers = { "Content-Type": "application/json" };
  if (store.account && store.account.token) headers.Authorization = "Bearer " + store.account.token;
  const response = await fetch(path, {
    method: "POST", headers, credentials: "same-origin", body: JSON.stringify(body || {}),
  });
  const data = await response.json().catch(() => ({}));
  return { ok: response.ok && data.ok !== false, data, status: response.status };
}

async function loadFavorites() {
  if (!store.account || !store.account.token) return;
  try {
    const response = await fetch("/api/favorites", {
      credentials: "same-origin",
      headers: { Authorization: "Bearer " + store.account.token },
    });
    const data = await response.json();
    const ids = data.article_ids || [];
    store.favorites = {};
    for (const id of ids) store.favorites[id] = Date.now();
    saveStore();
  } catch (error) { /* keep local */ }
}

async function toggleFavorite(articleId, favorite) {
  try {
    const result = await apiPost("/api/favorite", { article_id: articleId, favorite });
    if (!result.ok) return false;
    if (!store.favorites) store.favorites = {};
    if (favorite) store.favorites[articleId] = Date.now();
    else delete store.favorites[articleId];
    saveStore();
    return true;
  } catch (error) { return false; }
}

/* ------------------------------------------------------------------ accounts */

const accountEl = document.getElementById("account");

function openAccount() {
  if (!accountEl) return;
  if (!sheetEl.hidden) closeSheet();
  closeArticle();
  accountEl.hidden = false;
  document.body.style.overflow = "hidden";
  renderAccount();
}

function closeAccount() {
  if (!accountEl) return;
  accountEl.hidden = true;
  accountEl.innerHTML = "";
  document.body.style.overflow = "";
}

function renderAccount() {
  if (!accountEl) return;
  const user = store.account;
  const logged = !!(user && user.token);
  accountEl.innerHTML = `<div class="a-top">
      <button class="iconbtn" id="ac-close" aria-label="Назад">${icon("back")}</button>
      <span class="src">Аккаунт</span><span style="width:38px"></span></div>
    <div class="a-body v-body">
      ${logged
        ? `<div class="e-note">Вошёл как <b>${esc(user.username || "")}</b>. Избранное синхронизируется на сервере.</div>
           <button class="v-btn" id="ac-logout">Выйти</button>`
        : `<div class="v-add" style="margin-top:12px">
             <input id="ac-user" class="v-input" placeholder="логин (3-32, A-Za-z0-9_.-)" autocomplete="username">
             <input id="ac-pass" class="v-input" type="password" placeholder="пароль (мин. 6)" autocomplete="current-password">
             <div class="v-add-row">
               <button class="v-btn" id="ac-login">Войти</button>
               <button class="v-btn" id="ac-register">Создать аккаунт</button>
             </div>
             <p class="e-meta">Минимальный аккаунт для избранного. Пароль хэшируется на сервере, не выводится.</p>
           </div>`}
      <div class="v-tr-line" id="ac-msg"></div>
    </div>`;
  document.getElementById("ac-close").addEventListener("click", closeAccount);
  const msg = () => document.getElementById("ac-msg");
  if (logged) {
    document.getElementById("ac-logout").addEventListener("click", async () => {
      try { await apiPost("/api/logout", {}); } catch (error) { /* ignore */ }
      store.account = null;
      store.favorites = {};
      saveStore();
      renderAccount();
    });
  } else {
    const submit = async (path) => {
      const username = document.getElementById("ac-user").value.trim();
      const password = document.getElementById("ac-pass").value;
      try {
        const result = await apiPost(path, { username, password });
        if (!result.ok) { msg().textContent = result.data.error || "ошибка"; return; }
        store.account = { username: result.data.user.username, token: result.data.token };
        saveStore();
        await loadFavorites();
        renderAccount();
      } catch (error) { msg().textContent = "не получилось"; }
    };
    document.getElementById("ac-login").addEventListener("click", () => submit("/api/login"));
    document.getElementById("ac-register").addEventListener("click", () => submit("/api/register"));
  }
}

/* ------------------------------------------------------------------ feed */

function switchCategory(key) {
  if (key === "articles") key = state.articleCategory || "all";
  const articleOpen = !articleEl.hidden
    || location.hash.startsWith("#a/") || location.pathname.startsWith("/a/");
  if (state.category === key && !articleOpen) return;

  // Close any open article; bottom menu switches section, not just highlights it.
  if (!sheetEl.hidden) closeSheet();
  closeArticle();
  if (location.hash.startsWith("#a/")) {
    history.replaceState(null, "", location.pathname + location.search);
  } else if (location.pathname.startsWith("/a/")) {
    history.replaceState(null, "", "/" + location.search);
  }

  if (key !== "video" && key !== "cards") state.articleCategory = key;
  state.category = key;
  renderTabs();
  rebuildRank(true);
  renderFeed();
  // Safety net: some renders re-set overflow; make sure the article overlay is off.
  closeArticle();
  window.scrollTo({ top: 0, behavior: "smooth" });
}

function renderBottomNav() {
  let nav = document.getElementById("bottomnav");
  if (!nav) {
    nav = document.createElement("nav");
    nav.id = "bottomnav";
    nav.className = "bottomnav";
    nav.setAttribute("aria-label", "Главное меню");
    document.body.appendChild(nav);
  }
  const section = state.category === "video" ? "video"
    : state.category === "cards" ? "cards" : "articles";
  nav.innerHTML = BOTTOM_NAV.map(([key, label]) => `
    <button type="button" data-cat="${esc(key)}" aria-pressed="${key === section}"
      aria-label="${esc(label)}" title="${esc(label)}">${esc(label)}</button>`).join("");
  nav.querySelectorAll("button[data-cat]").forEach((button) => {
    button.addEventListener("click", () => switchCategory(button.dataset.cat));
  });
}

function renderTabs() {
  tabsEl.innerHTML = CATS.map(([key, label]) =>
    `<button class="tab" data-cat="${key}" aria-pressed="${key === state.category}">${esc(label)}</button>`
  ).join("");
  tabsEl.querySelectorAll(".tab").forEach((button) => {
    button.addEventListener("click", () => switchCategory(button.dataset.cat));
  });
  renderBottomNav();
}

function featureCard(article) {
  const hero = article.image
    ? `<div class="hero"><img loading="lazy" src="${esc(article.image)}" alt=""
         onerror="this.parentNode.remove()"></div>`
    : "";
  const summary = article.summary
    ? `<p class="summary">${esc(article.summary)}</p>` : "";
  return `<article class="card" data-id="${esc(article.id)}">
    ${hero}
    <div class="body">
      <div class="meta">
        <span class="cat ${esc(article.category)}">${esc(catLabel(article))}</span>
        <span class="sep">·</span>
        <span>${esc(article.source)}</span>
        <span class="sep">·</span>
        <span>${esc(relTime(article.published))}</span>
      </div>
      <h2>${tokenize(article.title)}</h2>
      <div class="hook" data-id="${esc(article.id)}"></div>
      ${summary}
      <div class="foot">${icon("chevron")}</div>
    </div>
  </article>`;
}

function renderTranslator() {
  feedEl.innerHTML = `
    <div class="v-tr tr-page">
      <div class="v-tr-title">${icon("lang")} Встроенный переводчик</div>
      <div class="v-add-row">
        <input id="tr-in" class="v-input" placeholder="слово или фраза…" autocomplete="off"
          autocapitalize="none" spellcheck="false">
        <button class="v-btn" id="tr-go">Перевести</button>
      </div>
      <div class="v-tr-out" id="tr-out"></div>
      <p class="tr-hint">Одно слово можно сразу добавить в словарик. Контекстный перевод слова работает и внутри статей.</p>
    </div>`;
  setupTranslator("tr-in", "tr-go", "tr-out");
}

function setupTranslator(inputId, goId, outId) {
  const trIn = document.getElementById(inputId);
  const trOut = document.getElementById(outId);
  const doTranslate = async () => {
    const text = trIn.value.trim();
    if (!text) return;
    trOut.innerHTML = `<div class="v-tr-line loading">перевожу…</div>`;
    const single = /^[A-Za-z][A-Za-z0-9'’\-]*$/.test(text);
    const mode = single ? "word" : "sentence";
    try {
      const response = await fetch(
        "/api/translate?mode=" + mode + "&q=" + encodeURIComponent(text));
      const data = await response.json();
      const alts = (data.alts || []).slice(0, 8);
      const addBtn = single && data.translation
        ? `<button class="v-btn" id="tr-add">В словарь</button>` : "";
      trOut.innerHTML = `
        <div class="v-tr-line"><b>${esc(data.translation || "не получилось")}</b>${
          data.pos ? ` <span class="v-pos">${esc(data.pos)}</span>` : ""}</div>
        ${alts.length ? `<div class="v-tr-alts">${alts.map((a) => `<span>${esc(a)}</span>`).join("")}</div>` : ""}
        ${addBtn}`;
      const add = document.getElementById("tr-add");
      if (add) add.addEventListener("click", () => addManualWord(text, data.translation, ""));
    } catch (error) {
      trOut.innerHTML = `<div class="v-tr-line">Не получилось перевести.</div>`;
    }
  };
  document.getElementById(goId).addEventListener("click", doTranslate);
  trIn.addEventListener("keydown", (e) => { if (e.key === "Enter") doTranslate(); });
}

function bindCards() {
  feedEl.querySelectorAll(".card[data-id]").forEach((card) => {
    card.addEventListener("click", (event) => {
      if (event.target.closest(".w")) return;   // word tap shouldn't open the article
      state.inAppNav = true;
      location.hash = "#a/" + encodeURIComponent(card.dataset.id);
    });
  });
}

/* ------------------------------------------------------------------ easy reading */

const EASY_READS = [
  { category: "tech", title: "What is Wi-Fi?", text:
    "Wi-Fi is a radio link. A router sends data to your phone, and your phone sends data back. You do not need a cable. The name does not mean wireless fidelity to a network you can touch. Small facts go over the air. Speed can change with distance, walls, and other networks." },
  { category: "tech", title: "Inside a small computer", text:
    "A tiny computer has a chip, memory, storage, and pins. The chip does simple steps very fast. Memory holds data for now. Storage keeps data when power is off. Pins connect sensors and lights. A lot of useful things are just a small computer with good software." },
  { category: "tech", title: "Old hardware can still work", text:
    "An old laptop can read files, write documents, and play video. It may be slower. It may have a small screen. It may need a new battery. But old hardware is often good for one clear job. A used tool does not have to be perfect to be useful." },
  { category: "3d", title: "How a 3D printer works", text:
    "A small 3D printer adds plastic layer by layer. The model is sliced into thin layers. A hot nozzle moves and melts a thin thread called filament. One layer cools, then the next is added. A flat part can take minutes. A tall part can take hours." },
  { category: "3d", title: "A simple repair idea", text:
    "Before you buy a new part, check the old one. A screw can be loose. A cable can be pulled. A corner can be broken. A small printed piece can fit again. Fixing one part is often cheaper than replacing the whole thing." },
  { category: "3d", title: "FDM and resin are different", text:
    "FDM printers melt plastic thread. They are simple and safe for many projects. Resin printers harden liquid with light. They can print fine detail, but you need care, cleaning, and safety. The best printer is the one that fits your work." },
  { category: "games", title: "What is a frame rate?", text:
    "A game draws many pictures every second. Frame rate is how many pictures you see. A higher number can feel smoother. If the number changes a lot, the game can feel rough. Graphics, input, and code all matter." },
  { category: "games", title: "A game loop", text:
    "Many games run a simple loop. Read input. Update the world. Draw the screen. Repeat. A button changes a value. The world moves. The picture is drawn again. Small rules can create a big game." },
  { category: "auto", title: "What a brake pad does", text:
    "A brake pad presses against a metal disc to slow a wheel. Friction turns motion into heat. Brakes must be checked. Worn pads can make a car stop worse. Braking well is part of driving safely." },
  { category: "auto", title: "A tire is not just rubber", text:
    "A tire holds air, carries weight, and touches the road. The sidewall flexes. The tread touches the ground. Tire pressure changes grip and wear. A damaged tire is dangerous. Check it when it is cold." },
  { category: "science", title: "Why the sky is blue", text:
    "Sunlight has many colors. Air scatters short blue light more than red light. You see scattered blue light from all directions. Near sunset, light travels through more air, and red can look stronger. It is a small effect with a clear result." },
  { category: "science", title: "What a microcontroller is", text:
    "A microcontroller is a small computer on one chip. It can read a sensor, make a decision, and turn something on. It has memory and simple instructions. It is not a full phone. It is enough for a focused job." },
  { category: "science", title: "Water is made of atoms", text:
    "Water is made of tiny parts. Two hydrogen atoms join one oxygen atom. The small structure helps water be liquid at common temperatures. It can be ice, liquid water, or steam. Big effects start with a tiny structure." },
  { category: "humor", title: "A quiet robot", text:
    "A robot can be useful and boring. It can sort parts. It can count things. It can wait. It can do one job again and again. The funny part is that a machine can be useful without being noisy." },
];

function favoriteCats() {
  return Object.entries(store.cats || {})
    .filter(([, score]) => score > 0)
    .sort((a, b) => b[1] - a[1])
    .map(([key]) => key);
}

function easyEntries() {
  const favs = favoriteCats();
  const favSet = new Set(favs);
  const order = favs.length
    ? [...favs, ...EASY_READS.map((x) => x.category).filter((c) => !favSet.has(c))]
    : [];
  const rank = (item) => {
    const idx = order.indexOf(item.category);
    return idx === -1 ? 999 : idx;
  };
  return EASY_READS.slice().sort((a, b) =>
    (rank(a) - rank(b)) || ((store.cats[b.category] || 0) - (store.cats[a.category] || 0))
      || a.title.localeCompare(b.title));
}

function renderEasy() {
  state.sentences = [];
  const items = easyEntries();
  const catName = (c) => CAT_TAG[c] || c;
  const favs = favoriteCats().map(catName).slice(0, 3);
  const note = favs.length
    ? `<div class="e-note">Сначала твои темы: ${esc(favs.join(", "))}. Простой английский, тап по любому слову.</div>`
    : `<div class="e-note">Отдельный раздел лёгкого чтения. Не статьи, просто короткое интересное. Тап по любому слову.</div>`;
  const html = items.map((item) => `
    <article class="e-card" data-cat="${esc(item.category)}">
      <div class="e-meta"><span class="cat ${esc(item.category)}">${esc(catName(item.category))}</span><span>лёгкое</span></div>
      <h2 class="e-title">${textHtml(item.title)}</h2>
      <p class="e-text">${textHtml(item.text)}</p>
    </article>`).join("");
  feedEl.innerHTML = note + `<div class="e-list">${html}</div>`;
}

function renderFavorites() {
  const ids = Object.keys(store.favorites || {}).filter((id) => store.favorites[id]);
  const articles = ids.map((id) => state.articles.find((a) => a.id === id)).filter(Boolean)
    .sort((a, b) => (store.favorites[b.id] || 0) - (store.favorites[a.id] || 0));
  if (!articles.length) {
    feedEl.innerHTML = `<div class="empty">${icon("book")}
      <p>Пока нет избранного. Открой статью и нажми «В избранное».</p></div>`;
    return;
  }
  feedEl.innerHTML = `<div class="e-list">${articles.map(featureCard).join("")}</div>`;
  bindCards();
}

/* ------------------------------------------------------------------ video */

function youtubeId(url) {
  const value = String(url || "").trim();
  if (/^[A-Za-z0-9_-]{11}$/.test(value)) return value;
  const match = value.match(/(?:youtu\.be\/|v=|embed\/|shorts\/|\/)([A-Za-z0-9_-]{11})/);
  return match ? match[1] : "";
}

function channelRef(raw) {
  const value = String(raw || "").trim();
  if (!value) return "";
  const idMatch = value.match(/UC[A-Za-z0-9_-]{22}/);
  if (idMatch) return idMatch[0];
  const urlMatch = value.match(/(?:channel\/|@)([A-Za-z0-9_.-]+)/);
  return (urlMatch ? urlMatch[1] : value).replace(/^@/, "").trim();
}

const VIDEO_TOPICS = [
  ["all", "Все"], ["tech", "Железо"], ["games", "Игры"], ["3d", "3D и DIY"],
  ["auto", "Авто"], ["science", "Наука"], ["humor", "Юмор"],
];

function videoContext(video) {
  return [video.title || "", video.description || "", video.source || "", video.channel || ""]
    .filter(Boolean).join(" ").slice(0, 900);
}

function renderVideo() {
  state.sentences = [];
  const topic = state.videoTopic || "all";
  const favs = store.videoFavs.slice();
  const favHtml = favs.length
    ? `<div class="v-tags e-meta" style="margin:8px 0">${favs.map((c) => `<i>${esc(c)}</i>`).join("")}</div>` : "";
  const tabs = VIDEO_TOPICS.map(([key, label]) =>
    `<button type="button" class="v-tab" data-vt="${esc(key)}" aria-pressed="${key === topic}">${esc(label)}</button>`).join("");
  feedEl.innerHTML = `
    <div class="e-note">Отдельное пространство <b>Видео</b>. YouTube-рекомендации, <b>только англоязычные</b>, по темам.
      Автоподбор через YouTube Data API / RSS / Piped, без ручного добавления видео; свои рекламные блоки не добавляем.
      Субтитры EN + тап по слову + перевод предложения; избранные каналы выше.</div>
    <div class="v-add" style="margin:12px">
      <div class="v-add-row">
        <input id="v-ch" class="v-input" placeholder="канал в избранное: UC… / @handle / ссылка…" autocomplete="off">
        <button class="v-btn" id="v-fav">В избранное</button>
      </div>
    </div>
    ${favHtml}
    <div class="v-tabs" style="margin:8px 12px">${tabs}</div>
    <div id="v-list" class="e-list"><div class="empty">${icon("inbox")}<p>Ищу англоязычные видео…</p></div></div>`;

  feedEl.querySelectorAll("[data-vt]").forEach((button) => {
    button.addEventListener("click", () => { state.videoTopic = button.dataset.vt; renderVideo(); });
  });
  document.getElementById("v-fav").addEventListener("click", () => {
    const ref = channelRef(document.getElementById("v-ch").value);
    if (!ref) return;
    if (!store.videoFavs.includes(ref)) store.videoFavs.push(ref);
    saveStore();
    renderVideo();
  });

  const listEl = document.getElementById("v-list");
  const fav = store.videoFavs.map(encodeURIComponent).join(",");
  fetch("/api/videos?topic=" + encodeURIComponent(topic) + "&fav=" + fav)
    .then((r) => r.json())
    .then((data) => {
      const videos = data.videos || [];
      if (!videos.length) {
        listEl.innerHTML = `<div class="empty">${icon("inbox")}<p>Нет англоязычных видео.
          ${data.needsKey ? "Нужен YouTube Data API key (`YOUTUBE_API_KEY` через secret-card) или доступ к YouTube/`yt-dlp`." : ""}</p></div>`;
        return;
      }
      listEl.innerHTML = videos.map(videoCardHtml).join("");
      listEl.querySelectorAll("[data-subs]").forEach((button) => {
        button.addEventListener("click", () => renderVideoSubtitles(button.dataset.subs));
      });
    })
    .catch(() => {
      listEl.innerHTML = `<div class="empty">${icon("inbox")}<p>Не получилось получить YouTube-видео.</p></div>`;
    });
}

function videoCardHtml(video) {
  const id = video.id || video.videoId || youtubeId(video.url);
  const embed = id
    ? `<div class="v-embed"><iframe src="${esc(video.embedUrl || ("https://www.youtube-nocookie.com/embed/" + id))}"
         title="${esc(video.title || "YouTube")}" loading="lazy" allowfullscreen
         allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture"></iframe></div>`
    : `<a class="a-orig" href="${esc(video.url)}" target="_blank" rel="noopener">${esc(video.url)}</a>`;
  const context = videoContext(video);
  return `<article class="e-card v-card" data-id="${esc(id || "")}">
    <div class="e-meta"><span class="cat science">EN</span><span>${esc(video.source || video.channel || "YouTube")}</span></div>
    <h2 class="e-title">${esc(video.title || "YouTube video")}</h2>
    ${embed}
    <div class="v-actions"><button class="v-btn" data-subs="${esc(id || "")}">Субтитры + перевод</button>
      <a class="v-btn" href="${esc(video.url)}" target="_blank" rel="noopener">Открыть</a></div>
    <div class="e-meta" style="margin-top:8px">контекст под видео · английский + тап по слову</div>
    <p class="e-text">${context ? textHtml(context) : ""}</p>
    <div class="v-subs" id="subs-${esc(id || "")}"></div>
  </article>`;
}

function renderVideoSubtitles(videoId) {
  const id = youtubeId(videoId);
  const box = document.getElementById("subs-" + id);
  if (!id || !box) return;
  box.innerHTML = `<div class="e-note">Ищу английские субтитры…</div>`;
  fetch("/api/subtitles?id=" + encodeURIComponent(id))
    .then((r) => r.json())
    .then((data) => {
      const segments = data.segments || [];
      const full = data.full || segments.map((s) => s.text).join(" ");
      const segHtml = segments.slice(0, 400).map((seg) =>
        `<div class="sub-line"><span class="sub-time">${esc(seg.start || "")}</span> ${textHtml(seg.text)}</div>`).join("");
      box.innerHTML = `
        <div class="e-note">Субтитры EN ${data.ok ? "· " + esc(data.provider || "") : "· нет данных"}</div>
        ${full ? `<div class="sub-full">${textHtml(full)}</div>` : ""}
        ${segHtml || `<div class="e-note">${esc(data.error || "Нет субтитров. Нужен yt-dlp + доступ к YouTube.")}</div>`}`;
    })
    .catch(() => { box.innerHTML = `<div class="e-note">Не получилось загрузить субтитры.</div>`; });
}

/* ------------------------------------------------------------------ cards */

const CARDS_PER_DAY = 10;

function todayKey(offsetDays = 0) {
  const date = new Date();
  date.setDate(date.getDate() + offsetDays);
  return date.toISOString().slice(0, 10);
}

function cardPool() {
  return Object.entries(store.words || {}).map(([key, word]) => ({ key, word }))
    .filter((item) => item.word && item.word.t);
}

function cardStats(key) {
  if (!store.cards.stats) store.cards.stats = {};
  if (!store.cards.stats[key]) {
    store.cards.stats[key] = { strength: 0, streak: 0, lapses: 0, correct: 0, wrong: 0, due: "", last: 0 };
  }
  return store.cards.stats[key];
}

function cardWeight(item, today) {
  const stats = cardStats(item.key);
  const due = !stats.due || stats.due <= today;
  const baseWrong = (stats.wrong || 0) + (stats.lapses || 0);
  const baseRight = stats.correct || 0;
  // Wrong answers -> much higher probability (due tomorrow/again);
  // correct answers -> lower probability. Still keep baseline exposure.
  const probability = due
    ? (baseWrong + 1) / (baseWrong + baseRight + 1) + (stats.streak ? 0 : 0.25)
    : (baseWrong + 1) / (baseWrong + baseRight + 1) * 0.15;
  const exposure = 1 + Math.min(5, ((item.word.taps || 0) + (item.word.enc || 0)) * 0.15);
  return Math.max(0.01, probability * exposure);
}

function buildChoices(item, pool) {
  const correct = (item.word.t || "").trim();
  const seen = new Set([correct.toLowerCase()]);
  const distractors = [];
  const others = pool.slice().sort(() => Math.random() - 0.5);
  for (const other of others) {
    if (other.key === item.key) continue;
    const candidate = (other.word.t || "").trim();
    if (!candidate || seen.has(candidate.toLowerCase())) continue;
    seen.add(candidate.toLowerCase());
    distractors.push(candidate);
    if (distractors.length >= 3) break;
  }
  const choices = [correct, ...distractors].filter(Boolean);
  for (let i = choices.length - 1; i > 0; i -= 1) {
    const j = Math.floor(Math.random() * (i + 1));
    [choices[i], choices[j]] = [choices[j], choices[i]];
  }
  return { correct, choices };
}

function answerCard(item, correct, picked, pool) {
  const ok = picked.trim().toLowerCase() === correct.trim().toLowerCase();
  const stats = cardStats(item.key);
  const today = todayKey();
  const tomorrow = todayKey(1);
  stats.last = Date.now();
  if (ok) {
    stats.correct = (stats.correct || 0) + 1;
    stats.streak = (stats.streak || 0) + 1;
    stats.strength = (stats.strength || 0) + 1;
    // correct -> lower probability; push out, not necessarily absent tomorrow
    stats.due = todayKey(1 + Math.min(4, stats.streak));
  } else {
    stats.wrong = (stats.wrong || 0) + 1;
    stats.lapses = (stats.lapses || 0) + 1;
    stats.streak = 0;
    stats.strength = Math.max(0, (stats.strength || 0) - 1);
    // wrong -> higher probability; due tomorrow / again
    stats.due = tomorrow;
  }
  if (!Array.isArray(store.cards.done)) store.cards.done = [];
  store.cards.done.push(item.key);
  store.cards.answered = (store.cards.answered || 0) + 1;
  if (ok) store.cards.correctToday = (store.cards.correctToday || 0) + 1;
  else store.cards.wrongToday = (store.cards.wrongToday || 0) + 1;
  saveStore();
  return ok;
}

function renderCards() {
  const today = todayKey();
  if (!Array.isArray(store.cards.done)) store.cards.done = [];
  if (store.cards.date !== today) {
    store.cards.date = today;
    store.cards.done = [];
    store.cards.answered = 0;
    store.cards.correctToday = 0;
    store.cards.wrongToday = 0;
    saveStore();
  }
  const answeredToday = store.cards.answered || store.cards.done.length || 0;
  const pool = cardPool();
  const available = pool.filter((item) => !store.cards.done.includes(item.key));
  const source = available.length ? available : pool;
  const todays = source.slice().sort((a, b) => cardWeight(b, today) - cardWeight(a, today));
  if (answeredToday >= CARDS_PER_DAY || !todays.length) {
    feedEl.innerHTML = `<div class="empty">${icon("book")}
      <p>${answeredToday >= CARDS_PER_DAY
        ? `На сегодня ${CARDS_PER_DAY} карточек сделано. Неправильные слова попадутся чаще завтра.`
        : `Карточек нет. Тапай слова в статьях/заголовках, переводи их, добавляй свои в Словарик.`}</p></div>`;
    return;
  }
  const item = todays[0];
  const word = item.word;
  const { correct, choices } = buildChoices(item, pool);
  const n = answeredToday + 1;
  const choicesHtml = choices.map((choice, index) =>
    `<button type="button" class="card-choice" data-answer="${esc(choice)}">${index + 1}. ${esc(choice)}</button>`
  ).join("");
  feedEl.innerHTML = `
    <div class="card-progress">
      <div class="card-progress-top">
        <span>${n}/${CARDS_PER_DAY}</span>
        <span>верно ${store.cards.correctToday || 0} · ошибки ${store.cards.wrongToday || 0}</span>
        <span>${Math.round((answeredToday / CARDS_PER_DAY) * 100)}%</span>
      </div>
      <div class="card-progress-track"><i style="width:${Math.min(100, Math.round((answeredToday / CARDS_PER_DAY) * 100))}%"></i></div>
      <div class="card-progress-label">Карточки слов · выбери перевод</div>
    </div>
    <article class="e-card card-flash">
      <div class="e-meta"><span class="cat tech">${esc(word.cat || "слово")}</span><span>${esc(word.pos || "")}</span></div>
      <div class="sh-word" style="margin:14px 0">${esc(word.w)}</div>
      ${word.sent ? `<div class="e-meta">в контексте</div><div class="sh-sent-en" style="margin-bottom:10px">${esc(word.sent)}</div>` : ""}
      <div class="card-choices">${choicesHtml}</div>
      <div class="card-feedback" id="card-feedback" hidden></div>
      <div class="sh-actions" id="card-actions">
        <button class="v-btn" id="card-next" hidden>Дальше</button>
      </div>
    </article>`;

  const buttons = Array.from(feedEl.querySelectorAll(".card-choice"));
  buttons.forEach((button) => {
    button.addEventListener("click", () => {
      if (button.disabled) return;
      const picked = button.dataset.answer || "";
      const ok = answerCard(item, correct, picked, pool);
      buttons.forEach((b) => {
        b.disabled = true;
        if ((b.dataset.answer || "").trim().toLowerCase() === correct.trim().toLowerCase()) b.classList.add("correct");
        if (b === button && !ok) b.classList.add("wrong");
      });
      const feedback = document.getElementById("card-feedback");
      feedback.hidden = false;
      feedback.className = "card-feedback " + (ok ? "ok" : "bad");
      feedback.innerHTML = ok
        ? `<b>Правильно.</b> ${esc(correct)}`
        : `<b>Неправильно.</b> Правильный ответ: <b>${esc(correct)}</b>${(word.alts || []).length
            ? `<div class="sh-alts">${word.alts.slice(0, 5).map((a) => `<span>${esc(a)}</span>`).join("")}</div>` : ""}`;
      const next = document.getElementById("card-next");
      next.hidden = false;
      next.addEventListener("click", () => renderCards(), { once: true });
    });
  });
}

/* ------------------------------------------------------------------ dev mode */

const DEV_TODO = [
  { title: "YouTube-видео: автоподбор", state: "blocked",
    detail: "`/api/videos` есть, но `ok=false`; нужен рабочий `servlito → YouTube`, `yt-dlp`, `YOUTUBE_API_KEY` или proxy; `xray-vpn` `http_code=000`, `Piped` `502`, `Sota` `kittend` без `key`/proxy." },
  { title: "YouTube-субтитры + перевод", state: "blocked",
    detail: "`/api/subtitles` есть; `.vtt` EN + `textHtml` + `/api/translate`, но нет реальных субтитров. Нужен `yt-dlp --write-subs --write-auto-subs`, `ffmpeg` опц., `captions.download` OAuth; `yt-dlp` установлен, YouTube не доступен." },
  { title: "Избранные каналы", state: "todo",
    detail: "`store.videoFavs` + `UC…`, `@handle`, ссылки; избранные выше; но без рабочего YouTube listing `@handle` не резолвится, `UC…`-RSS не проходит." },
  { title: "Видео recommendations English-only", state: "todo",
    detail: "`relevanceLanguage=en`, `defaultAudioLanguage`, `_video_english`; no-ads свои блоки не добавляем; YouTube-nocookie не гарантирует отсутствие рекламы внутри embed." },
  { title: "Sota Connect VPN", state: "blocked",
    detail: "`sota-connect.service` `kittend` active; `xvfb`, `sotavpn`, `xdotool`, `scrot`, `libEGL`, `libGLESv2`; нет `kittend` `key`/`activate`, `SOCKS5/HTTP proxy`, `Timed out waiting for OpenGL frame`; ключ только secret-file." },
  { title: "Внешний домен brief.litoai.site", state: "blocked",
    detail: "Caddy `brief.litoai.site -> 172.20.0.1:8080`, A `91.143.50.63`; D-Link перехватывает `80/443`, `Caddy-HTTPS`, no CGNAT check; `cloudflared` есть, но `CLOUDFLARE_API_TOKEN` не поднял `SOTA`/Tunnel." },
  { title: "`xray-vpn` / `xray`", state: "blocked",
    detail: "`xray` `:::1080/:::2080`, no published ports, `http_code=000`, `SSL UNEXPECTED_EOF`, `xray` `http_code=000`." },
  { title: "Full text edge cases", state: "todo",
    detail: "Wired `partial`, `from_feed`, Phoronix fallback, `extract_blocks`, `clean_blocks`, article cache; `api/article` `partial`." },
];

function renderDevMode() {
  if (!sheetEl.hidden) closeSheet();
  closeArticle();
  feedEl.innerHTML = `
    <div class="e-note dev-note"><b>Dev mode</b> · 3× tap на логотип. Недоделанные функции, блокеры. Секреты не показываются.</div>
    <div class="e-list">${DEV_TODO.map((item) => `
      <article class="e-card dev-card" data-state="${esc(item.state)}">
        <div class="e-meta"><span class="dev-state">${esc(item.state)}</span></div>
        <h2 class="e-title">${esc(item.title)}</h2>
        <p class="e-text">${esc(item.detail)}</p>
      </article>`).join("")}</div>
    <button class="more" id="dev-video">Видео (недоделанное)</button>
    <button class="more" id="dev-close">Вернуться</button>`;
  document.getElementById("dev-video").addEventListener("click", () => {
    state.category = "video";
    renderFeed();
  });
  document.getElementById("dev-close").addEventListener("click", () => { rebuildRank(true); renderFeed(); });
}

function renderFeed() {
  if (state.category === "translator") {
    renderTranslator();
    return;
  }
  if (state.category === "easy") {
    renderEasy();
    return;
  }
  if (state.category === "favorites") {
    renderFavorites();
    return;
  }
  if (state.category === "video") {
    renderVideo();
    return;
  }
  if (state.category === "cards") {
    renderCards();
    return;
  }
  if (!state.articles.length) {
    feedEl.innerHTML = `<div class="empty">
      ${icon("inbox")}
      <p>Сервер собирает статьи из изданий. Первый раз это занимает около минуты.</p>
      <button class="more" id="retry" style="max-width:220px">Попробовать снова</button>
    </div>`;
    const retry = document.getElementById("retry");
    if (retry) retry.addEventListener("click", () => load(true));
    return;
  }
  if (!state.ranked.length) {
    feedEl.innerHTML = `<div class="empty">${icon("inbox")}<p>В этой теме пока пусто.</p></div>`;
    return;
  }
  const visible = state.ranked.slice(0, state.shown);
  let html = visible.map(featureCard).join("");
  if (state.ranked.length > visible.length) {
    html += `<button class="more" id="more">Показать ещё</button>`;
  }
  feedEl.innerHTML = html;
  bindCards();
  loadHooks(visible.map((article) => article.id));
  const more = document.getElementById("more");
  if (more) {
    more.addEventListener("click", () => {
      state.shown += 18;
      renderFeed();
    });
  }
}

function showSkeletons(count = 3) {
  feedEl.innerHTML = "";
  for (let i = 0; i < count; i += 1) {
    feedEl.appendChild(skeletonTpl.content.cloneNode(true));
  }
}

function applyPayload(payload, resetShown) {
  const changed = payload.updated !== state.updated;
  state.articles = payload.articles || [];
  state.updated = payload.updated || 0;
  rebuildRank(resetShown === undefined ? changed : resetShown);
  renderFeed();
  return changed;
}

async function load(force = false) {
  if (state.loading) return;
  state.loading = true;
  if (!state.articles.length || force) showSkeletons();
  try {
    const response = await fetch("/api/articles?cat=all", { cache: "no-store" });
    const payload = await response.json();
    applyPayload(payload, true);
    if (!payload.count) startPolling();
  } catch (error) {
    feedEl.innerHTML = `<div class="empty">${icon("inbox")}
      <p>Не удалось связаться с сервером. Проверь, что он запущен.</p>
      <button class="more" id="retry" style="max-width:220px">Повторить</button>
    </div>`;
    const retry = document.getElementById("retry");
    if (retry) retry.addEventListener("click", () => load(true));
  } finally {
    state.loading = false;
  }
}

function startPolling() {
  if (state.pollTimer) return;
  const started = Date.now();
  state.pollTimer = setInterval(async () => {
    if (Date.now() - started > 150000) {
      clearInterval(state.pollTimer);
      state.pollTimer = null;
      return;
    }
    try {
      const payload = await (await fetch("/api/articles?cat=all", { cache: "no-store" })).json();
      if (payload.count) {
        clearInterval(state.pollTimer);
        state.pollTimer = null;
        applyPayload(payload, true);
      }
    } catch (error) { /* keep waiting */ }
  }, 2500);
}

async function refresh() {
  refreshBtn.classList.add("spin");
  refreshBtn.disabled = true;
  try {
    await fetch("/api/refresh", { cache: "no-store" });
    const before = state.updated;
    let waited = 0;
    while (waited < 90000) {
      await new Promise((resolve) => setTimeout(resolve, 1500));
      waited += 1500;
      const payload = await (await fetch("/api/articles?cat=all", { cache: "no-store" })).json();
      if (payload.updated !== before && payload.count) {
        applyPayload(payload, true);
        break;
      }
    }
  } catch (error) {
    /* ignore, the feed stays as is */
  } finally {
    refreshBtn.classList.remove("spin");
    refreshBtn.disabled = false;
  }
}

/* ------------------------------------------------------------------ hooks */

const hookCache = {};

async function loadHooks(ids) {
  if (!ids.length) return;
  if (store.settings.hook) {
    const missing = ids.filter((id) => !(id in hookCache));
    for (let start = 0; start < missing.length; start += 24) {
      const chunk = missing.slice(start, start + 24);
      try {
        const response = await fetch("/api/hooks?ids=" + chunk.map(encodeURIComponent).join(","));
        const data = await response.json();
        Object.assign(hookCache, data.hooks || {});
      } catch (error) {
        break;
      }
    }
  }
  // Re-rendered cards start empty; paint cached hooks even when nothing is missing.
  paintHooks();
}

function paintHooks() {
  document.querySelectorAll(".hook[data-id], .a-hook[data-id]").forEach((el) => {
    const ru = hookCache[el.dataset.id];
    if (ru && el.textContent !== ru) {
      el.textContent = ru;
      el.classList.add("ready");
    }
  });
}

/* ------------------------------------------------------------------ article */

const articleCache = new Map();

function sentenceSplit(text) {
  const parts = text.match(/[^.!?]+[.!?]+["')\]]*|[^.!?]+$/g);
  return (parts || [text]).map((part) => part.trim()).filter(Boolean);
}

function tokenize(text) {
  return text.split(/([A-Za-z0-9]*[A-Za-z][A-Za-z0-9'’\-]*)/).map((token, index) =>
    index % 2
      ? `<span class="w" data-w="${esc(token)}">${esc(token)}</span>`
      : esc(token)
  ).join("");
}

function textHtml(text) {
  return sentenceSplit(text).map((sentence) => {
    const index = state.sentences.push(sentence) - 1;
    return `<span class="s" data-s="${index}">${tokenize(sentence)}</span>`;
  }).join(" ");
}

function articleHtml(article) {
  state.sentences = [];
  const hero = article.image
    ? `<div class="a-hero"><img src="${esc(article.image)}" alt=""
         onerror="this.parentNode.remove()"></div>`
    : "";
  const lead = article.summary
    ? `<p class="a-lead">${textHtml(article.summary)}</p>` : "";
  const body = (article.paragraphs || []).map((block) =>
    block.t === "h"
      ? `<h2>${esc(block.text)}</h2>`
      : block.t === "img"
        ? `<figure class="a-img"><img src="${esc(block.src)}" alt="${esc(block.alt || "")}"
             loading="lazy" onerror="this.parentNode.remove()">${
             block.caption ? `<figcaption>${esc(block.caption)}</figcaption>` : ""}</figure>`
        : `<p>${textHtml(block.text)}</p>`
  ).join("");
  const note = article.partial
    ? `<div class="a-note">Сайт не отдал полный текст — здесь только описание.
        Полная версия по кнопке ниже.</div>`
    : "";
  const meta = [
    `<span class="cat ${esc(article.category)}">${esc(catLabel(article))}</span>`,
    `<span>${esc(article.source)}</span>`,
    `<span>${esc(relTime(article.published))}</span>`,
  ];
  if (article.read_min) meta.push(`<span>${article.read_min} мин чтения</span>`);
  return `<div class="a-top">
      <button class="iconbtn" id="a-back" aria-label="Назад">${icon("back")}</button>
      <span class="src">${esc(article.source)}</span>
      <a class="iconbtn" href="${esc(article.link)}" target="_blank" rel="noopener"
         aria-label="Оригинал">${icon("external")}</a>
    </div>
    <div class="a-body">
      ${hero}
      <div class="a-meta">
        ${meta.join('<span class="sep">·</span>')}
      </div>
      <h1>${textHtml(article.title)}</h1>
      <div class="hook a-hook" data-id="${esc(article.id)}"></div>
      ${lead}
      ${note}
      <div class="a-tip">Тапни любое слово — покажу перевод и предложение.</div>
      ${body}
      <div class="a-feedback">
        <button data-fb="more">${icon("up")} Больше такого</button>
        <button data-fb="less">${icon("down")} Меньше</button>
      </div>
      <a class="a-orig" href="${esc(article.link)}" target="_blank" rel="noopener">
        ${icon("external")} Читать в источнике
      </a>
      <button class="a-orig a-fav" id="a-fav" aria-pressed="${isFavorite(article.id)}">
        ${icon("book")} ${isFavorite(article.id) ? "В избранном" : "В избранное"}
      </button>
    </div>`;
}

function currentArticle() {
  return articleCache.get(state.openId)
    || state.articles.find((article) => article.id === state.openId);
}

function bindArticle() {
  const back = document.getElementById("a-back");
  if (back) {
    back.addEventListener("click", () => {
      if (state.inAppNav) {
        history.back();
      } else if (location.hash || location.pathname.startsWith("/a/")) {
        location.href = "/";
      } else {
        closeArticle();
      }
    });
  }

  articleEl.querySelectorAll(".a-feedback [data-fb]").forEach((button) => {
    button.addEventListener("click", () => {
      const article = currentArticle();
      if (!article) return;
      if (button.dataset.fb === "more") {
        learn(article, 2.2);
        toast("Буду показывать больше такого");
      } else {
        learn(article, -1.5);
        toast("Буду показывать меньше такого");
      }
      articleEl.querySelector(".a-feedback").classList.add("done");
      rebuildRank(false);
      renderFeed();
    });
  });

  const fav = document.getElementById("a-fav");
  if (fav) {
    fav.addEventListener("click", async () => {
      const article = currentArticle();
      if (!article) return;
      const next = !isFavorite(article.id);
      if (!store.account || !store.account.token) {
        toast("Войди в аккаунт, чтобы сохранять избранное");
        openAccount();
        return;
      }
      const ok = await toggleFavorite(article.id, next);
      if (ok) {
        fav.setAttribute("aria-pressed", String(next));
        fav.innerHTML = `${icon("book")} ${next ? "В избранном" : "В избранное"}`;
        toast(next ? "В избранном" : "Убрано из избранного");
      }
    });
  }
}

function markRead(article) {
  if (!article || state.learnedArticle === article.id) return;
  state.learnedArticle = article.id;
  learn(article, 1);
  store.seen[article.id] = Date.now();
  pruneSeen();
  saveStore();
  updateLevelChip();
}

function closeArticle() {
  articleEl.hidden = true;
  articleEl.innerHTML = "";
  state.openId = null;
  document.body.style.overflow = "";
}

async function openArticleView(id) {
  if (state.openId === id && !articleEl.hidden) return;
  state.openId = id;
  articleEl.hidden = false;
  document.body.style.overflow = "hidden";
  articleEl.scrollTop = 0;

  const cached = state.articles.find((article) => article.id === id);
  const cachedText = articleCache.get(id);
  if (cachedText) {
    articleEl.innerHTML = articleHtml(cachedText);
    bindArticle();
    loadHooks([cachedText.id]);
    paintHooks();
    registerEncounters(cachedText);
    markRead(cachedText);
    return;
  }

  articleEl.innerHTML = `<div class="a-top">
      <button class="iconbtn" id="a-back" aria-label="Назад">${icon("back")}</button>
      <span class="src">${cached ? esc(cached.source) : ""}</span>
      <span style="width:38px"></span>
    </div>
    <div class="a-loading">Открываю статью…</div>`;
  bindArticle();

  try {
    const response = await fetch("/api/article?id=" + encodeURIComponent(id), { cache: "no-store" });
    if (!response.ok) throw new Error("HTTP " + response.status);
    const article = await response.json();
    articleCache.set(id, article);
    if (state.openId !== id) return;
    articleEl.innerHTML = articleHtml(article);
    bindArticle();
    loadHooks([article.id]);
    paintHooks();
    articleEl.scrollTop = 0;
    registerEncounters(article);
    markRead(article);
  } catch (error) {
    if (state.openId !== id) return;
    articleEl.innerHTML = `<div class="a-top">
        <button class="iconbtn" id="a-back" aria-label="Назад">${icon("back")}</button>
        <span class="src">Ошибка</span><span style="width:38px"></span>
      </div>
      <div class="a-loading">Не получилось открыть статью. Попробуй ещё раз или открой оригинал.</div>`;
    bindArticle();
  }
}

function route() {
  const match = location.hash.match(/^#a\/(.+)$/);
  if (match) {
    openArticleView(decodeURIComponent(match[1]));
  } else {
    closeArticle();
  }
}

/* ------------------------------------------------------------------ sheet */

let sheetCtx = null;

function openSheet(wordText, sentenceIndex, countTap, sentenceOverride) {
  const key = normalizeWord(wordText);
  const existed = !!store.words[key];
  const word = ensureWord(wordText);
  if (!word) return;

  if (countTap) {
    if (existed) word.enc = (word.enc || 0) + 1;
    word.taps = (word.taps || 0) + 1;
  }
  const sentence = sentenceOverride != null
    ? String(sentenceOverride)
    : (sentenceIndex != null ? (state.sentences[sentenceIndex] || "") : "");
  if (sentence) word.sent = sentence.slice(0, 420);
  tagWord(word);
  word.last = Date.now();

  sheetCtx = {
    key,
    sentence,
    sentRu: "",
    sentLoading: false,
    context: "",
    ctxLoading: !!sentence,
  };
  saveStore();
  updateLevelChip();
  sheetEl.hidden = false;
  renderSheet();
  document.body.style.overflow = "hidden";

  if (sentence) {
    fetchWord(word, sentence);
  } else if (!word.t && !word.err) {
    fetchWord(word, "");
  }
}

function sheetHtml(word) {
  const level = wordLevel(word);
  const ctx = sheetCtx && sheetCtx.context ? sheetCtx.context : "";
  const ctxLoading = !!(sheetCtx && sheetCtx.ctxLoading);
  const head = ctx || word.t || "";
  const ctxNote = ctx && word.t && ctx.toLowerCase() !== word.t.toLowerCase()
    ? `<div class="sh-ctxnote">перевод в этом предложении</div>`
    : "";
  const variantSource = ctx ? [word.t, ...(word.alts || [])] : (word.alts || []);
  const variants = Array.from(new Set(
    variantSource.filter(Boolean)
  )).filter((value) => !ctx || value.toLowerCase() !== ctx.toLowerCase());
  const pos = word.pos ? `<span class="sh-pos">${esc(word.pos)}</span>` : "";
  const altsHtml = variants.length
    ? `${ctx ? `<div class="sh-alts-label">другие значения</div>` : ""}
       <div class="sh-alts">${variants.slice(0, 6)
         .map((alt) => `<span>${esc(alt)}</span>`).join("")}</div>`
    : "";
  const translation = head
    ? `<div class="sh-tr">${esc(head)}</div>${ctxNote}${
        ctxLoading ? `<div class="sh-ctxhint">уточняю по предложению…</div>` : ""
      }`
    : word.err
      ? `<div class="sh-tr loading">не удалось перевести</div>`
      : `<div class="sh-tr loading">перевожу…</div>`;
  const sentence = sheetCtx && sheetCtx.sentence
    ? `<div class="sh-sentence">
         <div class="sh-sent-en">${esc(sheetCtx.sentence)}</div>
         <div class="sh-sent-ru" id="shSentRu">${
           sheetCtx.sentRu ? esc(sheetCtx.sentRu) : ""
         }</div>
         ${sheetCtx.sentRu ? "" : `<button class="sh-sent-btn" id="shSent">${
           sheetCtx.sentLoading ? "Перевожу…" : "Перевести предложение"
         }</button>`}
       </div>`
    : "";
  return `<div class="sheet-grip"></div>
    <button class="sheet-x" data-close="1" aria-label="Закрыть">${icon("x")}</button>
    <div class="sh-word">${esc(word.w)}</div>
    ${translation}
    <div class="sh-line">${pos}
      <span class="sh-lvl">уровень ${level}</span>
      <span class="sh-enc">встречалось ${word.enc || 0} раз</span>
    </div>
    ${altsHtml}
    ${sentence}
    <div class="sh-actions">
      <button class="sh-know" id="shKnow">
        ${icon("check")} ${word.bonus ? "Закреплено" : "Уже знаю"}
      </button>
      <button class="sh-del" id="shDel" aria-label="Убрать из словарика">${icon("x")} Убрать</button>
      <span class="sh-hint">слово сохранено в портфель</span>
    </div>`;
}

function renderSheet() {
  if (!sheetCtx) return;
  const word = store.words[sheetCtx.key];
  if (!word) {
    closeSheet();
    return;
  }
  sheetPanel.innerHTML = sheetHtml(word);
  const know = document.getElementById("shKnow");
  if (know) {
    know.disabled = !!word.bonus;
    know.addEventListener("click", () => {
      if (word.bonus) return;
      word.bonus = 3;
      word.last = Date.now();
      saveStore();
      updateLevelChip();
      toast("Закреплено: уровень " + wordLevel(word));
      renderSheet();
    });
  }
  const sent = document.getElementById("shSent");
  if (sent) {
    sent.disabled = !!sheetCtx.sentLoading;
    sent.addEventListener("click", translateSheetSentence);
  }
  const del = document.getElementById("shDel");
  if (del && sheetCtx.key) {
    del.addEventListener("click", () => removeWord(sheetCtx.key));
  }
}

async function fetchWord(word, sentence) {
  const key = normalizeWord(word.w);
  try {
    let url = "/api/translate?mode=word&q=" + encodeURIComponent(word.w);
    if (sentence) url += "&ctx=" + encodeURIComponent(sentence);
    const response = await fetch(url);
    const data = await response.json();
    if (data.translation) {
      word.t = data.translation;
      word.pos = data.pos || "";
      word.alts = data.alts || [];
      delete word.err;
      saveStore();
      if (sheetCtx && sheetCtx.key === key && sheetCtx.sentence === sentence) {
        if (data.context) sheetCtx.context = data.context;
        // Full-sentence translation is NOT stored permanently and NOT auto-shown;
        // every sheet open starts with sentRu="" and requires a fresh request.
        sheetCtx.ctxLoading = false;
        renderSheet();
      } else if (!sentence && sheetCtx && sheetCtx.key === key) {
        sheetCtx.ctxLoading = false;
        renderSheet();
      }
    } else {
      word.err = true;
      if (sheetCtx && sheetCtx.key === key && sheetCtx.sentence === sentence) {
        sheetCtx.ctxLoading = false;
        renderSheet();
      }
    }
  } catch (error) {
    if (sheetCtx && sheetCtx.key === key && sheetCtx.sentence === sentence) {
      sheetCtx.ctxLoading = false;
      renderSheet();
    }
  }
}

async function translateSheetSentence() {
  const ctx = sheetCtx;
  if (!ctx || !ctx.sentence || ctx.sentLoading) return;
  const key = ctx.key;
  const sentence = ctx.sentence;
  // Re-ask every time: never treat a previous sentence translation as permanent.
  ctx.sentRu = "";
  ctx.sentLoading = true;
  renderSheet();
  try {
    const response = await fetch(
      "/api/translate?mode=sentence&q=" + encodeURIComponent(sentence)
    );
    const data = await response.json();
    if (sheetCtx === ctx && sheetCtx.key === key && sheetCtx.sentence === sentence) {
      sheetCtx.sentRu = data.translation || "Не получилось перевести.";
    }
  } catch (error) {
    if (sheetCtx === ctx && sheetCtx.key === key && sheetCtx.sentence === sentence) {
      sheetCtx.sentRu = "Не получилось перевести.";
    }
  } finally {
    if (sheetCtx === ctx && sheetCtx.key === key && sheetCtx.sentence === sentence) {
      sheetCtx.sentLoading = false;
      renderSheet();
    }
  }
}

function closeSheet() {
  sheetEl.hidden = true;
  sheetPanel.innerHTML = "";
  sheetCtx = null;
  document.body.style.overflow = (articleEl.hidden && vocabEl.hidden) ? "" : "hidden";
}

/* ------------------------------------------------------------------ vocab */

function openVocab() {
  vocabEl.hidden = false;
  document.body.style.overflow = "hidden";
  vocabEl.scrollTop = 0;
  renderVocab();
}

function closeVocab() {
  vocabEl.hidden = true;
  vocabEl.innerHTML = "";
  document.body.style.overflow = "";
}

/* ------------------------------------------------------------- dictionary */

const POS_LABEL = {
  noun: "сущ.", verb: "глаг.", adj: "прил.", adv: "нареч.", pron: "мест.",
  num: "числ.", prep: "предлог", conj: "союз", part: "частица",
  interj: "межд.", article: "артикль", other: "прочее",
};
const POS_ORDER = ["noun", "verb", "adj", "adv", "pron", "num", "prep",
  "conj", "part", "interj", "article", "other"];
const POS_FILTERS = [["all", "Все"], ["manual", "Свои"],
  ["noun", "Сущ."], ["verb", "Глаг."], ["adj", "Прил."], ["adv", "Нареч."], ["other", "Прочее"]];

function posGroup(word) {
  const p = (word.pos || "").toLowerCase();
  if (p.includes("сущ")) return "noun";
  if (p.includes("глаг")) return "verb";
  if (p.includes("прил")) return "adj";
  if (p.includes("нареч")) return "adv";
  if (p.includes("мест")) return "pron";
  if (p.includes("числ")) return "num";
  if (p.includes("предлог")) return "prep";
  if (p.includes("союз")) return "conj";
  if (p.includes("част")) return "part";
  if (p.includes("межд")) return "interj";
  if (p.includes("артикль")) return "article";
  return "other";
}

const CAT_TAG = { tech: "Железо", games: "Игры", "3d": "3D и DIY", auto: "Авто",
  science: "Наука", humor: "Юмор" };

function topicOf(word) {
  if (word.cat) return CAT_TAG[word.cat] || word.cat;
  if (Array.isArray(word.cats) && word.cats.length) return CAT_TAG[word.cats[0]] || word.cats[0];
  return "";
}

const vocabState = { filter: "all", search: "" };

function vocabEntries() {
  return portfolioStats().entries.slice().sort((a, b) =>
    (b.level - a.level) || (b.score - a.score) || ((b.word.last || 0) - (a.word.last || 0)));
}

function filteredEntries(entries) {
  const query = vocabState.search.trim().toLowerCase();
  const filter = vocabState.filter;
  return entries.filter((item) => {
    if (query) {
      const hay = (item.word.w + " " + (item.word.t || "") + " " + topicOf(item.word)).toLowerCase();
      if (!hay.includes(query)) return false;
    }
    if (filter === "all") return true;
    if (filter === "manual") return !!item.word.manual;
    if (filter === "other") return !POS_ORDER.includes(posGroup(item.word)) || posGroup(item.word) === "other";
    return posGroup(item.word) === filter;
  });
}

function wordRow(item) {
  const w = item.word;
  const pos = posGroup(w);
  const topic = topicOf(w);
  return `<button class="v-row" data-w="${esc(w.w)}">
      <span class="v-word">${esc(w.w)}${w.manual ? `<i class="v-own">своё</i>` : ""}</span>
      <span class="v-tr">${esc(w.t || "—")}</span>
      <span class="v-tags"><i class="pos ${pos}">${esc(POS_LABEL[pos])}</i>${topic
        ? `<i>${esc(topic)}</i>` : ""}<i class="v-lvl">L${item.level}</i></span>
    </button>`;
}

function renderVocabList() {
  const listEl = document.getElementById("v-list");
  if (!listEl) return;
  const all = vocabEntries();
  const items = filteredEntries(all);
  // update tab counts
  vocabEl.querySelectorAll("[data-filter]").forEach((tab) => {
    const f = tab.dataset.filter;
    const count = f === "all" ? all.length
      : f === "manual" ? all.filter((x) => x.word.manual).length
      : f === "other" ? all.filter((x) => !POS_ORDER.includes(posGroup(x.word)) || posGroup(x.word) === "other").length
      : all.filter((x) => posGroup(x.word) === f).length;
    const b = tab.querySelector("b");
    if (b) b.textContent = count;
  });
  if (!items.length) {
    listEl.innerHTML = `<div class="empty">${icon("book")}<p>${
      vocabState.filter === "manual"
        ? "Пока нет своих слов. Добавь слово выше."
        : "Ничего не найдено."
    }</p></div>`;
    return;
  }
  if (vocabState.filter === "all" && !vocabState.search) {
    const groups = POS_ORDER.map((g) => ({
      g,
      rows: items.filter((x) => posGroup(x.word) === g),
    })).filter((x) => x.rows.length);
    const own = items.filter((x) => x.word.manual);
    let html = "";
    if (own.length) {
      html += `<div class="v-grp-h">Свои слова<span>${own.length}</span></div>
        <div class="v-list">${own.map(wordRow).join("")}</div>`;
    }
    for (const group of groups) {
      const rows = group.rows.filter((x) => !x.word.manual);
      if (!rows.length) continue;
      html += `<div class="v-grp-h">${POS_LABEL[group.g]}<span>${rows.length}</span></div>
        <div class="v-list">${rows.map(wordRow).join("")}</div>`;
    }
    listEl.innerHTML = html;
  } else {
    listEl.innerHTML = `<div class="v-list">${items.slice(0, 400).map(wordRow).join("")}</div>`;
  }
  listEl.querySelectorAll(".v-row").forEach((row) => {
    row.addEventListener("click", () => openSheet(row.dataset.w, null, false));
  });
}

async function addManualWord(rawWord, rawRu, rawCat) {
  const key = normalizeWord(rawWord);
  if (!key) return;
  const word = ensureWord(rawWord);
  if (!word) return;
  word.manual = true;
  word.cat = rawCat || "";
  if (rawRu && rawRu.trim()) word.t = rawRu.trim();
  if (!word.t) {
    try {
      const response = await fetch("/api/translate?mode=word&q=" + encodeURIComponent(word.w));
      const data = await response.json();
      if (data.translation) {
        word.t = data.translation;
        word.pos = data.pos || word.pos;
        word.alts = data.alts || word.alts;
      }
    } catch (error) { /* keep it addable anyway */ }
  }
  word.last = Date.now();
  saveStore();
  updateLevelChip();
  renderVocabList();
  toast("Добавлено в словарик");
}

function removeWord(key) {
  delete store.words[key];
  saveStore();
  updateLevelChip();
  renderVocabList();
  closeSheet();
  renderVocab();
}

function renderVocab() {
  const stats = portfolioStats();
  const maxLevel = Math.max(1, ...stats.byLevel.slice(1));
  const dist = [1, 2, 3, 4, 5, 6].map((level) => {
    const count = stats.byLevel[level] || 0;
    const height = count ? Math.max(6, Math.round((count / maxLevel) * 46)) : 3;
    return `<div class="v-d"><i style="height:${height}px"></i>
      <span>${level}</span><b>${count}</b></div>`;
  }).join("");
  const tabs = POS_FILTERS.map(([f, label]) =>
    `<button class="v-tab" data-filter="${f}" aria-pressed="${vocabState.filter === f}">
      ${label}<b>0</b></button>`).join("");
  vocabEl.innerHTML = `<div class="a-top">
      <button class="iconbtn" id="v-back" aria-label="Назад">${icon("back")}</button>
      <span class="src">Словарик</span>
      <span style="width:38px"></span>
    </div>
    <div class="a-body v-body">
      <div class="v-hero">
        <div class="v-level">Портфель слов</div>
        <div class="v-points">${stats.level} <span>уровень</span></div>
        <div class="v-track"><i style="width:${stats.progress}%"></i></div>
        <div class="v-sub">${stats.points} очков · до следующего ${100 - stats.progress}%</div>
      </div>
      <div class="v-stats">
        <div><b>${stats.entries.length}</b><span>слов</span></div>
        <div><b>${stats.today}</b><span>сегодня</span></div>
        <div><b>${stats.points}</b><span>очков</span></div>
      </div>
      <div class="v-dist">${dist}</div>

      <div class="v-add" id="v-add">
        <input id="v-add-w" class="v-input" placeholder="Добавить слово…" autocomplete="off"
          autocapitalize="none" spellcheck="false">
        <input id="v-add-ru" class="v-input" placeholder="перевод (можно оставить пустым)" autocomplete="off">
        <div class="v-add-row">
          <input id="v-add-cat" class="v-input" placeholder="своя категория (необяз.)" autocomplete="off">
          <button class="v-btn" id="v-add-btn">Добавить</button>
        </div>
      </div>

      <div class="v-search">
        <input id="v-search" class="v-input" placeholder="Поиск по слову, переводу, категории…"
          value="${esc(vocabState.search)}" autocomplete="off">
      </div>
      <div class="v-tabs" id="v-tabs">${tabs}</div>
      <div id="v-list"></div>
    </div>`;

  document.getElementById("v-back").addEventListener("click", closeVocab);

  // add manual word
  const addBtn = document.getElementById("v-add-btn");
  const addW = document.getElementById("v-add-w");
  const addRu = document.getElementById("v-add-ru");
  const addCat = document.getElementById("v-add-cat");
  const submitAdd = () => {
    if (!addW.value.trim()) return;
    const w = addW.value, ru = addRu.value, cat = addCat.value;
    addW.value = ""; addRu.value = ""; addCat.value = "";
    addManualWord(w, ru, cat);
  };
  addBtn.addEventListener("click", submitAdd);
  [addW, addRu, addCat].forEach((el) =>
    el.addEventListener("keydown", (e) => { if (e.key === "Enter") submitAdd(); }));

  // search + filters
  document.getElementById("v-search").addEventListener("input", (e) => {
    vocabState.search = e.target.value;
    renderVocabList();
  });
  vocabEl.querySelectorAll("[data-filter]").forEach((tab) => {
    tab.addEventListener("click", () => {
      vocabState.filter = tab.dataset.filter;
      vocabEl.querySelectorAll("[data-filter]").forEach((t) =>
        t.setAttribute("aria-pressed", t === tab ? "true" : "false"));
      renderVocabList();
    });
  });

  renderVocabList();
}

/* ------------------------------------------------------------------ init */

document.addEventListener("click", (event) => {
  const close = event.target.closest("[data-close]");
  if (close && sheetEl.contains(close)) {
    closeSheet();
    return;
  }
  const wordEl = event.target.closest(".w");
  if (wordEl && articleEl.contains(wordEl)) {
    event.preventDefault();
    event.stopPropagation();
    const sentenceEl = wordEl.closest(".s");
    openSheet(
      wordEl.dataset.w || wordEl.textContent,
      sentenceEl ? Number(sentenceEl.dataset.s) : null,
      true
    );
    return;
  }
  if (wordEl && feedEl.contains(wordEl)) {
    event.preventDefault();
    event.stopPropagation();
    const sentenceEl = wordEl.closest(".s");
    if (sentenceEl && state.sentences[Number(sentenceEl.dataset.s)]) {
      openSheet(wordEl.dataset.w || wordEl.textContent, Number(sentenceEl.dataset.s), true);
      return;
    }
    const card = wordEl.closest(".card");
    const article = card && state.articles.find((a) => a.id === card.dataset.id);
    const titleEl = wordEl.closest("h2");
    openSheet(
      wordEl.dataset.w || wordEl.textContent,
      null,
      true,
      (article && article.title) || (titleEl && titleEl.textContent) || ""
    );
    return;
  }
});

reflectSettingsAndBoot();

let deferredPrompt = null;

function isStandalone() {
  return window.matchMedia("(display-mode: standalone)").matches
    || window.matchMedia("(display-mode: minimal-ui)").matches
    || navigator.standalone === true;
}

function showInstall() {
  const btn = document.getElementById("installBtn");
  if (btn && !isStandalone()) btn.hidden = false;
}

function hideInstall() {
  const btn = document.getElementById("installBtn");
  if (btn) btn.hidden = true;
}

function reflectSettingsAndBoot() {
  applySettings();
  refreshBtn.addEventListener("click", refresh);
  vocabBtn.addEventListener("click", openVocab);
  const accountBtn = document.getElementById("accountBtn");
  if (accountBtn) accountBtn.addEventListener("click", openAccount);
  hookToggle.addEventListener("click", () => {
    store.settings.hook = !store.settings.hook;
    saveStore();
    applySettings();
    renderFeed();
  });
  window.addEventListener("hashchange", route);

  // PWA install (Chrome): capture beforeinstallprompt, expose a button.
  window.addEventListener("beforeinstallprompt", (event) => {
    event.preventDefault();
    deferredPrompt = event;
    showInstall();
  });
  window.addEventListener("appinstalled", () => {
    deferredPrompt = null;
    hideInstall();
    toast("Установлено как приложение");
  });
  const installBtn = document.getElementById("installBtn");
  if (installBtn) {
    installBtn.addEventListener("click", async () => {
      if (!deferredPrompt) return;
      deferredPrompt.prompt();
      try { await deferredPrompt.userChoice; } catch (error) { /* ignore */ }
      deferredPrompt = null;
      hideInstall();
    });
  }
  if (isStandalone()) hideInstall();

  const brandEl = document.getElementById("brand");
  let brandTaps = 0;
  let brandLastTap = 0;
  if (brandEl) {
    brandEl.addEventListener("click", () => {
      const now = Date.now();
      brandTaps = (now - brandLastTap > 600) ? 1 : brandTaps + 1;
      brandLastTap = now;
      if (brandTaps >= 3) { brandTaps = 0; renderDevMode(); }
    });
  }

  renderTabs();
  showSkeletons();
  load();
  if (store.account && store.account.token) loadFavorites();

  if (location.pathname.startsWith("/a/")) {
    const deepId = decodeURIComponent(location.pathname.slice(3).replace(/\/$/, ""));
    if (deepId) openArticleView(deepId);
  } else {
    route();
  }

  if ("serviceWorker" in navigator
      && (location.protocol === "https:"
        || location.hostname === "localhost"
        || location.hostname === "127.0.0.1")) {
    window.addEventListener("load", () => {
      navigator.serviceWorker.register("/sw.js").catch(() => {});
    });
  }
}
