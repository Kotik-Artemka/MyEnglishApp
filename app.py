#!/usr/bin/env python3
"""BRIEF - minimal personal news feed.

Fetches RSS/Atom feeds, keeps a small cache, serves a PWA and extracts
article text on demand. No external services, no API keys.
"""
import concurrent.futures
import shutil
import subprocess
import tempfile
import difflib
import hashlib
import hmac
import html as html_lib
import json
import os
import re
import secrets
import socket
import sqlite3
import threading
import time
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
from datetime import datetime, timezone
from email.utils import parsedate_to_datetime
from html.parser import HTMLParser
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from http.cookies import SimpleCookie

ROOT = os.path.dirname(os.path.abspath(__file__))
PUBLIC = os.path.join(ROOT, "public")
DATA = os.path.join(ROOT, "data")
CACHE = os.path.join(DATA, "cache")
FEED_BODIES = os.path.join(DATA, "feed")
ARTICLES_JSON = os.path.join(DATA, "articles.json")
TRANS_DB = os.path.join(DATA, "translate.db")
USERS_DB = os.path.join(DATA, "users.db")
SESSION_SECONDS = 30 * 24 * 60 * 60
os.makedirs(CACHE, exist_ok=True)
os.makedirs(FEED_BODIES, exist_ok=True)

UA = ("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36")
REFRESH_SECONDS = 30 * 60

# source, url, category
FEEDS = [
    ("The Verge", "https://www.theverge.com/rss/index.xml", "tech"),
    ("Ars Technica", "https://arstechnica.com/feed/", "tech"),
    ("Tom's Hardware", "https://www.tomshardware.com/feeds/all", "tech"),
    ("PCWorld", "https://www.pcworld.com/feed", "tech"),
    ("TechCrunch", "https://techcrunch.com/feed/", "tech"),
    ("Wired", "https://www.wired.com/feed/rss", "tech"),
    ("Hackaday", "https://hackaday.com/feed/", "tech"),
    ("IEEE Spectrum", "https://spectrum.ieee.org/feeds/feed.rss", "tech"),
    ("Tom's Guide", "https://www.tomsguide.com/feeds/all", "tech"),
    ("Lobsters", "https://lobste.rs/rss", "tech"),
    ("Android Authority", "https://www.androidauthority.com/feed/", "tech"),
    ("9to5Mac", "https://9to5mac.com/feed/", "tech"),
    ("Phoronix", "https://www.phoronix.com/rss.php", "tech"),
    ("ServeTheHome", "https://www.servethehome.com/feed/", "tech"),
    ("Digital Trends", "https://www.digitaltrends.com/feed/", "tech"),
    ("TechRadar", "https://www.techradar.com/rss", "tech"),
    ("PC Gamer", "https://www.pcgamer.com/rss/", "games"),
    ("IGN", "https://feeds.ign.com/ign/all", "games"),
    ("Eurogamer", "https://www.eurogamer.net/feed", "games"),
    ("Rock Paper Shotgun", "https://www.rockpapershotgun.com/feed", "games"),
    ("GameSpot", "https://www.gamespot.com/feeds/news/", "games"),
    ("VG247", "https://www.vg247.com/feed", "games"),
    ("Hackaday 3D", "https://hackaday.com/tag/3d-printing/feed/", "3d"),
    ("Hackaday Repair", "https://hackaday.com/tag/repair/feed/", "3d"),
    ("Hackaday Retro", "https://hackaday.com/tag/retrocomputing/feed/", "3d"),
    ("Prusa Blog", "https://blog.prusa3d.com/feed/", "3d"),
    ("3Dnatives", "https://www.3dnatives.com/en/feed/", "3d"),
    ("CNC Kitchen", "https://www.cnckitchen.com/blog?format=rss", "3d"),
    ("Bambu Lab Blog", "https://blog.bambulab.com/feed/", "3d"),
    ("Motor1", "https://www.motor1.com/rss/news/all/", "auto"),
    ("Car and Driver", "https://www.caranddriver.com/rss/all.xml/", "auto"),
    ("The Drive", "https://www.thedrive.com/feed", "auto"),
    ("Road & Track", "https://www.roadandtrack.com/rss/all.xml/", "auto"),
    ("InsideEVs", "https://insideevs.com/rss/news/all/", "auto"),
    ("Electrek", "https://electrek.co/feed/", "auto"),
    ("NASA", "https://www.nasa.gov/rss/dyn/breaking_news.rss", "science"),
    ("Space.com", "https://www.space.com/feeds/all", "science"),
    ("Phys.org", "https://phys.org/rss-feed/", "science"),
    ("New Atlas", "https://newatlas.com/index.rss", "science"),
    ("ScienceDaily", "https://www.sciencedaily.com/rss/top/science.xml", "science"),
    ("Universe Today", "https://www.universetoday.com/feed/", "science"),
    ("ScienceAlert", "https://www.sciencealert.com/feed", "science"),
    ("Live Science", "https://www.livescience.com/feeds/all", "science"),
    ("The Onion", "https://www.theonion.com/rss", "humor"),
]

CATEGORIES = {
    "tech": "Железо",
    "games": "Игры",
    "3d": "3D и DIY",
    "auto": "Авто",
    "science": "Наука",
    "humor": "Юмор",
}

LOCK = threading.Lock()
REFRESH_LOCK = threading.Lock()
STATE = {"articles": [], "updated": 0, "feeds": {}, "refreshing": False}


# ---------------------------------------------------------------- feed parsing

def _local(tag):
    return tag.rsplit("}", 1)[-1].lower()


def _text(el):
    return " ".join("".join(el.itertext()).split())


def _strip_html(value):
    value = re.sub(r"<[^>]+>", " ", value or "")
    value = html_lib.unescape(value)
    return re.sub(r"\s+", " ", value).strip()


def _image_block_worthy(attr, src):
    low = (src or "").lower()
    alt = " ".join([attr.get("alt", ""), attr.get("title", ""),
                    attr.get("aria-label", ""), attr.get("class", ""),
                    attr.get("id", ""), attr.get("role", "")]).lower()
    # UI chrome, share/comment buttons, icons, logos, avatars, ads, tracking.
    junk = ("spacer", "1x1", "pixel", "blank.gif", "blank.png", "tracking",
            "transparent", "shim", "ad-", "-ad-", "advert", "banner", "sponsor",
            "promo", "cta", "button", "btn-", "icon", "icons", "icon-",
            "sprite", "social", "share", "sharing", "comment", "comments",
            "reply", "respond", "avatar", "gravatar", "profile", "author",
            "user", "logo", "branding", "favicon", "apple-touch", "app-store",
            "appstore", "google-play", "googleplay", "google-plus", "googleplus",
            "googlelogo", "gstatic", "/gstatic/", "facebook", "twitter", "x-logo",
            "linkedin", "pinterest", "reddit", "whatsapp", "telegram", "tiktok",
            "youtube-icon", "rss", "feed", "search", "menu", "hamburger",
            "close", "arrow", "chevron", "download", "external", "new-window",
            "print", "email", "mailto", "bookmark", "star", "rating", "emoji",
            "emoticon", "smiley", "flag", "rosette", "award", "spinner", "loading")
    hay = low + " " + alt
    if any(token in hay for token in junk):
        return False
    if attr.get("role", "").lower() == "presentation" or attr.get("aria-hidden", "").lower() == "true":
        return False

    def _px(value):
        match = re.match(r"\s*(\d+)", str(value or ""))
        return int(match.group(1)) if match else 0

    width = _px(attr.get("width") or attr.get("data-width") or attr.get("data-original-width"))
    height = _px(attr.get("height") or attr.get("data-height") or attr.get("data-original-height"))
    if width and width < 48:
        return False
    if height and height < 48:
        return False
    if width and height and width <= 2 and height <= 2:
        return False
    return True


