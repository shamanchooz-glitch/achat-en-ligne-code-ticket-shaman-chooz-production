#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
SHAMAN CHOOZ — Serveur de téléchargement audio / vidéo
=======================================================

Moteur : yt-dlp (≈ 1 800 sites : YouTube, TikTok, Facebook, Instagram, X, Vimeo,
Dailymotion, sites de streaming, sites pour adultes, liens directs .mp4/.mp3/.m3u8…)
+ ffmpeg (fusion, conversion) + contrôle antivirus (ClamAV si installé, plus des
contrôles intégrés) avant de proposer le fichier.

Ce que le serveur NE fait PAS : il ne casse pas les protections DRM
(Netflix, Disney+, Prime Video, Canal+… : Widevine / PlayReady / FairPlay).
Ces flux sont chiffrés ; le serveur le signale clairement au lieu d'échouer en silence.

Toutes les routes /api/* (sauf /api/health et /api/file avec lien signé) exigent
d'être l'administrateur : jeton Firebase de admin@shamanchooz.wifi, ou ADMIN_TOKEN.
"""

import hashlib
import hmac
import ipaddress
import json
import mimetypes
import os
import re
import secrets
import shutil
import socket
import subprocess
import sys
import threading
import time
import zipfile
from pathlib import Path
from urllib.parse import parse_qsl, quote, urlencode, urljoin, urlparse, urlunparse

import requests
from flask import Flask, Response, jsonify, request, send_file

try:
    import yt_dlp
    from yt_dlp.utils import download_range_func
    YTDLP_ERROR = None
except Exception as exc:  # yt-dlp absent : le serveur démarre quand même et l'explique
    yt_dlp = None
    download_range_func = None
    YTDLP_ERROR = str(exc)

VERSION = "1.0.0"


# ──────────────────────────── Réglages (variables d'environnement) ────────────────────────────
def _env(name, default=""):
    return os.environ.get(name, default).strip()


def _env_int(name, default):
    try:
        return int(_env(name, str(default)))
    except ValueError:
        return default


PORT = _env_int("PORT", 8787)
HOST = _env("HOST", "0.0.0.0")
DATA_DIR = Path(_env("DATA_DIR", str(Path(__file__).resolve().parent / "downloads"))).resolve()
ADMIN_EMAIL = _env("ADMIN_EMAIL", "admin@shamanchooz.wifi").lower()
FIREBASE_API_KEY = _env("FIREBASE_API_KEY", "AIzaSyDvVEN68EduHLRZ_LVUfQCYjXTGs-A9ygQ")
ADMIN_TOKEN = _env("ADMIN_TOKEN")                      # secours : mot de passe de l'API (facultatif)
ALLOWED_ORIGINS = _env("ALLOWED_ORIGINS", "*") or "*"   # ex. https://moncompte.github.io (vide = tout le monde, le jeton admin protège de toute façon)
SECRET_KEY = _env("SECRET_KEY") or secrets.token_hex(32)
MAX_FILESIZE_MB = _env_int("MAX_FILESIZE_MB", 4096)
FILE_TTL_MIN = _env_int("FILE_TTL_MIN", 90)            # durée de garde du fichier prêt
MAX_CONCURRENT = max(1, _env_int("MAX_CONCURRENT", 2))
MAX_PLAYLIST_ITEMS = _env_int("MAX_PLAYLIST_ITEMS", 30)
PROXY_URL = _env("PROXY_URL")                          # facultatif : proxy résidentiel à vous
COOKIES_FILE = _env("COOKIES_FILE")                    # facultatif : cookies.txt (Netscape) de VOTRE compte
CLAMAV_MODE = _env("CLAMAV", "auto").lower()           # auto | off | on
ALLOW_PRIVATE_URLS = _env("ALLOW_PRIVATE_URLS") == "1"
ALLOW_SELF_UPDATE = _env("ALLOW_SELF_UPDATE", "1") == "1"

UA_MOBILE = ("Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) "
             "Chrome/131.0.0.0 Mobile Safari/537.36")
UA_IPHONE = ("Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 "
             "(KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1")
UA_DESKTOP = ("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) "
              "Chrome/131.0.0.0 Safari/537.36")

VIDEO_CONTAINERS = ("mp4", "mkv", "webm", "mov", "avi", "flv")
AUDIO_FORMATS = ("mp3", "m4a", "aac", "opus", "vorbis", "flac", "wav", "alac", "best")
LOSSLESS = ("flac", "wav", "alac", "best")

MEDIA_EXT = {".mp4", ".mkv", ".webm", ".mov", ".avi", ".flv", ".m4v", ".ts", ".3gp", ".ogv", ".wmv",
             ".mp3", ".m4a", ".aac", ".opus", ".ogg", ".oga", ".flac", ".wav", ".alac", ".mka", ".weba", ".wma"}
SIDE_EXT = {".srt", ".vtt", ".ass", ".lrc", ".jpg", ".jpeg", ".png", ".webp", ".json"}
DANGEROUS_EXT = {".exe", ".msi", ".bat", ".cmd", ".com", ".scr", ".pif", ".js", ".jse", ".vbs", ".vbe",
                 ".wsf", ".ps1", ".sh", ".apk", ".jar", ".dll", ".sys", ".lnk", ".hta", ".reg", ".dmg",
                 ".pkg", ".deb", ".rpm", ".iso", ".cpl", ".msp", ".appimage", ".bin", ".run", ".py", ".php"}

app = Flask(__name__)
app.config["MAX_CONTENT_LENGTH"] = 2 * 1024 * 1024
app.json.ensure_ascii = False

JOBS = {}
JOBS_LOCK = threading.Lock()
SLOTS = threading.Semaphore(MAX_CONCURRENT)
_auth_cache = {}


class UserError(Exception):
    """Erreur expliquée en français à l'administrateur."""

    def __init__(self, message, code="erreur", hint=""):
        super().__init__(message)
        self.message = message
        self.code = code
        self.hint = hint


class Cancelled(Exception):
    pass


# ──────────────────────────── CORS + accès réseau privé (page https → serveur local) ────────────────────────────
@app.after_request
def add_cors(resp):
    origin = request.headers.get("Origin", "")
    allowed = ALLOWED_ORIGINS
    if allowed == "*":
        resp.headers["Access-Control-Allow-Origin"] = "*"
    elif origin and origin in [o.strip() for o in allowed.split(",")]:
        resp.headers["Access-Control-Allow-Origin"] = origin
        resp.headers["Vary"] = "Origin"
    resp.headers["Access-Control-Allow-Headers"] = "Authorization, Content-Type"
    resp.headers["Access-Control-Allow-Methods"] = "GET, POST, OPTIONS"
    resp.headers["Access-Control-Expose-Headers"] = "Content-Disposition, Content-Length"
    if request.headers.get("Access-Control-Request-Private-Network"):
        resp.headers["Access-Control-Allow-Private-Network"] = "true"
    resp.headers["X-Content-Type-Options"] = "nosniff"
    return resp


@app.route("/api/<path:_any>", methods=["OPTIONS"])
def preflight(_any):
    return ("", 204)


# ──────────────────────────── Authentification ────────────────────────────
def is_admin():
    header = request.headers.get("Authorization", "")
    token = header[7:].strip() if header.lower().startswith("bearer ") else ""
    if not token:
        return False
    if ADMIN_TOKEN and hmac.compare_digest(token, ADMIN_TOKEN):
        return True
    key = hashlib.sha256(token.encode()).hexdigest()
    until = _auth_cache.get(key, 0)
    if until > time.time():
        return True
    if token.count(".") == 2 and FIREBASE_API_KEY:
        try:
            r = requests.post(
                "https://identitytoolkit.googleapis.com/v1/accounts:lookup?key=" + FIREBASE_API_KEY,
                json={"idToken": token}, timeout=8)
            if r.ok:
                users = r.json().get("users") or []
                if users and (users[0].get("email") or "").lower() == ADMIN_EMAIL:
                    _auth_cache[key] = time.time() + 300
                    return True
        except requests.RequestException:
            pass
    return False


def admin_only(fn):
    def wrapper(*a, **kw):
        if not is_admin():
            time.sleep(0.4)
            return jsonify(ok=False, code="auth",
                           message="Accès refusé : connectez-vous à l'espace administrateur."), 401
        return fn(*a, **kw)
    wrapper.__name__ = fn.__name__
    return wrapper


# ──────────────────────────── Liens : nettoyage et sécurité ────────────────────────────
URL_RE = re.compile(r"https?://[^\s<>\"'«»]+", re.I)
TRACKING_PARAMS = re.compile(r"^(utm_.+|fbclid|gclid|igshid|mc_cid|mc_eid|_hsenc|_hsmi)$", re.I)


def extract_url(raw):
    """Prend le texte collé (parfois « Regardez ça ! https://… ») et en sort le lien propre."""
    raw = (raw or "").strip()
    m = URL_RE.search(raw)
    if not m:
        if re.match(r"^[\w.-]+\.[a-z]{2,}(/.*)?$", raw, re.I):
            raw = "https://" + raw
            m = URL_RE.search(raw)
        else:
            raise UserError("Collez un lien complet (qui commence par http:// ou https://).", "lien")
    url = m.group(0).rstrip(").,;]}")
    p = urlparse(url)
    q = [(k, v) for k, v in parse_qsl(p.query, keep_blank_values=True) if not TRACKING_PARAMS.match(k)]
    clean = urlunparse((p.scheme, p.netloc, p.path, p.params, urlencode(q), p.fragment))
    return clean


def check_public_url(url):
    p = urlparse(url)
    if p.scheme not in ("http", "https") or not p.hostname:
        raise UserError("Lien invalide : il doit commencer par http:// ou https://.", "lien")
    if ALLOW_PRIVATE_URLS:
        return
    try:
        infos = socket.getaddrinfo(p.hostname, None)
    except socket.gaierror:
        raise UserError("Adresse introuvable : vérifiez le lien (ou la connexion internet du serveur).", "dns")
    for _fam, _t, _p, _c, sockaddr in infos:
        ip = ipaddress.ip_address(sockaddr[0].split("%")[0])
        if (ip.is_private or ip.is_loopback or ip.is_link_local or ip.is_reserved
                or ip.is_multicast or ip.is_unspecified):
            raise UserError("Adresse interne refusée (le serveur ne télécharge que des sites publics).", "ssrf")


# ──────────────────────────── Classement des obstacles ────────────────────────────
def classify_error(text):
    t = (text or "").lower()
    rules = [
        ("drm", ("drm", "widevine", "playready", "fairplay"),
         "Vidéo protégée par DRM (flux chiffré Widevine / PlayReady / FairPlay).",
         "Ce serveur ne contourne pas les DRM : ce contenu n'est pas téléchargeable ici."),
        ("bot", ("not a bot", "captcha", "verify you are human", "unusual traffic", "too many requests", "429"),
         "Le site a pris le serveur pour un robot (anti-bot / trop de demandes).",
         "Réessayez dans quelques minutes, ou utilisez le serveur sur votre téléphone/PC (adresse résidentielle), "
         "ou collez vos cookies (Options avancées)."),
        ("login", ("sign in", "log in", "login", "private video", "members only", "members-only", "confirm your age",
                   "age-restricted", "age restricted", "age verification", "cookies", "subscriber", "premium"),
         "Le site demande une connexion, une confirmation d'âge ou un abonnement.",
         "Collez les cookies de VOTRE compte (Options avancées → Cookies) puis relancez l'analyse."),
        ("geo", ("not available in your country", "geo", "region", "your location", "blocked it in your country"),
         "Vidéo bloquée dans le pays du serveur.",
         "Utilisez le serveur chez vous (téléphone/PC) ou renseignez PROXY_URL (proxy à vous)."),
        ("403", ("403", "forbidden", "access denied"),
         "Accès refusé par le site (403).", "Le serveur a essayé plusieurs identités de navigateur."),
        ("404", ("404", "not found", "does not exist", "removed", "deleted", "unavailable"),
         "Vidéo introuvable ou supprimée.", "Vérifiez que le lien s'ouvre bien dans un navigateur."),
        ("live", ("live event", "is live", "premieres in", "will begin"),
         "Direct ou première pas encore disponible.", "Réessayez quand la vidéo est terminée."),
        ("unsupported", ("unsupported url", "no video formats", "no suitable", "unable to extract"),
         "Aucune vidéo trouvée à cette adresse avec la méthode utilisée.", ""),
        ("network", ("timed out", "timeout", "connection", "name or service", "ssl", "temporary failure"),
         "Problème réseau avec le site.", "Réessayez."),
    ]
    for code, words, msg, hint in rules:
        if any(w in t for w in words):
            return code, msg, hint
    return "inconnu", "Échec de l'extraction.", ""


def clean_exc(exc):
    s = re.sub(r"\x1b\[[0-9;]*m", "", str(exc))
    s = re.sub(r"^ERROR:\s*", "", s.strip())
    return s[:400]


# ──────────────────────────── yt-dlp : réglages et tentatives ────────────────────────────
_imp_cache = {"done": False, "opts": None}


def impersonation_opts():
    """Imitation d'un vrai navigateur (empreinte TLS) si curl_cffi est installé."""
    if _imp_cache["done"]:
        return _imp_cache["opts"]
    _imp_cache["done"] = True
    try:
        with yt_dlp.YoutubeDL({"quiet": True, "no_warnings": True}) as y:
            targets = y._get_available_impersonate_targets()
        if targets:
            _imp_cache["opts"] = {"impersonate": targets[0][0]}
    except Exception:
        _imp_cache["opts"] = None
    return _imp_cache["opts"]


_js_cache = {"done": False, "opts": {}}


def js_runtime_opts():
    """YouTube exige un moteur JavaScript : Deno (activé par défaut dans yt-dlp) ; à défaut Node."""
    if _js_cache["done"]:
        return _js_cache["opts"]
    _js_cache["done"] = True
    if yt_dlp and not shutil.which("deno") and shutil.which("node"):
        try:
            test = {"quiet": True, "no_warnings": True, "js_runtimes": {"node": {}}}
            with yt_dlp.YoutubeDL(test):
                pass
            _js_cache["opts"] = {"js_runtimes": {"node": {}}}
        except Exception:
            _js_cache["opts"] = {}
    return _js_cache["opts"]


def base_opts(extra=None, cookiefile=None):
    o = {
        "quiet": True, "no_warnings": True, "noprogress": True,
        "socket_timeout": 25, "retries": 6, "fragment_retries": 12, "extractor_retries": 3,
        "file_access_retries": 3, "geo_bypass": True, "noplaylist": True,
        "concurrent_fragment_downloads": 4, "windowsfilenames": True,
        "http_headers": {},
        "max_filesize": MAX_FILESIZE_MB * 1024 * 1024,
        "cachedir": False,
    }
    o.update(js_runtime_opts())
    if extra:
        for k, v in extra.items():
            if k == "http_headers":
                o["http_headers"].update(v)
            else:
                o[k] = v
    cf = cookiefile or (COOKIES_FILE if COOKIES_FILE and Path(COOKIES_FILE).is_file() else None)
    if cf:
        o["cookiefile"] = cf
    return o


def attempts_for(url):
    a = [("standard", {}),
         ("navigateur-mobile", {"http_headers": {"User-Agent": UA_MOBILE}}),
         ("navigateur-iphone", {"http_headers": {"User-Agent": UA_IPHONE}})]
    imp = impersonation_opts() if yt_dlp else None
    if imp:
        a.append(("imitation-navigateur", dict(imp)))
    host = (urlparse(url).hostname or "").lower()
    if "youtube." in host or "youtu.be" in host:
        a += [("youtube-tv", {"extractor_args": {"youtube": {"player_client": ["tv"]}}}),
              ("youtube-web", {"extractor_args": {"youtube": {"player_client": ["web_safari", "mweb"]}}}),
              ("youtube-mobile", {"extractor_args": {"youtube": {"player_client": ["android_vr", "ios"]}}})]
    a.append(("lecteur-generique", {"allowed_extractors": ["generic"]}))
    if PROXY_URL:
        a.append(("proxy", {"proxy": PROXY_URL}))
        if imp:
            a.append(("proxy+navigateur", dict(imp, proxy=PROXY_URL)))
    return a


FRIENDLY = {
    "standard": "méthode standard",
    "navigateur-mobile": "identité de navigateur mobile",
    "navigateur-iphone": "identité d'iPhone",
    "imitation-navigateur": "imitation complète d'un navigateur",
    "youtube-tv": "lecteur YouTube « TV »",
    "youtube-web": "lecteur YouTube « web »",
    "youtube-mobile": "lecteur YouTube « mobile »",
    "lecteur-generique": "lecteur universel (page web / lien direct)",
    "proxy": "passage par votre proxy",
    "proxy+navigateur": "proxy + imitation de navigateur",
    "recherche-liens": "recherche des liens vidéo cachés dans la page",
}


def extract(url, extra, cookiefile=None, flat=False):
    o = base_opts(extra, cookiefile)
    if flat:
        o["extract_flat"] = "in_playlist"
        o["playlistend"] = MAX_PLAYLIST_ITEMS
    with yt_dlp.YoutubeDL(o) as y:
        return y.extract_info(url, download=False)


def find_media_links(page_url, cookiefile=None):
    """Dernier recours : cherche dans le code de la page les liens .m3u8 / .mpd / .mp4 / .mp3…"""
    try:
        r = requests.get(page_url, timeout=20, stream=True,
                         headers={"User-Agent": UA_DESKTOP, "Referer": page_url})
        body = b""
        for chunk in r.iter_content(65536):
            body += chunk
            if len(body) > 3 * 1024 * 1024:
                break
        text = body.decode(r.encoding or "utf-8", errors="ignore").replace("\\/", "/").replace("&amp;", "&")
    except requests.RequestException:
        return []
    found, seen = [], set()
    pat = re.compile(r"""(?:https?:)?//[^\s"'<>\\()]+?\.(?:m3u8|mpd|mp4|webm|mkv|mov|mp3|m4a|flac|ogg|wav)(?:\?[^\s"'<>\\()]*)?""", re.I)
    for m in pat.finditer(text):
        u = m.group(0)
        if u.startswith("//"):
            u = "https:" + u
        u = urljoin(page_url, u)
        if u not in seen:
            seen.add(u)
            found.append(u)
    found.sort(key=lambda u: (0 if ".m3u8" in u or ".mpd" in u else 1))
    return found[:6]


def resolve(url, cookiefile=None, prefer=None):
    """Essaie toutes les méthodes, du plus simple au plus avancé. Retourne (info, méthode, étapes)."""
    steps = []
    attempts = attempts_for(url)
    if prefer:
        attempts.sort(key=lambda x: 0 if x[0] == prefer else 1)
    last_code, last_msg, last_hint = "inconnu", "Échec de l'extraction.", ""
    failed = []
    for i, (name, extra) in enumerate(attempts):
        try:
            info = extract(url, extra, cookiefile, flat=True)
            if info is None:
                raise RuntimeError("Aucune information reçue")
            if failed:
                steps.append({"level": "ok", "text": "Obstacle levé : " + failed[-1][1].rstrip(".")
                              + " → contourné (méthode utilisée : " + FRIENDLY.get(name, name) + ")."})
            else:
                steps.append({"level": "ok", "text": "Accès direct réussi (" + FRIENDLY.get(name, name) + ")."})
            return info, name, steps
        except Exception as exc:
            code, msg, hint = classify_error(clean_exc(exc))
            last_code, last_msg, last_hint = code, msg, hint
            failed.append((name, msg))
            friendly = FRIENDLY.get(name, name)
            steps.append({"level": "warn", "text": friendly[:1].upper() + friendly[1:] + " : " + msg})
            if code == "drm":
                raise UserError(msg, "drm", hint)
            if code in ("404", "live") and i >= 2:
                break
    # Dernier recours : chercher des liens média dans la page
    try:
        for cand in find_media_links(url, cookiefile):
            try:
                check_public_url(cand)
                info = extract(cand, {"allowed_extractors": ["generic"], "http_headers": {"Referer": url}},
                               cookiefile, flat=True)
                if info:
                    steps.append({"level": "ok", "text": "Obstacle levé : lien vidéo caché trouvé dans la page."})
                    info["_resolved_from"] = cand
                    return info, "recherche-liens", steps
            except Exception:
                continue
    except Exception:
        pass
    raise UserError(last_msg, last_code, last_hint)


# ──────────────────────────── Résumé d'une analyse ────────────────────────────
def hms(sec):
    try:
        sec = int(sec)
    except (TypeError, ValueError):
        return ""
    h, r = divmod(sec, 3600)
    m, s = divmod(r, 60)
    return f"{h}:{m:02d}:{s:02d}" if h else f"{m}:{s:02d}"


def height_label(h):
    if h >= 4320:
        return "8K (4320p)"
    if h >= 2160:
        return "4K (2160p)"
    return f"{h}p"


def summarize(info, url, method):
    is_playlist = info.get("_type") in ("playlist", "multi_video")
    out = {
        "title": info.get("title") or info.get("id") or "Sans titre",
        "site": info.get("extractor_key") or info.get("extractor") or urlparse(url).hostname,
        "uploader": info.get("uploader") or info.get("channel") or "",
        "thumbnail": info.get("thumbnail") or "",
        "duration": info.get("duration"),
        "duration_str": hms(info.get("duration")),
        "webpage_url": info.get("webpage_url") or url,
        "is_live": bool(info.get("is_live")),
        "method": method,
        "resolved_from": info.get("_resolved_from"),
        "playlist": None,
    }
    if is_playlist:
        entries = [e for e in (info.get("entries") or []) if e]
        titles = [(e.get("title") or e.get("id") or "") for e in entries[:8]]
        total = info.get("playlist_count") or len(entries)
        out["playlist"] = {"count": int(total or len(entries)), "max": MAX_PLAYLIST_ITEMS, "sample": titles}
        if not out["thumbnail"] and entries:
            thumbs = entries[0].get("thumbnails") or []
            out["thumbnail"] = (thumbs[-1].get("url") if thumbs else "") or entries[0].get("thumbnail") or ""
        return out
    fmts = [f for f in (info.get("formats") or []) if not f.get("has_drm")]
    heights = sorted({int(f["height"]) for f in fmts
                      if f.get("height") and (f.get("vcodec") or "none") != "none"}, reverse=True)
    abrs = [f.get("abr") for f in fmts if f.get("abr") and (f.get("vcodec") in (None, "none"))]
    out["heights"] = [{"height": h, "label": height_label(h)} for h in heights]
    out["has_video"] = bool(heights) or any((f.get("vcodec") or "none") != "none" for f in fmts) or not fmts
    out["has_audio"] = bool(abrs) or any((f.get("acodec") or "none") != "none" for f in fmts) or not fmts
    out["max_abr"] = int(max(abrs)) if abrs else None
    subs = sorted((info.get("subtitles") or {}).keys())
    auto = sorted((info.get("automatic_captions") or {}).keys())
    out["subtitles"] = subs[:60]
    out["auto_captions"] = [a for a in auto if a not in subs][:30]
    size = info.get("filesize") or info.get("filesize_approx")
    out["filesize_approx"] = size
    if info.get("formats") and not fmts:
        raise UserError("Toutes les versions de cette vidéo sont chiffrées (DRM).", "drm",
                        "Ce serveur ne contourne pas les DRM.")
    return out


# ──────────────────────────── Jobs ────────────────────────────
def job_log(job, level, text):
    job["log"].append({"t": int(time.time()), "level": level, "text": text})
    job["log"] = job["log"][-60:]


def public_job(job):
    d = {k: job[k] for k in ("id", "state", "percent", "stage", "speed", "eta", "downloaded", "total",
                            "error", "error_code", "hint", "log", "scan", "name", "size", "title",
                            "created", "queue") if k in job}
    if job["state"] == "ready":
        exp = int(time.time()) + 3600
        d["download_url"] = f"/api/file/{job['id']}?exp={exp}&sig={sign(job['id'], exp)}"
        d["expires_at"] = int(job.get("finished", job["created"]) + FILE_TTL_MIN * 60)
    return d


def sign(job_id, exp):
    return hmac.new(SECRET_KEY.encode(), f"{job_id}:{exp}".encode(), hashlib.sha256).hexdigest()[:40]


def safe_name(title, fallback="video"):
    s = re.sub(r'[\\/:*?"<>|\x00-\x1f]', " ", title or "")
    s = re.sub(r"\s+", " ", s).strip(" .")
    return (s[:110] or fallback)


def parse_time(v):
    if v in (None, ""):
        return None
    v = str(v).strip()
    if re.fullmatch(r"\d+(\.\d+)?", v):
        return float(v)
    m = re.fullmatch(r"(?:(\d+):)?(\d{1,2}):(\d{2}(?:\.\d+)?)", v)
    if not m:
        raise UserError("Temps invalide (écrivez par exemple 90 ou 1:30 ou 0:01:30).", "temps")
    return int(m.group(1) or 0) * 3600 + int(m.group(2)) * 60 + float(m.group(3))


def build_download_opts(job, req, extra, cookiefile):
    mode = req.get("mode", "video")
    quality = req.get("quality", "best")
    container = req.get("container", "mp4")
    afmt = req.get("audio_format", "mp3")
    abr = str(req.get("audio_bitrate", "192"))
    sub_mode = req.get("subtitles", "none")             # none | embed | separate
    sub_langs = [s for s in (req.get("subtitle_langs") or []) if re.fullmatch(r"[\w\-.]{1,20}", str(s))]
    playlist = bool(req.get("playlist"))
    outdir = job["dir"]

    o = base_opts(extra, cookiefile)
    o["noplaylist"] = not playlist
    o["paths"] = {"home": str(outdir), "temp": str(outdir)}
    if playlist:
        o["playlistend"] = MAX_PLAYLIST_ITEMS
        o["outtmpl"] = "%(playlist_index)03d - %(title).70s.%(ext)s"
    else:
        o["outtmpl"] = "dl.%(ext)s"
    o["progress_hooks"] = [job["_hook"]]
    o["postprocessor_hooks"] = [job["_pp_hook"]]
    pps = []

    if mode == "audio":
        if afmt not in AUDIO_FORMATS:
            afmt = "mp3"
        o["format"] = "ba/b"
        pp = {"key": "FFmpegExtractAudio", "preferredcodec": afmt}
        if afmt not in LOSSLESS and abr.isdigit():
            pp["preferredquality"] = abr
        pps.append(pp)
        if req.get("embed_metadata", True):
            pps.append({"key": "FFmpegMetadata", "add_metadata": True})
        if req.get("embed_thumbnail", True) and afmt in ("mp3", "m4a", "flac", "opus", "vorbis", "best"):
            o["writethumbnail"] = True
            pps.append({"key": "EmbedThumbnail"})
    else:
        if container not in VIDEO_CONTAINERS:
            container = "mp4"
        if quality in ("best", "", None):
            sel = "bv*+ba/b"
        elif quality == "worst":
            sel = "wv*+wa/w"
        else:
            try:
                h = int(quality)
            except (TypeError, ValueError):
                h = 1080
            sel = f"bv*[height<={h}]+ba/b[height<={h}]/bv*+ba/b"
        o["format"] = sel
        if container in ("mp4", "mov") and req.get("compat", True):
            o["format_sort"] = ["vcodec:h264", "res", "acodec:aac"]
        o["merge_output_format"] = container if container in ("mp4", "mkv", "webm") else "mkv"
        if container in ("mov", "avi", "flv"):
            pps.append({"key": "FFmpegVideoConvertor", "preferedformat": container})
        if sub_mode in ("embed", "separate") and sub_langs:
            o["writesubtitles"] = True
            o["writeautomaticsub"] = bool(req.get("auto_captions"))
            o["subtitleslangs"] = sub_langs
            o["subtitlesformat"] = "srt/best"
            pps.append({"key": "FFmpegSubtitlesConvertor", "format": "srt"})
            if sub_mode == "embed" and container in ("mp4", "mkv", "webm"):
                pps.append({"key": "FFmpegEmbedSubtitle"})
        if req.get("embed_metadata", True):
            pps.append({"key": "FFmpegMetadata", "add_metadata": True})

    start, end = parse_time(req.get("start")), parse_time(req.get("end"))
    if (start is not None or end is not None) and not playlist and download_range_func:
        if end is not None and start is not None and end <= start:
            raise UserError("La fin doit être après le début.", "temps")
        o["download_ranges"] = download_range_func(None, [(start or 0, end or float("inf"))])
        o["force_keyframes_at_cuts"] = True
    o["postprocessors"] = pps
    return o


def make_hooks(job):
    seen = []

    def hook(d):
        if job["cancel"].is_set():
            raise Cancelled("Annulé")
        st = d.get("status")
        if st == "downloading":
            fname = d.get("filename") or ""
            if fname not in seen:
                seen.append(fname)
            info = d.get("info_dict") or {}
            parts = max(1, len(info.get("requested_formats") or [1]))
            total = d.get("total_bytes") or d.get("total_bytes_estimate") or 0
            done = d.get("downloaded_bytes") or 0
            frac = (done / total) if total else 0
            idx = min(len(seen) - 1, parts - 1)
            job["percent"] = round(min(97, (idx + frac) / parts * 100), 1)
            job["speed"] = d.get("speed")
            job["eta"] = d.get("eta")
            job["downloaded"] = done
            job["total"] = total or None
            job["stage"] = "Téléchargement" + (f" (flux {idx + 1}/{parts})" if parts > 1 else "")
        elif st == "finished":
            job["stage"] = "Assemblage"

    def pp_hook(d):
        if job["cancel"].is_set():
            raise Cancelled("Annulé")
        if d.get("status") == "started":
            name = d.get("postprocessor") or ""
            labels = {"Merger": "Fusion image + son", "FFmpegExtractAudio": "Conversion audio",
                      "FFmpegVideoConvertor": "Conversion vidéo", "EmbedThumbnail": "Pochette",
                      "FFmpegMetadata": "Informations", "FFmpegEmbedSubtitle": "Sous-titres",
                      "FFmpegSubtitlesConvertor": "Sous-titres"}
            job["stage"] = labels.get(name, "Finalisation")
            job["percent"] = max(job["percent"], 97)

    return hook, pp_hook


# ──────────────────────────── Antivirus et contrôles ────────────────────────────
def which_clam():
    if CLAMAV_MODE == "off":
        return None
    for exe in ("clamdscan", "clamscan"):
        p = shutil.which(exe)
        if p:
            if exe == "clamdscan" and not Path("/var/run/clamav/clamd.ctl").exists() \
                    and not Path("/tmp/clamd.sock").exists() and shutil.which("clamscan"):
                continue
            return p
    return None


def ffprobe_ok(path):
    if not shutil.which("ffprobe"):
        return None, "ffprobe absent"
    try:
        r = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "stream=codec_type",
                            "-of", "json", str(path)], capture_output=True, text=True, timeout=90)
        if r.returncode != 0:
            return False, (r.stderr or "fichier illisible")[:160]
        kinds = [s.get("codec_type") for s in json.loads(r.stdout or "{}").get("streams", [])]
        if not any(k in ("audio", "video") for k in kinds):
            return False, "aucun flux audio/vidéo"
        return True, ", ".join(sorted(set(k for k in kinds if k)))
    except Exception as exc:
        return None, str(exc)[:120]


def scan_file(path, job):
    """Retourne {'ok': bool, 'checks': [...], 'engine': str, 'verdict': str, 'infected': str|None}."""
    path = Path(path)
    checks = []
    ext = path.suffix.lower()
    res = {"ok": True, "checks": checks, "engine": "contrôles intégrés", "verdict": "", "infected": None}

    if ext in DANGEROUS_EXT:
        checks.append({"name": "Extension", "ok": False, "text": f"extension dangereuse « {ext} »"})
        res.update(ok=False, verdict="Fichier exécutable bloqué")
        return res
    checks.append({"name": "Extension", "ok": True, "text": f"« {ext or 'aucune'} » : type média autorisé"})

    with open(path, "rb") as f:
        head = f.read(512)
    sigs = {b"MZ": "exécutable Windows", b"\x7fELF": "exécutable Linux", b"#!": "script",
            b"\xcf\xfa\xed\xfe": "exécutable Mac", b"\xfe\xed\xfa": "exécutable Mac", b"dex\n": "code Android",
            b"<?php": "script PHP", b"<script": "script web", b"<html": "page web (pas un média)",
            b"<!DOCTYPE": "page web (pas un média)"}
    lowered = head[:200].lower().lstrip()
    for sig, label in sigs.items():
        if head.startswith(sig) or (sig[:1] == b"<" and lowered.startswith(sig.lower())):
            checks.append({"name": "Contenu", "ok": False, "text": f"le contenu est un {label}"})
            res.update(ok=False, verdict="Contenu dangereux ou invalide")
            return res
    checks.append({"name": "Contenu", "ok": True, "text": "aucun exécutable ni script caché au début du fichier"})

    if ext in MEDIA_EXT:
        ok, detail = ffprobe_ok(path)
        if ok is False:
            checks.append({"name": "Média", "ok": False, "text": "fichier média corrompu : " + detail})
            res.update(ok=False, verdict="Fichier média invalide")
            return res
        checks.append({"name": "Média", "ok": True if ok else None,
                       "text": ("flux valides : " + detail) if ok else "vérification média non faite"})

    clam = which_clam()
    if clam:
        try:
            cmd = [clam, "--no-summary"]
            if os.path.basename(clam) == "clamscan":
                cmd += ["--stdout", "--max-filesize=4000M", "--max-scansize=4000M"]
            else:
                cmd += ["--fdpass"]
            r = subprocess.run(cmd + [str(path)], capture_output=True, text=True, timeout=1500)
            if r.returncode == 0:
                checks.append({"name": "ClamAV", "ok": True, "text": "aucune menace détectée"})
                res["engine"] = "ClamAV + contrôles intégrés"
                res["verdict"] = "Fichier propre"
            elif r.returncode == 1:
                sig = (r.stdout.split(":")[-1].replace("FOUND", "").strip() or "menace")
                checks.append({"name": "ClamAV", "ok": False, "text": "menace détectée : " + sig})
                res.update(ok=False, infected=sig, engine="ClamAV", verdict="Virus détecté — fichier supprimé")
                return res
            else:
                checks.append({"name": "ClamAV", "ok": None,
                               "text": "analyse impossible (" + (r.stderr or r.stdout).strip()[:100] + ")"})
                res["verdict"] = "Contrôles intégrés OK — ClamAV n'a pas pu analyser"
        except subprocess.TimeoutExpired:
            checks.append({"name": "ClamAV", "ok": None, "text": "analyse trop longue, abandonnée"})
            res["verdict"] = "Contrôles intégrés OK — ClamAV trop lent"
    else:
        checks.append({"name": "ClamAV", "ok": None,
                       "text": "non installé sur ce serveur (voir LISEZ-MOI : image Docker avec antivirus)"})
        res["verdict"] = "Contrôles intégrés OK (antivirus ClamAV absent)"
    return res


def ensure_compat(path, job):
    """MP4/MOV : si le codec n'est pas lisible partout (AV1, VP9, Opus), on convertit en H.264 + AAC."""
    if not shutil.which("ffprobe") or not shutil.which("ffmpeg"):
        return path
    try:
        r = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "stream=codec_name,codec_type",
                            "-of", "json", str(path)], capture_output=True, text=True, timeout=90)
        streams = json.loads(r.stdout or "{}").get("streams", [])
    except Exception:
        return path
    v = next((s["codec_name"] for s in streams if s.get("codec_type") == "video"), None)
    a = next((s["codec_name"] for s in streams if s.get("codec_type") == "audio"), None)
    v_ok = v in (None, "h264", "hevc", "mpeg4")
    a_ok = a in (None, "aac", "mp3", "alac")
    if v_ok and a_ok:
        return path
    job["stage"] = "Conversion pour compatibilité (H.264 + AAC)"
    out = path.with_name(path.stem + ".compat.mp4")
    cmd = ["ffmpeg", "-y", "-v", "error", "-i", str(path)]
    cmd += ["-c:v", "copy"] if v_ok else ["-c:v", "libx264", "-preset", "veryfast", "-crf", "23", "-pix_fmt", "yuv420p"]
    cmd += ["-c:a", "copy"] if a_ok else ["-c:a", "aac", "-b:a", "192k"]
    cmd += ["-movflags", "+faststart", str(out)]
    r = subprocess.run(cmd, capture_output=True, text=True, timeout=3 * 3600)
    if r.returncode == 0 and out.exists() and out.stat().st_size > 0:
        path.unlink(missing_ok=True)
        job_log(job, "ok", "Converti en H.264 + AAC pour qu'il se lise sur tous les appareils.")
        return out
    out.unlink(missing_ok=True)
    return path


# ──────────────────────────── Exécution d'un téléchargement ────────────────────────────
def run_job(job, req, url, cookie_text):
    cookiefile = None
    try:
        SLOTS.acquire()
        job["queue"] = 0
        if job["cancel"].is_set():
            raise Cancelled("Annulé")
        job["state"] = "running"
        job["stage"] = "Préparation"
        job["dir"].mkdir(parents=True, exist_ok=True)
        if cookie_text:
            cookiefile = str(job["dir"] / ".cookies.txt")
            Path(cookiefile).write_text(cookie_text, encoding="utf-8")
        job["_hook"], job["_pp_hook"] = make_hooks(job)

        attempts = attempts_for(url)
        prefer = req.get("method")
        if prefer:
            attempts.sort(key=lambda x: 0 if x[0] == prefer else 1)
        # Lien trouvé dans la page à l'analyse : on le réutilise directement
        resolved_from = req.get("resolved_from")
        if resolved_from:
            check_public_url(resolved_from)
            attempts = [("recherche-liens", {"allowed_extractors": ["generic"], "http_headers": {"Referer": url}})]
            url = resolved_from

        last = None
        info = None
        for name, extra in attempts:
            if job["cancel"].is_set():
                raise Cancelled("Annulé")
            try:
                shutil.rmtree(job["dir"], ignore_errors=True)
                job["dir"].mkdir(parents=True, exist_ok=True)
                if cookiefile:
                    Path(cookiefile).write_text(cookie_text, encoding="utf-8")
                opts = build_download_opts(job, req, extra, cookiefile)
                job["stage"] = "Téléchargement (" + FRIENDLY.get(name, name) + ")"
                with yt_dlp.YoutubeDL(opts) as y:
                    info = y.extract_info(url, download=True)
                if info is None:
                    raise RuntimeError("Aucun fichier reçu")
                break
            except Cancelled:
                raise
            except UserError:
                raise
            except Exception as exc:
                if job["cancel"].is_set():
                    raise Cancelled("Annulé")
                last = exc
                code, msg, hint = classify_error(clean_exc(exc))
                friendly = FRIENDLY.get(name, name)
                job_log(job, "warn", friendly[:1].upper() + friendly[1:] + " : " + msg)
                if code in ("drm", "404", "live") or "larger than max-filesize" in str(exc):
                    break
                info = None
                continue
        if info is None:
            code, msg, hint = classify_error(clean_exc(last) if last else "")
            if last and "larger than" in str(last):
                msg, code, hint = ("Fichier plus gros que la limite du serveur (" + str(MAX_FILESIZE_MB) + " Mo).",
                                   "taille", "Choisissez une qualité plus basse.")
            raise UserError(msg, code, hint)

        if job["cancel"].is_set():
            raise Cancelled("Annulé")

        # ── fichiers produits
        files = [p for p in sorted(job["dir"].iterdir())
                 if p.is_file() and not p.name.startswith(".") and not p.name.endswith((".part", ".ytdl", ".temp"))]
        media = [p for p in files if p.suffix.lower() in MEDIA_EXT]
        if not media:
            raise UserError("Le téléchargement n'a produit aucun fichier audio/vidéo.", "vide",
                            "Le site a peut-être renvoyé une page au lieu d'une vidéo.")
        title = info.get("title") or "video"
        job["title"] = title
        playlist = bool(req.get("playlist")) and (info.get("_type") in ("playlist", "multi_video") or len(media) > 1)
        separate_subs = req.get("subtitles") == "separate" and any(p.suffix.lower() == ".srt" for p in files)

        job["state"] = "scanning"
        job["stage"] = "Analyse antivirus"
        job["percent"] = 98
        job_log(job, "info", "Analyse de sécurité en cours…")

        if req.get("mode") != "audio" and req.get("container") in ("mp4", "mov") and req.get("compat", True) \
                and not playlist:
            ensure_compat(media[0], job)
            files = [p for p in sorted(job["dir"].iterdir())
                     if p.is_file() and not p.name.startswith(".") and not p.name.endswith((".part", ".ytdl", ".temp"))]
            media = [p for p in files if p.suffix.lower() in MEDIA_EXT]

        scans = []
        for p in media:
            s = scan_file(p, job)
            scans.append(s)
            if not s["ok"]:
                for q in job["dir"].iterdir():
                    if q.is_file():
                        q.unlink(missing_ok=True)
                job["scan"] = s
                raise UserError(s["verdict"] + (" : " + s["infected"] if s["infected"] else ""), "virus"
                                if s["infected"] else "invalide", "Le fichier a été supprimé du serveur.")
        job["scan"] = scans[0] if len(scans) == 1 else {
            "ok": True, "engine": scans[0]["engine"], "verdict": f"{len(scans)} fichiers analysés — propres",
            "checks": scans[0]["checks"], "infected": None}

        # ── fichier final
        if playlist or separate_subs:
            zname = safe_name(title, "telechargement") + ".zip"
            zpath = job["dir"] / "paquet.zip"
            with zipfile.ZipFile(zpath, "w", zipfile.ZIP_STORED) as z:
                for p in files:
                    if p.suffix.lower() in MEDIA_EXT or (p.suffix.lower() in SIDE_EXT and p.suffix.lower() != ".json"):
                        arc = (safe_name(title) + p.name[2:]) if p.name.startswith("dl.") else p.name
                        z.write(p, arc)
            for p in files:
                if p != zpath:
                    p.unlink(missing_ok=True)
            final, dl_name = zpath, zname
        else:
            main = max(media, key=lambda p: p.stat().st_size)
            dl_name = safe_name(title) + main.suffix.lower()
            final = main
        job["file"] = str(final)
        job["name"] = dl_name
        job["size"] = final.stat().st_size
        job["percent"] = 100
        job["stage"] = "Prêt"
        job["state"] = "ready"
        job["finished"] = time.time()
        job_log(job, "ok", "Fichier prêt à télécharger.")
    except Cancelled:
        job["finished"] = time.time()
        job["state"] = "cancelled"
        job["stage"] = "Annulé"
        shutil.rmtree(job["dir"], ignore_errors=True)
    except UserError as exc:
        job["finished"] = time.time()
        job.update(state="error", error=exc.message, error_code=exc.code, hint=exc.hint, stage="Échec")
    except Exception as exc:  # erreur imprévue : on l'explique sans planter le serveur
        code, msg, hint = classify_error(clean_exc(exc))
        job["finished"] = time.time()
        job.update(state="error", error=msg + " (" + clean_exc(exc)[:160] + ")", error_code=code, hint=hint,
                   stage="Échec")
    finally:
        job.pop("_hook", None)
        job.pop("_pp_hook", None)
        if cookiefile:
            Path(cookiefile).unlink(missing_ok=True)
        try:
            SLOTS.release()
        except ValueError:
            pass


def cleanup_loop():
    while True:
        time.sleep(300)
        limit = time.time() - FILE_TTL_MIN * 60
        with JOBS_LOCK:
            old = [jid for jid, j in JOBS.items() if j.get("finished", j["created"]) < limit and j["state"] not in ("running", "queued", "scanning")]
            for jid in old:
                shutil.rmtree(JOBS[jid]["dir"], ignore_errors=True)
                JOBS.pop(jid, None)
        try:
            for d in DATA_DIR.iterdir():
                if d.is_dir() and d.name not in JOBS and d.stat().st_mtime < limit:
                    shutil.rmtree(d, ignore_errors=True)
        except OSError:
            pass


# ──────────────────────────── Routes ────────────────────────────
def _ytdlp_version():
    try:
        return yt_dlp.version.__version__
    except Exception:
        return None


@app.route("/")
def home():
    return Response("Serveur de téléchargement Shaman Chooz — actif. Ouvrez l'espace administrateur de l'application.",
                    mimetype="text/plain; charset=utf-8")


@app.route("/api/health")
def health():
    return jsonify(ok=True, version=VERSION, yt_dlp=_ytdlp_version(), yt_dlp_error=YTDLP_ERROR,
                   ffmpeg=bool(shutil.which("ffmpeg")), clamav=bool(which_clam()),
                   js_runtime=bool(shutil.which("deno") or shutil.which("node")),
                   impersonation=bool(impersonation_opts()) if yt_dlp else False,
                   proxy=bool(PROXY_URL), max_filesize_mb=MAX_FILESIZE_MB, ttl_min=FILE_TTL_MIN)


@app.route("/api/auth-check")
@admin_only
def auth_check():
    return jsonify(ok=True)


def _body():
    data = request.get_json(silent=True)
    return data if isinstance(data, dict) else {}


@app.route("/api/analyze", methods=["POST"])
@admin_only
def analyze():
    if yt_dlp is None:
        return jsonify(ok=False, code="ytdlp", message="yt-dlp n'est pas installé sur le serveur.",
                       hint="pip install -U yt-dlp  (ou relancez l'installation)"), 500
    body = _body()
    cookie_text = (body.get("cookies") or "").strip()
    cookiefile = None
    try:
        url = extract_url(body.get("url"))
        check_public_url(url)
        steps = []
        if url != (body.get("url") or "").strip():
            steps.append({"level": "ok", "text": "Lien nettoyé (texte et suivis publicitaires retirés)."})
        if cookie_text:
            DATA_DIR.mkdir(parents=True, exist_ok=True)
            cookiefile = str(DATA_DIR / (".c-" + secrets.token_hex(6) + ".txt"))
            Path(cookiefile).write_text(cookie_text, encoding="utf-8")
        info, method, more = resolve(url, cookiefile, body.get("method"))
        steps += more
        summary = summarize(info, url, method)
        summary.update(ok=True, url=url, steps=steps)
        return jsonify(summary)
    except UserError as exc:
        return jsonify(ok=False, code=exc.code, message=exc.message, hint=exc.hint), 200
    except Exception as exc:
        code, msg, hint = classify_error(clean_exc(exc))
        return jsonify(ok=False, code=code, message=msg, hint=hint, detail=clean_exc(exc)), 200
    finally:
        if cookiefile:
            Path(cookiefile).unlink(missing_ok=True)


@app.route("/api/prepare", methods=["POST"])
@admin_only
def prepare():
    if yt_dlp is None:
        return jsonify(ok=False, code="ytdlp", message="yt-dlp n'est pas installé sur le serveur."), 500
    body = _body()
    try:
        url = extract_url(body.get("url"))
        check_public_url(url)
    except UserError as exc:
        return jsonify(ok=False, code=exc.code, message=exc.message), 200
    if body.get("mode") not in ("video", "audio"):
        body["mode"] = "video"
    with JOBS_LOCK:
        active = sum(1 for j in JOBS.values() if j["state"] in ("queued", "running", "scanning"))
        if active >= MAX_CONCURRENT * 4:
            return jsonify(ok=False, code="occupe", message="Le serveur est occupé, réessayez dans une minute."), 200
        jid = secrets.token_urlsafe(10).replace("-", "a").replace("_", "b")
        job = {"id": jid, "state": "queued", "percent": 0, "stage": "En file d'attente", "log": [],
               "created": time.time(), "cancel": threading.Event(), "dir": DATA_DIR / jid,
               "speed": None, "eta": None, "downloaded": 0, "total": None, "queue": active}
        JOBS[jid] = job
    cookie_text = (body.get("cookies") or "").strip()
    threading.Thread(target=run_job, args=(job, body, url, cookie_text), daemon=True).start()
    return jsonify(ok=True, job_id=jid)


@app.route("/api/job/<job_id>")
@admin_only
def job_status(job_id):
    job = JOBS.get(job_id)
    if not job:
        return jsonify(ok=False, code="inconnu", message="Téléchargement introuvable (peut-être expiré)."), 404
    return jsonify(ok=True, **public_job(job))


@app.route("/api/job/<job_id>/cancel", methods=["POST"])
@admin_only
def job_cancel(job_id):
    job = JOBS.get(job_id)
    if job:
        job["cancel"].set()
    return jsonify(ok=True)


@app.route("/api/file/<job_id>")
def get_file(job_id):
    try:
        exp = int(request.args.get("exp", "0"))
    except ValueError:
        exp = 0
    sig = request.args.get("sig", "")
    if exp < time.time() or not hmac.compare_digest(sig.encode(), sign(job_id, exp).encode()):
        return jsonify(ok=False, message="Lien expiré : relancez la préparation."), 403
    job = JOBS.get(job_id)
    if not job or job.get("state") != "ready" or not Path(job.get("file", "")).is_file():
        return jsonify(ok=False, message="Fichier introuvable ou supprimé (durée de garde dépassée)."), 404
    path = Path(job["file"])
    mime = mimetypes.guess_type(job["name"])[0] or "application/octet-stream"
    resp = send_file(path, mimetype=mime, as_attachment=True, download_name=job["name"], conditional=True,
                     max_age=0)
    resp.headers["Cache-Control"] = "no-store"
    return resp


@app.route("/api/update", methods=["POST"])
@admin_only
def update_ytdlp():
    """Les sites changent tout le temps : cette route met yt-dlp à jour (c'est la 1re réparation à essayer)."""
    if not ALLOW_SELF_UPDATE:
        return jsonify(ok=False, message="Mise à jour désactivée (ALLOW_SELF_UPDATE=0)."), 200
    before = _ytdlp_version()
    user = [] if sys.prefix != getattr(sys, "base_prefix", sys.prefix) else ["--user"]
    try:
        r = subprocess.run([sys.executable, "-m", "pip", "install", "-U", "--quiet", *user, "yt-dlp[default,curl-cffi]"],
                           capture_output=True, text=True, timeout=300)
        if r.returncode != 0:
            r = subprocess.run([sys.executable, "-m", "pip", "install", "-U", "--quiet", *user, "yt-dlp[default]"],
                               capture_output=True, text=True, timeout=300)
        if r.returncode != 0:
            return jsonify(ok=False, message="Mise à jour impossible : " + (r.stderr or "")[-200:]), 200
    except Exception as exc:
        return jsonify(ok=False, message="Mise à jour impossible : " + str(exc)[:200]), 200
    _imp_cache["done"] = False
    note = "Mise à jour installée : le serveur prend la nouvelle version au prochain redémarrage."
    return jsonify(ok=True, before=before, message=note)


_started = False


def _init():
    global _started
    if _started:
        return
    _started = True
    DATA_DIR.mkdir(parents=True, exist_ok=True)
    for d in DATA_DIR.iterdir():
        shutil.rmtree(d, ignore_errors=True) if d.is_dir() else d.unlink(missing_ok=True)
    threading.Thread(target=cleanup_loop, daemon=True).start()


_init()


def main():
    print(f"Serveur Shaman Chooz v{VERSION} — http://{HOST}:{PORT}  (yt-dlp {_ytdlp_version() or 'ABSENT'})")
    app.run(host=HOST, port=PORT, threaded=True)


if __name__ == "__main__":
    main()