def _abs_url(value, base=""):
    value = html_lib.unescape((value or "").strip())
    if not value:
        return ""
    if value.startswith("//"):
        return "https:" + value
    if value.startswith(("http://", "https://")):
        return value
    if value.startswith("/") and base:
        return urllib.parse.urljoin(base, value)
    return ""


def _first_image(markup, base=""):
    if not markup:
        return ""
    match = re.search(r"<img[^>]+src=[\"']([^\"']+)", markup, re.I)
    return _abs_url(match.group(1), base) if match else ""


def _parse_date(value):
    if not value:
        return None
    value = value.strip()
    try:
        dt = parsedate_to_datetime(value)
    except Exception:
        try:
            dt = datetime.fromisoformat(value.replace("Z", "+00:00"))
        except Exception:
            return None
    if dt.tzinfo is None:
        dt = dt.replace(tzinfo=timezone.utc)
    return dt.astimezone(timezone.utc)


def parse_feed(source, category, raw):
    text = decode(raw)
    try:
        root = ET.fromstring(text)
    except ET.ParseError:
        root = ET.fromstring(repair_xml(text))
    items = []
    for el in root.iter():
        if _local(el.tag) not in ("item", "entry"):
            continue
        title = link = summary = summary_html = image = date_raw = body_html = ""
        for ch in el:
            name = _local(ch.tag)
            url = ch.get("url")
            if url and name in ("content", "thumbnail", "enclosure"):
                kind = (ch.get("type") or "").lower()
                if not image and (kind.startswith("image") or re.search(
                        r"\.(jpe?g|png|webp|gif|avif)(\?|$)", url, re.I)):
                    image = url
                continue
            if name == "title" and not title:
                title = _text(ch)
            elif name == "link":
                href = (ch.get("href") or ch.text or "").strip()
                rel = ch.get("rel")
                if href and (rel in (None, "", "alternate") or not link):
                    link = href
            elif name in ("description", "summary"):
                if not summary:
                    summary_html = ch.text or ""
                    summary = _text(ch)
            elif name in ("content", "encoded"):
                value = html_lib.unescape(ch.text or "")
                if len(value) > len(body_html):
                    body_html = value
            elif name in ("pubdate", "published", "updated", "date") and not date_raw:
                date_raw = _text(ch)

        if not title or not link:
            continue
        if not summary and body_html:
            summary = _strip_html(body_html)[:420]
            summary_html = body_html
        if not image:
            image = _first_image(summary_html, link)
        if not image:
            image = _first_image(body_html, link)

        published = _parse_date(date_raw)
        ts = published.timestamp() if published else time.time()
        plain = _strip_html(summary)[:420]
        article_id = hashlib.sha1(link.encode("utf-8")).hexdigest()[:16]

        items.append({
            "id": article_id,
            "title": _strip_html(title)[:220],
            "link": link,
            "source": source,
            "category": category,
            "category_name": CATEGORIES.get(category, category),
            "published": datetime.fromtimestamp(ts, tz=timezone.utc).isoformat(),
            "ts": ts,
            "summary": plain,
            "image": _abs_url(image, link),
            "body_html": body_html[:24000] if len(body_html) > 600 else "",
        })
    items.sort(key=lambda x: x["ts"], reverse=True)
    return items[:12]


def fetch_bytes(url, timeout=20):
    request = urllib.request.Request(url, headers={
        "User-Agent": UA,
        "Accept": "application/rss+xml, application/atom+xml, application/xml, "
                  "text/xml, text/html;q=0.8, */*;q=0.5",
        "Accept-Language": "en-US,en;q=0.9",
    })
    # Some publishers (Ars Technica, Wired) never close the response and keep
    # trickling bytes. Read whatever arrives, stop on silence, and let the
    # parser repair the truncated XML instead of failing the whole feed.
    response = urllib.request.urlopen(request, timeout=min(9, timeout))
    chunks, total = [], 0
    deadline = time.time() + timeout
    try:
        while total < 4_000_000:
            if time.time() > deadline:
                break
            try:
                chunk = response.read1(65536)
            except (TimeoutError, socket.timeout):
                break
            if not chunk:
                break
            chunks.append(chunk)
            total += len(chunk)
        return b"".join(chunks), response.headers.get("Content-Type", "")
    finally:
        try:
            response.close()
        except Exception:
            pass


def repair_xml(text):
    stripped = text.strip()
    boundaries = [m.end() for m in re.finditer(r"</(?:item|entry)>", stripped)]
    if not boundaries:
        return stripped
    match = re.search(r"<([A-Za-z][\w.-]*(?::[A-Za-z][\w.-]*)?)[\s>]", stripped[:3000])
    root = match.group(1) if match else "rss"
    if root == "rss":
        closer = "</channel></rss>"
    elif root == "feed":
        closer = "</feed>"
    else:
        closer = "</%s>" % root
    for pos in reversed(boundaries[-30:]):
        candidate = stripped[:pos] + closer
        try:
            ET.fromstring(candidate)
            return candidate
        except ET.ParseError:
            continue
    return stripped


def decode(raw, content_type=""):
    match = re.search(r"charset=([\w-]+)", content_type or "", re.I)
    charset = match.group(1) if match else None
    if not charset:
        match = re.search(rb"<meta[^>]+charset=[\"']?([\w-]+)", raw[:4096], re.I)
        if match:
            charset = match.group(1).decode("ascii", "ignore")
    for encoding in (charset, "utf-8", "windows-1251", "latin-1"):
        if not encoding:
            continue
        try:
            return raw.decode(encoding)
        except Exception:
            continue
    return raw.decode("utf-8", "replace")


# ---------------------------------------------------------------- full article

class Blocks(HTMLParser):
    SKIP = {"script", "style", "nav", "header", "footer", "aside", "form",
            "noscript", "svg", "iframe", "button", "select"}
    BLOCK = {"p", "h2", "h3", "blockquote", "li"}
    BAD = re.compile(
        r"(cookie|subscribe|sign up|newsletter|advertisement|all rights reserved|"
        r"privacy policy|terms of service|enable javascript|share this|follow us|"
        r"read more|related articles|you may also like|member rewards|"
        r"purchase through links|we may earn a commission|may earn us a commission|"
        r"affiliate links|earn badges|get started with free access|learn more|"
        r"unlock and manage|create a free account|sign in to continue|"
        r"download the app|available on the app store|join our|"
        r"the post .{0,120} appeared first on|appeared first on)", re.I)

    def __init__(self, base=""):
        super().__init__(convert_charrefs=True)
        self.skip = 0
        self.tag = None
        self.buf = []
        self.blocks = []
        self.seen = set()
        self.base = base

    def handle_starttag(self, tag, attrs):
        tag = tag.lower()
        if tag == "img" and self.skip == 0:
            attr = {k.lower(): (v or "") for k, v in attrs}
            raw = (attr.get("src") or attr.get("data-src") or attr.get("data-lazy-src")
                   or attr.get("data-original") or attr.get("data-srcset") or attr.get("srcset")
                   or attr.get("data-image") or attr.get("data-lazy") or "")
            if "," in raw and raw.strip().split(",")[0].strip():
                raw = raw.strip().split(",")[0].strip().split()[0]
            elif raw.strip().endswith("]") and " " in raw.strip():
                raw = raw.strip().split()[0]
            src = _abs_url(html_lib.unescape(raw.strip()), self.base)
            if src and _image_block_worthy(attr, src) and not re.search(
                    r"(spacer|1x1|pixel|blank\.gif|spacer\.gif|tracking)", src, re.I):
                key = src.lower()
                if key not in self.seen:
                    self.seen.add(key)
                    self.blocks.append({
                        "t": "img", "text": "", "src": src,
                        "alt": (attr.get("alt") or attr.get("title") or "").strip()[:240],
                        "caption": (attr.get("data-caption") or attr.get("data-title") or attr.get("title") or "").strip()[:240],
                    })
            return
        if tag in self.SKIP:
            self.skip += 1
            return
        if tag == "br" and self.tag:
            self.buf.append(" ")
            return
        if tag in self.BLOCK and self.skip == 0:
            self.flush()
            self.tag = tag
            self.buf = []

    def handle_startendtag(self, tag, attrs):
        tag = tag.lower()
        if tag == "img":
            self.handle_starttag("img", attrs)
            return
        if tag == "br" and self.tag:
            self.buf.append(" ")

    def handle_endtag(self, tag):
        tag = tag.lower()
        if tag in self.SKIP:
            if self.skip:
                self.skip -= 1
            return
        if tag in self.BLOCK and self.skip == 0 and self.tag == tag:
            self.flush()
            self.tag = None

    def handle_data(self, data):
        if self.tag and self.skip == 0:
            self.buf.append(data)

    def flush(self):
        if not self.tag:
            return
        text = re.sub(r"\s+", " ", " ".join(self.buf)).strip()
        self.buf = []
        if not text:
            return
        if self.tag in ("h2", "h3"):
            if not 8 <= len(text) <= 140 or text in self.seen:
                return
            self.seen.add(text)
            self.blocks.append({"t": "h", "text": text})
        else:
            if len(text) < 55 or self.BAD.search(text) or text in self.seen:
                return
            self.seen.add(text)
            self.blocks.append({"t": "p", "text": text})


def extract_blocks(page_html, base=""):
    parser = Blocks(base)
    try:
        parser.feed(page_html)
    except Exception:
        pass
    blocks = parser.blocks
    paragraphs = [b for b in blocks if b["t"] == "p"]
    images = [b for b in blocks if b["t"] == "img"]
    if not paragraphs and not images:
        return []
    if paragraphs and len(paragraphs) < 2 and sum(len(b["text"]) for b in paragraphs) < 400:
        if not images:
            return []
    total = 0
    result = []
    for block in blocks:
        total += len(block.get("text", ""))
        if total > 16000:
            break
        result.append(block)
    return result


def clean_blocks(blocks, title):
    """Drop a leading navigation strip that just repeats the headline."""
    def normalize(value):
        return re.sub(r"\W+", " ", value.lower()).strip()

    title_key = normalize(title)
    junk = re.compile(
        r"^(categories\s+computers|our readers' most-wanted|"
        r"michael larabel is the principal author|news,\s*deals,\s*reviews)", re.I)
    def is_img(block):
        return block.get("t") == "img" and bool(block.get("src"))

    result = [b for b in blocks
              if (is_img(b) or b.get("text", "").strip())
              and (is_img(b) or normalize(b["text"]) != title_key)
              and not junk.search(b.get("text", "").strip())]
    real = [b for b in result if b["t"] == "p"]
    images = [b for b in result if b["t"] == "img"]
    if not real and not images:
        return []
    if not images and len(real) < 2 and sum(len(b["text"]) for b in real) < 400:
        return []
    sentence = re.compile(r"[.!?]")
    while len(result) > 2:
        first = result[0]
        text = first["text"]
        key = normalize(text)
        looks_like_nav = bool(title_key and title_key in key)
        # Menus, breadcrumbs and tag strips are leading paragraphs with no
        # sentence punctuation at all ("News, deals, reviews...").
        no_sentence = first["t"] == "p" and len(text) < 300 and not sentence.search(text)
        if (looks_like_nav or no_sentence) and text.count(".") < 2:
            result.pop(0)
        else:
            break
    return result


def page_image(page_html):
    patterns = [
        r"<meta[^>]+property=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)",
        r"<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+property=[\"']og:image",
        r"<meta[^>]+name=[\"']twitter:image[\"'][^>]+content=[\"']([^\"']+)",
    ]
    for pattern in patterns:
        match = re.search(pattern, page_html, re.I)
        if match:
            return html_lib.unescape(match.group(1))
    return ""


# ---------------------------------------------------------------- refresh

def refresh():
    if not REFRESH_LOCK.acquire(blocking=False):
        return False
    with LOCK:
        STATE["refreshing"] = True
    all_items = []
    status = {}

    def one(feed):
        source, url, category = feed
        started = time.time()
        try:
            raw, _ = fetch_bytes(url, timeout=20)
            items = parse_feed(source, category, raw)
            return source, {"ok": True, "count": len(items),
                            "ms": int((time.time() - started) * 1000)}, items
        except Exception as exc:
            return source, {"ok": False, "ms": int((time.time() - started) * 1000),
                            "error": "%s: %s" % (type(exc).__name__, str(exc)[:160])}, []

    try:
        with concurrent.futures.ThreadPoolExecutor(max_workers=10) as pool:
            for source, feed_status, items in pool.map(one, FEEDS):
                status[source] = feed_status
                all_items.extend(items)

        all_items.sort(key=lambda x: x["ts"], reverse=True)
        seen_ids, seen_titles, unique = set(), set(), []
        for item in all_items:
            if item["id"] in seen_ids:
                continue
            key = re.sub(r"\W+", "", item["title"].lower())[:70]
            if key and key in seen_titles:
                continue
            seen_ids.add(item["id"])
            if key:
                seen_titles.add(key)
            body = item.pop("body_html", "")
            if body:
                try:
                    with open(os.path.join(FEED_BODIES, item["id"] + ".html"),
                              "w", encoding="utf-8") as handle:
                        handle.write(body)
                except Exception:
                    pass
            unique.append(item)
            if len(unique) >= 420:
                break

        with LOCK:
            STATE["articles"] = unique
            STATE["updated"] = int(time.time())
            STATE["feeds"] = status
    finally:
        with LOCK:
            STATE["refreshing"] = False
        REFRESH_LOCK.release()
    save_cache()
    return True


def load_cache():
    try:
        with open(ARTICLES_JSON, "r", encoding="utf-8") as handle:
            obj = json.load(handle)
        with LOCK:
            STATE["articles"] = obj.get("articles", [])
            STATE["updated"] = obj.get("updated", 0)
            STATE["feeds"] = obj.get("feeds", {})
    except Exception:
        pass


def save_cache():
    try:
        with LOCK:
            payload = {"updated": STATE["updated"],
                       "articles": STATE["articles"],
                       "feeds": STATE["feeds"]}
        tmp = ARTICLES_JSON + ".tmp"
        with open(tmp, "w", encoding="utf-8") as handle:
            json.dump(payload, handle, ensure_ascii=False)
        os.replace(tmp, ARTICLES_JSON)
    except Exception:
        pass


def background():
    while True:
        try:
            with LOCK:
                stale = time.time() - STATE["updated"] > REFRESH_SECONDS
                empty = not STATE["articles"]
            if stale or empty:
                refresh()
        except Exception:
            pass
        time.sleep(60)


# ---------------------------------------------------------------- translate

POS_RU = {
    "noun": "сущ.", "verb": "глаг.", "adjective": "прил.", "adverb": "нареч.",
    "pronoun": "мест.", "preposition": "предлог", "conjunction": "союз",
    "interjection": "межд.", "numeral": "числ.", "article": "артикль",
    "particle": "частица", "phrase": "фраза",
}


def trans_conn():
    conn = sqlite3.connect(TRANS_DB, timeout=10)
    conn.execute("CREATE TABLE IF NOT EXISTS trans (k TEXT PRIMARY KEY, v TEXT, ts INTEGER)")
    return conn


def cache_get(key):
    try:
        conn = trans_conn()
        row = conn.execute("SELECT v FROM trans WHERE k = ?", (key,)).fetchone()
        conn.close()
        if row:
            return json.loads(row[0])
    except Exception:
        pass
    return None


def cache_put(key, value):
    try:
        conn = trans_conn()
        conn.execute("INSERT OR REPLACE INTO trans (k, v, ts) VALUES (?, ?, ?)",
                     (key, json.dumps(value, ensure_ascii=False), int(time.time())))
        conn.commit()
        conn.close()
    except Exception:
        pass


def gtx(text, dictionary=False):
    params = [("client", "gtx"), ("sl", "en"), ("tl", "ru"), ("dt", "t")]
    if dictionary:
        params.append(("dt", "bd"))
    params.append(("q", text))
    url = ("https://translate.googleapis.com/translate_a/single?"
           + urllib.parse.urlencode(params))
    request = urllib.request.Request(url, headers={"User-Agent": UA, "Accept": "*/*"})
    with urllib.request.urlopen(request, timeout=15) as response:
        return json.loads(response.read().decode("utf-8", "replace"))


def translate(text, mode="word"):
    text = (text or "").strip()[:600]
    if not text:
        return {"q": "", "translation": "", "mode": mode, "pos": "", "alts": []}

    key = ("w:" if mode == "word" else "s:") + hashlib.sha1(
        (mode + "|" + text.lower()).encode("utf-8")).hexdigest()
    cached = cache_get(key)
    if cached is not None:
        cached = dict(cached)
        cached["cached"] = True
        return cached

    result = {"q": text, "translation": "", "mode": mode, "pos": "", "alts": []}
    try:
        data = gtx(text, dictionary=(mode == "word"))
        segments = data[0] or []
        result["translation"] = "".join((seg[0] or "") for seg in segments).strip()
        if mode == "word" and len(data) > 1 and isinstance(data[1], list):
            alts = []
            for entry in data[1]:
                if not isinstance(entry, list) or len(entry) < 2:
                    continue
                if not isinstance(entry[1], list):
                    continue
                pos = str(entry[0] or "").lower()
                if not result["pos"]:
                    result["pos"] = POS_RU.get(pos, pos)
                for term in entry[1][:8]:
                    term = str(term).strip()
                    if term and term.lower() != result["translation"].lower() and term not in alts:
                        alts.append(term)
            result["alts"] = alts[:10]
    except Exception as exc:
        result["error"] = "%s: %s" % (type(exc).__name__, str(exc)[:120])
        return result

    if result["translation"]:
        cache_put(key, result)
    return result


def translate_lines(lines, limit=240):
    lines = [line.replace("\n", " ").strip()[:limit] for line in lines]
    if not lines:
        return []
    text = "\n".join(lines)
    if len(text) > 4500:
        return [translate(line, "sentence").get("translation", "") for line in lines]
    try:
        data = gtx(text)
        segments = data[0] or []
        source = "".join((seg[1] or "") for seg in segments)
        target = "".join((seg[0] or "") for seg in segments)
        if source.count("\n") == text.count("\n") and target.count("\n") == text.count("\n"):
            out = [item.strip() for item in target.split("\n")]
            if len(out) == len(lines):
                return out
    except Exception:
        pass
    return [translate(line, "sentence").get("translation", "") for line in lines]


RU_STOP = set("""
на в с и к по для от до из у о об за под над при без через что это как не
а но или же бы ли то так там тут уже еще ещё его ее её их мы вы они он она оно
является был была было были будет будут может могут можно нужно надо
этот эта эти тот та те свой своя свое свои весь вся все такой такая такое такие
""".split())

EN_STOP = set("""
a an the and or of to in on at for with from by as but not no so if then than
is are was were be been being it this that these those i we you they he she
his her its their our my your me us them him has have had do does did will
would can could should may might must there here very just also only
""".split())


def _ru_tokens(text):
    return re.findall(r"[\w\u2019'-]+|[^\s\w]", text.lower())


def _common_prefix(a, b):
    size = 0
    for left, right in zip(a.lower(), b.lower()):
        if left != right:
            break
        size += 1
    return size


def _best_by_variants(words, variants):
    best, best_score = "", 0
    for token in words:
        clean = token.strip(".,;:!?()«»\"'—–")
        if len(clean) < 2 or clean.lower() in RU_STOP:
            continue
        for variant in variants:
            variant = variant.strip()
            if len(variant) < 2:
                continue
            score = _common_prefix(clean, variant)
            need = min(4, max(2, min(len(clean), len(variant)) - 1))
            if score >= need and score > best_score:
                best, best_score = clean, score
    return best


def _window(sentence, word, span):
    matches = list(re.finditer(r"[A-Za-z][A-Za-z0-9'\u2019\-]*", sentence))
    target = word.lower().strip("'\u2019")
    index = None
    for position, match in enumerate(matches):
        if match.group(0).lower().strip("'\u2019") == target:
            index = position
            break
    if index is None:
        for position, match in enumerate(matches):
            fresh = match.group(0).lower()
            if fresh.startswith(target) or target.startswith(fresh):
                index = position
                break
    if index is None:
        return None
    start, end = matches[index].span()
    low = max(0, index - span)
    high = min(len(matches) - 1, index + span)
    win_start, win_end = matches[low].start(), matches[high].end()
    window = sentence[win_start:win_end]
    removed = re.sub(r"\s+", " ",
                     sentence[win_start:start] + " " + sentence[end:win_end]).strip(" ,;")
    if len(removed.split()) < 2:
        return None
    relative = (start - win_start) / max(1, win_end - win_start)
    return window, removed, relative


def _mark_word(sentence, word):
    pattern = re.compile(
        r"(?<![A-Za-z0-9])(" + re.escape(word) + r")(?![A-Za-z0-9])", re.I)
    if not pattern.search(sentence):
        return ""
    return pattern.sub(lambda match: "{" + match.group(1) + "}", sentence, count=1)


def _braced_gloss(marked_ru, variants):
    found = re.search(r"\{([^{}]*)\}", marked_ru or "")
    if not found:
        return ""
    inside = found.group(1).strip()
    if not inside or not re.search(r"[А-Яа-яЁё]", inside):
        return ""
    words = re.findall(r"[А-Яа-яЁёA-Za-z0-9'\u2019\-]+", inside)
    pick = _best_by_variants(words, variants)
    if pick:
        return pick
    for token in words:
        clean = token.strip(".,;:!?()«»\"'—–")
        if len(clean) > 1 and clean.lower() not in RU_STOP:
            return clean
    return ""


def _diff_gloss(full, empty, relative, variants):
    a = _ru_tokens(empty)
    b = _ru_tokens(full)
    matcher = difflib.SequenceMatcher(None, a, b, autojunk=False)
    chunks = []
    for tag, i1, i2, j1, j2 in matcher.get_opcodes():
        if tag != "insert":
            continue
        words = [t for t in b[j1:j2] if re.search(r"[А-Яа-яЁёA-Za-z]", t)]
        if not words:
            continue
        start = j1 / max(1, len(b))
        end = j2 / max(1, len(b))
        if relative < start:
            distance = start - relative
        elif relative > end:
            distance = relative - end
        else:
            distance = 0.0
        chunks.append((distance, words))
    chunks.sort(key=lambda item: round(item[0], 2))
    for _, words in chunks:
        pick = _best_by_variants(words, variants)
        if pick:
            return pick
    for _, words in chunks:
        for token in words:
            clean = token.strip(".,;:!?()«»\"'—–")
            if len(clean) > 1 and clean.lower() not in RU_STOP:
                return clean
    return ""


def _align_to_sentence(candidate, window_ru, sentence_ru):
    """Move a word found in the window translation onto the full translation.

    The window and the full sentence are translated separately, so Google may
    pick a synonym for the same English word. Aligning the two Russian texts
    lets the sheet show the exact word the reader sees in the sentence below.
    """
    if not candidate or not window_ru or not sentence_ru:
        return candidate
    a = _ru_tokens(window_ru)
    b = _ru_tokens(sentence_ru)
    target = None
    for index, token in enumerate(a):
        if token.strip(".,;:!?()«»\"'—–") == candidate:
            target = index
            break
    if target is None:
        return candidate
    matcher = difflib.SequenceMatcher(None, a, b, autojunk=False)
    for tag, i1, i2, j1, j2 in matcher.get_opcodes():
        if not (i1 <= target < i2):
            continue
        if tag == "equal":
            return candidate
        for token in b[j1:j2]:
            clean = token.strip(".,;:!?()«»\"'—–")
            if len(clean) > 1 and clean.lower() not in RU_STOP:
                return clean
        return candidate
    return candidate


def context_gloss(word, sentence, variants):
    """Pick the translation of ``word`` as it is used in ``sentence``.

    The word inside a short window is wrapped in braces and translated: Google
    usually keeps the braces around the translated word, which gives its exact
    contextual form. If the word is absorbed by the sentence and the braces
    disappear, a window translation with and without the word is compared and
    only newly inserted fragments are trusted. The result is then aligned with
    the full sentence translation so the sheet and the sentence agree.
    """
    word = (word or "").strip()
    sentence = (sentence or "").strip()[:600]
    if not word or len(sentence) < 8:
        return "", ""
    if len(word) < 2 or word.lower() in EN_STOP:
        return "", ""
    key = "c:" + hashlib.sha1(
        (word.lower() + "|" + sentence.lower()).encode("utf-8")).hexdigest()
    cached = cache_get(key)
    if cached is not None:
        return cached.get("gloss", ""), cached.get("sentence", "")

    gloss, sentence_ru = "", ""
    try:
        boxed = _window(sentence, word, 9)
        entries = [("sentence", sentence)]
        if boxed:
            window, removed, relative = boxed
            marked = _mark_word(window, word)
            if marked:
                entries.append(("marked", marked))
            entries.append(("window", window))
            entries.append(("removed", removed))
        parts = translate_lines([text for _, text in entries], limit=600)
        if len(parts) == len(entries):
            data = {name: part for (name, _), part in zip(entries, parts)}
            sentence_ru = data.get("sentence", "")
            candidate, source_ru = "", ""
            if data.get("marked"):
                candidate = _braced_gloss(data["marked"], variants)
                source_ru = data["marked"]
            if not candidate and data.get("window"):
                candidate = _diff_gloss(data["window"], data.get("removed", ""),
                                        boxed[2], variants)
                source_ru = data["window"]
            if candidate:
                gloss = _align_to_sentence(candidate, source_ru, sentence_ru)
        if not sentence_ru:
            sentence_ru = translate(sentence, "sentence").get("translation", "")
    except Exception:
        gloss, sentence_ru = "", sentence_ru

    if sentence_ru or gloss:
        cache_put(key, {"gloss": gloss, "sentence": sentence_ru})
    return gloss, sentence_ru


def hook_map(ids):
    with LOCK:
        by_id = {a["id"]: a for a in STATE["articles"] if a["id"] in ids}
    result = {}
    misses = []
    for article_id in ids:
        article = by_id.get(article_id)
        if not article:
            continue
        title = article["title"]
        key = "h:" + hashlib.sha1(title.encode("utf-8")).hexdigest()
        cached = cache_get(key)
        if cached and cached.get("translation"):
            result[article_id] = cached["translation"]
        else:
            misses.append((article_id, title, key))

    for start in range(0, len(misses), 18):
        chunk = misses[start:start + 18]
        lines = translate_lines([title for _, title, _ in chunk])
        for (article_id, title, key), ru in zip(chunk, lines):
            if ru:
                cache_put(key, {"translation": ru, "title": title})
            result[article_id] = ru
    return result




# ---------------------------------------------------------------- video

VIDEO_TOPICS = {
    "all": "technology hardware PC 3D printing DIY games automotive science English",
    "tech": "technology hardware PC build computer repair English",
    "games": "games PC game reviews gameplay English",
    "3d": "3D printing DIY maker repair CAD English",
    "auto": "cars automotive motorsport repair English",
    "science": "science space explained English",
    "humor": "funny English technology videos",
}


def _video_id(url):
    value = (url or "").strip()
    match = re.search(r"(?:v=|youtu\.be/|embed/|shorts/)([A-Za-z0-9_-]{11})", value)
    if match:
        return match.group(1)
    return value if re.fullmatch(r"[A-Za-z0-9_-]{11}", value) else ""


def _video_item(video_id, title, source, url, thumbnail="", description="",
                published="", language="en", channel_id="", channel="", provider=""):
    return {
        "id": video_id,
        "videoId": video_id,
        "title": title or "YouTube video",
        "source": source or channel or "YouTube",
        "channel": channel or source or "YouTube",
        "channelId": channel_id,
        "url": url or ("https://www.youtube.com/watch?v=" + video_id if video_id else ""),
        "embedUrl": "https://www.youtube-nocookie.com/embed/" + video_id if video_id else "",
        "thumbnail": thumbnail or ("https://i.ytimg.com/vi/" + video_id + "/hqdefault.jpg" if video_id else ""),
        "description": _strip_html(description or "")[:1800],
        "published": published or "",
        "language": (language or "en").lower()[:5],
        "provider": provider or "youtube",
    }


def _video_english(item):
    lang = (item.get("language") or "en").lower()
    return lang.startswith("en") or lang in ("", "und")


def _video_query(topic):
    key = (topic or "all").lower()
    return VIDEO_TOPICS.get(key, VIDEO_TOPICS["all"]) + " English"


def youtube_api_search(topic, favorites, api_key):
    if not api_key:
        return []
    params = {
        "part": "snippet", "type": "video", "maxResults": "18",
        "q": _video_query(topic), "relevanceLanguage": "en", "regionCode": "US",
        "safeSearch": "none", "videoEmbeddable": "true", "videoSyndicated": "true",
        "key": api_key,
    }
    url = "https://www.googleapis.com/youtube/v3/search?" + urllib.parse.urlencode(params)
    request = urllib.request.Request(url, headers={"User-Agent": UA, "Accept": "application/json"})
    with urllib.request.urlopen(request, timeout=18) as response:
        data = json.loads(response.read().decode("utf-8", "replace"))
    ids = []
    meta = {}
    for entry in data.get("items", []):
        video_id = (entry.get("id") or {}).get("videoId") or ""
        snippet = entry.get("snippet") or {}
        if not video_id:
            continue
        ids.append(video_id)
        meta[video_id] = snippet
    thumbs = {}
    if ids:
        vurl = "https://www.googleapis.com/youtube/v3/videos?" + urllib.parse.urlencode({
            "part": "contentDetails,statistics,snippet", "id": ",".join(ids[:50]), "key": api_key,
        })
        try:
            vrequest = urllib.request.Request(vurl, headers={"User-Agent": UA, "Accept": "application/json"})
            with urllib.request.urlopen(vrequest, timeout=18) as response:
                vdata = json.loads(response.read().decode("utf-8", "replace"))
            for entry in vdata.get("items", []):
                thumbs[entry.get("id")] = entry
        except Exception:
            pass
    results = []
    for video_id in ids:
        snippet = dict(meta.get(video_id) or {})
        extra = thumbs.get(video_id) or {}
        merged = {**snippet, **(extra.get("snippet") or {})}
        lang = merged.get("defaultAudioLanguage") or merged.get("defaultLanguage") or "en"
        if lang and not lang.lower().startswith("en"):
            continue
        channel_id = merged.get("channelId", "")
        channel = merged.get("channelTitle", "YouTube")
        item = _video_item(
            video_id, merged.get("title", ""), channel,
            "https://www.youtube.com/watch?v=" + video_id,
            ((merged.get("thumbnails") or {}).get("high") or {}).get("url")
            or ((merged.get("thumbnails") or {}).get("medium") or {}).get("url", ""),
            merged.get("description", ""), merged.get("publishedAt", ""),
            lang, channel_id, channel, "youtube-api")
        item["stats"] = extra.get("statistics") or {}
        item["contentDetails"] = extra.get("contentDetails") or {}
        results.append(item)
    fav_set = {str(x).lower() for x in (favorites or [])}
    results.sort(key=lambda x: (
        0 if (x["channelId"].lower() in fav_set or x["channel"].lower() in fav_set) else 1,
        x.get("published", "")))
    return results


def youtube_rss_search(channels):
    results = []
    for channel in channels or []:
        if not re.fullmatch(r"UC[A-Za-z0-9_-]{22}", channel or ""):
            continue
        url = "https://www.youtube.com/feeds/videos.xml?channel_id=" + urllib.parse.quote(channel)
        try:
            raw, _ = fetch_bytes(url, timeout=12)
            items = parse_feed("YouTube", "video", raw)
        except Exception:
            continue
        for item in items[:10]:
            video_id = _video_id(item.get("link", ""))
            if not video_id:
                continue
            results.append(_video_item(
                video_id, item.get("title", ""), item.get("source", "YouTube"),
                item.get("link", ""), item.get("image", ""), item.get("summary", ""),
                item.get("published", ""), "en", channel, "YouTube", "youtube-rss"))
    return results


def piped_search(topic):
    bases = ("https://pipedapi.kavin.rocks", "https://piped.adminforge.de", "https://pipedapi.leptons.xyz")
    query = _video_query(topic)
    for base in bases:
        try:
            url = base + "/search?" + urllib.parse.urlencode({"q": query, "filter": "videos"})
            request = urllib.request.Request(url, headers={"User-Agent": UA, "Accept": "application/json"})
            with urllib.request.urlopen(request, timeout=12) as response:
                data = json.loads(response.read().decode("utf-8", "replace"))
            items = data if isinstance(data, list) else data.get("items", [])
            results = []
            for entry in items[:18]:
                url2 = entry.get("url", "")
                video_id = _video_id(url2)
                if not video_id:
                    continue
                lang = (entry.get("language") or entry.get("lang") or "en")
                results.append(_video_item(
                    video_id, entry.get("title", ""), entry.get("uploaderName", "YouTube"),
                    "https://www.youtube.com/watch?v=" + video_id, entry.get("thumbnail", ""),
                    entry.get("shortDescription", "") or entry.get("description", ""),
                    "", lang, entry.get("uploaderUrl", ""), entry.get("uploaderName", "YouTube"), "piped"))
            if results:
                return results
        except Exception:
            continue
    return []


def video_feed(topic, favorites):
    favorites = [str(x).strip() for x in (favorites or []) if str(x).strip()]
    api_key = os.environ.get("YOUTUBE_API_KEY", "").strip()
    errors = []
    results = []
    try:
        results = youtube_api_search(topic, favorites, api_key)
    except Exception as exc:
        errors.append("youtube-api:%s" % type(exc).__name__)
    if not results:
        rss = youtube_rss_search(favorites + [
            "UC6107grRI4m0o2-emgoDnAA", "UCX6b17PVsYBQ0ip5gyeme-Q",
            "UCsXVk37bltHxD1rDPwtNM8Q", "UCBa659QWEk1AI4Tg--8yHjA",
            "UCXuqSBlHAE6Xw-yeJA0Tunw"])
        if topic != "all":
            results.extend(rss)
        else:
            results.extend(rss)
    if not results:
        results = piped_search(topic)
    results = [x for x in results if _video_english(x)]
    if topic != "all":
        tag = topic.lower()
        results.sort(key=lambda x: 0 if tag in (x.get("title", "") + " " + x.get("description", "")).lower() else 1)
    fav_set = {x.lower() for x in favorites}
    results.sort(key=lambda x: 0 if (x.get("channelId", "").lower() in fav_set or x.get("channel", "").lower() in fav_set) else 1)
    seen, unique = set(), []
    for item in results:
        if item["id"] in seen:
            continue
        seen.add(item["id"])
        unique.append(item)
    provider = unique[0]["provider"] if unique else ("youtube-api" if api_key else "none")
    return {"ok": bool(unique), "topic": topic, "videos": unique[:24], "provider": provider,
            "errors": errors, "needsKey": not bool(api_key),
            "hint": "YouTube Data API key via openchamber_secret (YOUTUBE_API_KEY) or working YouTube access; no ad blocking inside YouTube embed."}


def _strip_tags(text):
    return re.sub(r"<[^>]+>", "", html_lib.unescape(text or "")).strip()


def parse_subtitles(raw, ext="vtt"):
    text = raw.decode("utf-8", "replace") if isinstance(raw, bytes) else raw
    if "WEBVTT" in text[:200] or ext == "vtt":
        text = re.sub(r"(?m)^WEBVTT.*$", "", text)
    lines = []
    for block in re.split(r"\n\s*\n", text.replace("\r", "")):
        if "-->" not in block:
            continue
        parts = block.strip().splitlines()
        timing = next((p for p in parts if "-->" in p), "")
        payload = " ".join(p for p in parts if p and p != timing and not p.isdigit())
        payload = re.sub(r"<[^>]+>", "", payload)
        payload = re.sub(r"&[a-zA-Z]+;", " ", payload)
        payload = re.sub(r"\s+", " ", payload).strip()
        if not payload:
            continue
        start = timing.split("-->")[0].strip() if "-->" in timing else ""
        lines.append({"start": start, "text": payload})
    full = " ".join(x["text"] for x in lines)
    full = re.sub(r"\s+", " ", full).strip()
    return {"ok": bool(lines), "segments": lines[:1000], "full": full[:20000], "provider": "subtitles"}


def subtitles_for_video(video_id):
    video_id = _video_id(video_id)
    if not video_id:
        return {"ok": False, "segments": [], "full": "", "error": "no video id"}
    # Best effort. Real robust parsing needs yt-dlp on PATH + YouTube access.
    yt_dlp = shutil.which("yt-dlp")
    if yt_dlp:
        try:
            with tempfile.TemporaryDirectory(prefix="brief-subs-") as tmp:
                out = os.path.join(tmp, "%(id)s.%(ext)s")
                subprocess.run([
                    yt_dlp, "--no-update", "--skip-download", "--no-playlist",
                    "--write-subs", "--write-auto-subs", "--sub-langs", "en.*,en",
                    "--sub-format", "vtt", "-o", out,
                    "https://www.youtube.com/watch?v=" + video_id],
                    stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=45, check=False)
                for name in sorted(os.listdir(tmp)):
                    if name.endswith(".vtt"):
                        with open(os.path.join(tmp, name), "rb") as handle:
                            parsed = parse_subtitles(handle.read(), "vtt")
                        parsed["provider"] = "yt-dlp"
                        return parsed
        except Exception:
            pass
    for url in ("https://www.youtube.com/api/timedtext?v=" + urllib.parse.quote(video_id) + "&lang=en&fmt=vtt",
                "https://www.youtube.com/api/timedtext?v=" + urllib.parse.quote(video_id) + "&lang=en"):
        try:
            raw, _ = fetch_bytes(url, timeout=12)
            if raw.strip():
                return parse_subtitles(raw, "vtt")
        except Exception:
            pass
    return {"ok": False, "segments": [], "full": "", "error": "no subtitles; need yt-dlp + YouTube access",
            "provider": "none"}




# ---------------------------------------------------------------- accounts + favorites

def _users():
    conn = sqlite3.connect(USERS_DB, timeout=10)
    conn.execute("""CREATE TABLE IF NOT EXISTS users (
        id TEXT PRIMARY KEY, username TEXT UNIQUE NOT NULL,
        salt TEXT NOT NULL, hash TEXT NOT NULL, created INTEGER NOT NULL)""")
    conn.execute("""CREATE TABLE IF NOT EXISTS sessions (
        token TEXT PRIMARY KEY, user_id TEXT NOT NULL, expires INTEGER NOT NULL)""")
    conn.execute("""CREATE TABLE IF NOT EXISTS favorites (
        user_id TEXT NOT NULL, article_id TEXT NOT NULL, ts INTEGER NOT NULL,
        PRIMARY KEY (user_id, article_id))""")
    return conn


def _password_hash(password, salt):
    return hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), salt, 120000).hex()


def _username_ok(username):
    return bool(re.fullmatch(r"[A-Za-z0-9_.-]{3,32}", username or ""))


def _json_body(handler):
    try:
        length = int(handler.headers.get("Content-Length", "0") or "0")
    except Exception:
        length = 0
    raw = handler.rfile.read(max(0, min(length, 1_000_000))) if length > 0 else b"{}"
    try:
        return json.loads(raw.decode("utf-8", "replace") or "{}")
    except Exception:
        return {}


def _session_token(handler):
    auth = handler.headers.get("Authorization", "")
    if auth.lower().startswith("bearer "):
        return auth.split(" ", 1)[1].strip()
    try:
        cookie = SimpleCookie(handler.headers.get("Cookie", ""))
        return cookie["brief_session"].value if "brief_session" in cookie else ""
    except Exception:
        return ""


def _session_user(handler):
    token = _session_token(handler)
    if not token:
        return None
    try:
        conn = _users()
        row = conn.execute(
            "SELECT u.id, u.username FROM sessions s JOIN users u ON u.id=s.user_id "
            "WHERE s.token=? AND s.expires>?", (token, int(time.time()))).fetchone()
        conn.close()
        return {"id": row[0], "username": row[1]} if row else None
    except Exception:
        return None


def _set_session(conn, user_id):
    token = secrets.token_urlsafe(32)
    expires = int(time.time()) + SESSION_SECONDS
    conn.execute("INSERT OR REPLACE INTO sessions (token, user_id, expires) VALUES (?,?,?)",
                 (token, user_id, expires))
    cookie = ("brief_session=%s; Path=/; Max-Age=%d; HttpOnly; SameSite=Lax"
              % (token, SESSION_SECONDS))
    return token, cookie


def _register_account(handler, body):
    username = (body.get("username") or "").strip()
    password = body.get("password") or ""
    if not _username_ok(username):
        return handler.send_json({"ok": False, "error": "username: 3-32 A-Za-z0-9_.-"}, 400)
    if len(password) < 6:
        return handler.send_json({"ok": False, "error": "password min 6"}, 400)
    user_id = secrets.token_hex(16)
    salt = secrets.token_bytes(16)
    try:
        conn = _users()
        conn.execute("INSERT INTO users (id, username, salt, hash, created) VALUES (?,?,?,?,?)",
                     (user_id, username, salt.hex(), _password_hash(password, salt), int(time.time())))
        token, cookie = _set_session(conn, user_id)
        conn.commit()
        conn.close()
        return handler.send_json({"ok": True, "user": {"id": user_id, "username": username},
                                  "token": token}, extra_headers={"Set-Cookie": cookie})
    except sqlite3.IntegrityError:
        return handler.send_json({"ok": False, "error": "username taken"}, 409)
    except Exception as exc:
        return handler.send_json({"ok": False, "error": type(exc).__name__}, 500)


def _login_account(handler, body):
    username = (body.get("username") or "").strip()
    password = body.get("password") or ""
    try:
        conn = _users()
        row = conn.execute("SELECT id, salt, hash FROM users WHERE username=?", (username,)).fetchone()
        if not row or not hmac.compare_digest(row[2], _password_hash(password, bytes.fromhex(row[1]))):
            conn.close()
            return handler.send_json({"ok": False, "error": "bad login"}, 401)
        token, cookie = _set_session(conn, row[0])
        conn.commit()
        conn.close()
        return handler.send_json({"ok": True, "user": {"id": row[0], "username": username},
                                  "token": token}, extra_headers={"Set-Cookie": cookie})
    except Exception as exc:
        return handler.send_json({"ok": False, "error": type(exc).__name__}, 500)


def _logout_account(handler):
    token = _session_token(handler)
    try:
        conn = _users()
        if token:
            conn.execute("DELETE FROM sessions WHERE token=?", (token,))
            conn.commit()
        conn.close()
    except Exception:
        pass
    clear = "brief_session=; Path=/; Max-Age=0; HttpOnly; SameSite=Lax"
    return handler.send_json({"ok": True}, extra_headers={"Set-Cookie": clear})


# ---------------------------------------------------------------- http

CONTENT_TYPES = {
    ".html": "text/html; charset=utf-8",
    ".css": "text/css; charset=utf-8",
    ".js": "application/javascript; charset=utf-8",
    ".json": "application/json; charset=utf-8",
    ".svg": "image/svg+xml",
    ".png": "image/png",
    ".ico": "image/x-icon",
    ".webmanifest": "application/manifest+json",
    ".apk": "application/vnd.android.package-archive",
}

ANDROID_UPDATE_DIR = os.path.join(PUBLIC, "download")
ANDROID_UPDATE_META = os.path.join(ANDROID_UPDATE_DIR, "brief-update.json")


class Handler(BaseHTTPRequestHandler):
    server_version = "BRIEF/0.1"

    def log_message(self, fmt, *args):
        try:
            with open(os.path.join(DATA, "access.log"), "a", encoding="utf-8") as handle:
                handle.write("%s %s %s\n" % (
                    time.strftime("%Y-%m-%d %H:%M:%S"),
                    self.client_address[0], fmt % args))
        except Exception:
            pass

    def send_json(self, obj, code=200, extra_headers=None):
        body = json.dumps(obj, ensure_ascii=False).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("Access-Control-Allow-Origin", "*")
        if extra_headers:
            for name, value in extra_headers.items():
                self.send_header(name, value)
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        parsed = urllib.parse.urlparse(self.path)
        path = parsed.path
        query = urllib.parse.parse_qs(parsed.query)

        if path == "/api/articles":
            category = query.get("cat", ["all"])[0]
            with LOCK:
                articles = list(STATE["articles"])
                updated = STATE["updated"]
                refreshing = STATE["refreshing"]
            if category != "all":
                articles = [a for a in articles if a["category"] == category]
            self.send_json({"updated": updated, "refreshing": refreshing,
                            "count": len(articles), "articles": articles})
        elif path == "/api/article":
            self.article(query.get("id", [""])[0])
        elif path == "/api/translate":
            mode = query.get("mode", ["word"])[0]
            if mode not in ("word", "sentence"):
                mode = "word"
            source = query.get("q", [""])[0]
            result = translate(source, mode)
            if mode == "word":
                context = query.get("ctx", [""])[0]
                if context:
                    variants = [result.get("translation", "")]
                    variants.extend(result.get("alts") or [])
                    gloss, sentence_ru = context_gloss(source, context, variants)
                    result["context"] = gloss
                    if sentence_ru:
                        result["sentence"] = sentence_ru
                result["variants"] = list(dict.fromkeys(
                    [value for value in
                     [result.get("translation", "")] + (result.get("alts") or [])
                     if value]))
            self.send_json(result)
        elif path == "/api/videos":
            topic = query.get("topic", ["all"])[0].lower()
            if topic not in VIDEO_TOPICS:
                topic = "all"
            favs = [x for x in query.get("fav", [""])[0].split(",") if x]
            self.send_json(video_feed(topic, favs))
        elif path == "/api/subtitles":
            self.send_json(subtitles_for_video(query.get("id", [""])[0]))
        elif path == "/api/me":
            user = _session_user(self)
            self.send_json({"ok": True, "user": user})
        elif path == "/api/favorites":
            user = _session_user(self)
            ids = []
            if user:
                conn = _users()
                ids = [r[0] for r in conn.execute(
                    "SELECT article_id FROM favorites WHERE user_id=? ORDER BY ts DESC",
                    (user["id"],)).fetchall()]
                conn.close()
            self.send_json({"ok": True, "user": user, "article_ids": ids})
        elif path == "/api/hooks":
            ids = [item for item in query.get("ids", [""])[0].split(",") if item][:30]
            self.send_json({"hooks": hook_map(ids)})
        elif path == "/api/refresh":
            threading.Thread(target=refresh, daemon=True).start()
            self.send_json({"started": True})
        elif path == "/api/health":
            with LOCK:
                feeds = dict(STATE["feeds"])
                articles = len(STATE["articles"])
                updated = STATE["updated"]
                refreshing = STATE["refreshing"]
            self.send_json({"ok": True, "feeds": feeds, "articles": articles,
                            "updated": updated, "refreshing": refreshing,
                            "uptime": int(time.time())})
        elif path == "/api/update":
            self.android_update()
        elif path == "/favicon.ico":
            self.send_response(204)
            self.end_headers()
        elif path.startswith("/a/"):
            self.static("/index.html")
        else:
            self.static(path)

    def do_POST(self):
        parsed = urllib.parse.urlparse(self.path)
        path = parsed.path
        body = _json_body(self)

        if path == "/api/register":
            return _register_account(self, body)
        if path == "/api/login":
            return _login_account(self, body)
        if path == "/api/logout":
            return _logout_account(self)
        if path == "/api/favorite":
            user = _session_user(self)
            if not user:
                return self.send_json({"ok": False, "error": "login required"}, 401)
            article_id = (body.get("article_id") or body.get("id") or "").strip()
            if not article_id:
                return self.send_json({"ok": False, "error": "article_id required"}, 400)
            fav = bool(body.get("favorite", True))
            conn = _users()
            if fav:
                conn.execute("INSERT OR IGNORE INTO favorites (user_id, article_id, ts) VALUES (?,?,?)",
                             (user["id"], article_id, int(time.time())))
            else:
                conn.execute("DELETE FROM favorites WHERE user_id=? AND article_id=?",
                             (user["id"], article_id))
            conn.commit()
            conn.close()
            return self.send_json({"ok": True, "article_id": article_id, "favorite": fav})
        return self.send_json({"error": "not found"}, 404)

    def article(self, article_id):
        with LOCK:
            article = next((a for a in STATE["articles"] if a["id"] == article_id), None)
        if not article:
            self.send_json({"error": "not found"}, 404)
            return

        cached = os.path.join(CACHE, article_id + ".json")
        if os.path.isfile(cached):
            try:
                with open(cached, "r", encoding="utf-8") as handle:
                    obj = json.load(handle)
                if obj.get("paragraphs"):
                    self.send_json(obj)
                    return
            except Exception:
                pass

        result = dict(article)
        result["paragraphs"] = []
        try:
            raw, content_type = fetch_bytes(article["link"], timeout=20)
            page = decode(raw, content_type)
            result["paragraphs"] = clean_blocks(extract_blocks(page, article["link"]), article["title"])
            found_image = page_image(page)
            if found_image and not result.get("image"):
                result["image"] = found_image
        except Exception as exc:
            result["error"] = "%s: %s" % (type(exc).__name__, str(exc)[:160])

        feed_blocks = []
        body_file = os.path.join(FEED_BODIES, article_id + ".html")
        if os.path.isfile(body_file):
            try:
                with open(body_file, "r", encoding="utf-8") as handle:
                    feed_html = handle.read()
                feed_blocks = clean_blocks(extract_blocks(feed_html, article["link"]), article["title"])
            except Exception:
                feed_blocks = []

        page_blocks = result["paragraphs"]
        headings = sum(1 for b in page_blocks if b["t"] == "h")
        paragraphs = sum(1 for b in page_blocks if b["t"] == "p")
        polluted = headings >= 6 and headings > paragraphs
        if polluted or (feed_blocks and not page_blocks):
            result["paragraphs"] = feed_blocks
            if feed_blocks:
                result["from_feed"] = True

        if not result["paragraphs"]:
            result["paragraphs"] = [{"t": "p", "text": article.get("summary", "")}]
            result["partial"] = True
        else:
            words = sum(len(b["text"].split()) for b in result["paragraphs"])
            result["read_min"] = max(1, round(words / 200))
            result["partial"] = False

        try:
            with open(cached, "w", encoding="utf-8") as handle:
                json.dump(result, handle, ensure_ascii=False)
        except Exception:
            pass
        self.send_json(result)

    def android_update(self):
        if not os.path.isfile(ANDROID_UPDATE_META):
            self.send_json({"ok": False, "error": "update metadata not found"}, 404)
            return
        try:
            with open(ANDROID_UPDATE_META, "r", encoding="utf-8") as handle:
                meta = json.load(handle)
        except Exception as exc:
            self.send_json({"ok": False, "error": "bad update metadata: %s" % exc}, 500)
            return

        apk_name = os.path.basename(str(meta.get("apk") or "brief.apk"))
        apk_path = os.path.join(ANDROID_UPDATE_DIR, apk_name)
        if not os.path.isfile(apk_path):
            self.send_json({"ok": False, "error": "apk not found"}, 404)
            return

        host = (self.headers.get("Host") or "localhost:8080").strip()
        scheme = (self.headers.get("X-Forwarded-Proto") or "").split(",")[0].strip().lower()
        if scheme not in ("http", "https"):
            hostname = host.rsplit(":", 1)[0] if ":" in host else host
            local = (
                hostname in ("localhost", "127.0.0.1")
                or hostname.startswith("192.168.")
                or hostname.startswith("10.")
                or hostname.startswith("172.")
                or hostname.startswith("100.")
            )
            scheme = "http" if local else "https"
        base = "%s://%s" % (scheme, host)
        apk_url = "%s/download/%s" % (base, urllib.parse.quote(apk_name))

        digest = hashlib.sha256()
        with open(apk_path, "rb") as handle:
            for chunk in iter(lambda: handle.read(1024 * 1024), b""):
                digest.update(chunk)

        changelog = meta.get("changelog") or meta.get("notes") or ""
        if isinstance(changelog, list):
            changelog = "\n".join(str(item) for item in changelog)

        def pick(*names, default=None):
            for name in names:
                if name in meta and meta[name] is not None:
                    return meta[name]
            return default

        self.send_json({
            "ok": True,
            "version_code": int(pick("version_code", "versionCode", default=0) or 0),
            "version_name": str(pick("version_name", "versionName", default="") or ""),
            "url": apk_url,
            "size": os.path.getsize(apk_path),
            "sha256": digest.hexdigest(),
            "changelog": str(changelog),
            "published": str(pick("published", default="") or ""),
            "min_sdk": int(pick("min_sdk", "minSdk", default=26) or 26),
            "mandatory": bool(pick("mandatory", default=False)),
        })

    def static(self, path):
        if path in ("", "/"):
            path = "/index.html"
        relative = os.path.normpath(path.lstrip("/"))
        if relative.startswith(".."):
            self.send_json({"error": "bad path"}, 403)
            return
        full = os.path.join(PUBLIC, relative)
        if not os.path.isfile(full):
            self.send_json({"error": "not found"}, 404)
            return
        extension = os.path.splitext(full)[1].lower()
        if extension == ".apk":
            self.send_response(200)
            self.send_header("Content-Type", CONTENT_TYPES[".apk"])
            self.send_header("Content-Length", str(os.path.getsize(full)))
            self.send_header("Cache-Control", "public, max-age=31536000, immutable")
            self.end_headers()
            try:
                with open(full, "rb") as handle:
                    shutil.copyfileobj(handle, self.wfile, 256 * 1024)
            except (BrokenPipeError, ConnectionResetError):
                pass
            return
        with open(full, "rb") as handle:
            body = handle.read()
        self.send_response(200)
        self.send_header("Content-Type", CONTENT_TYPES.get(extension, "application/octet-stream"))
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control",
                         "no-cache" if extension in (".html", ".js", ".css") else "public, max-age=86400")
        self.end_headers()
        self.wfile.write(body)


def main():
    load_cache()
    threading.Thread(target=refresh, daemon=True).start()
    threading.Thread(target=background, daemon=True).start()
    server = ThreadingHTTPServer(("0.0.0.0", 8080), Handler)
    print("BRIEF listening on :8080", flush=True)
    server.serve_forever()


if __name__ == "__main__":
    main()
