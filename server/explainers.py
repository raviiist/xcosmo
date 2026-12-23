#!/usr/bin/env python3
"""
XCosmo nightly feed (runs on GitHub Actions, stdlib only).

Writes site/feed/v1/:
  config.json              remote switches for the app (e.g. the working SOCRATES query URL)
  explainers.json          short explanations in 10 languages, written by Gemini from official data
  launches-upcoming.json   mirror of Launch Library 2 (fallback when the API's free limit is reached)
  launches-previous.json
  status.json              what happened in this run (errors are listed, never hidden)
  gp/<group>.csv           mirror of CelesTrak GP element groups (every 3 h) — the app's fallback when
                           CelesTrak is down or answers an error on a fresh install
  satcat-min.csv           slim SATCAT (owner, launch, type …) for every mirrored object — fallback for
                           the app's per-object CelesTrak SATCAT lookup

Environment: GEMINI_API_KEY (optional — without it only config + mirrors are written),
             GEMINI_MODEL (optional, default gemini-2.5-flash).
"""
import datetime as dt
import json
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

OUT = os.path.join(os.path.dirname(__file__), "..", "site", "feed", "v1")
UA = "XCosmo-feed/1.0 (GitHub Actions; raviiist/xcosmo)"
LANGS = {"en": "English", "hi": "Hindi", "es": "Spanish", "fr": "French", "de": "German", "pt": "Portuguese (Brazil)",
         "ru": "Russian", "ar": "Arabic", "zh": "Simplified Chinese", "ja": "Japanese"}
status = {"generated": dt.datetime.now(dt.timezone.utc).isoformat(), "errors": [], "notes": []}


def get(url, timeout=60):
    req = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.status, r.read().decode("utf-8", "replace")


def save(name, obj_or_text):
    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, name), "w", encoding="utf-8") as f:
        if isinstance(obj_or_text, str):
            f.write(obj_or_text)
        else:
            json.dump(obj_or_text, f, ensure_ascii=False, separators=(",", ":"))


LIVE = "https://raviiist.github.io/xcosmo/feed/v1/"


def load_previous(name):
    """Yesterday's file: the published copy on GitHub Pages (the workspace starts empty every run)."""
    p = os.path.join(OUT, name)
    try:
        with open(p, encoding="utf-8") as f:
            return json.load(f)
    except Exception:
        pass
    try:
        code, body = get(LIVE + name, timeout=30)
        return json.loads(body) if code == 200 else None
    except Exception:
        return None


# ---------------------------------------------------------------- SOCRATES URL probe
def probe_socrates():
    candidates = [
        "https://celestrak.org/SOCRATES/table-socrates.php?CATNR={id}&ORDER=MAXPROB&MAX=50",
    ]
    for c in candidates:
        try:
            code, body = get(c.replace("{id}", "25544"))
            if code == 200 and (body.lstrip().startswith("NORAD_CAT_ID_1") or ("SOCRATES" in body and "TCA" in body and "<td" in body)):
                status["notes"].append("SOCRATES ok: " + c)
                return c
            status["notes"].append(f"SOCRATES candidate {c} -> HTTP {code}, starts {body[:40]!r}")
            if code == 200 and "<html" in body[:200].lower():
                import re as _re
                links = sorted(set(_re.findall(r'(?:href|action)="([^"]+)"', body)))
                status["notes"].append("SOCRATES page links: " + " | ".join(l for l in links if "SOCRATES" in l or "csv" in l.lower() or "php" in l)[:1500])
                forms = _re.findall(r'<(?:input|select|option)[^>]*>', body)
                status["notes"].append("SOCRATES page inputs: " + " ".join(forms)[:1500])
                rows = _re.findall(r'<tr[^>]*>.*?</tr>', body, _re.S)
                status["notes"].append("SOCRATES data rows: " + _re.sub(r"\s+", " ", " ".join(rows[4:9]))[:5000])
                try:
                    _c, main_page = get("https://celestrak.org/SOCRATES/")
                    status["notes"].append("SOCRATES main links: " + " | ".join(sorted(set(_re.findall(r'href="([^"]+)"', main_page))))[:2500])
                except Exception as _e:
                    status["notes"].append(f"SOCRATES main: {_e}")
        except urllib.error.HTTPError as e:
            status["notes"].append(f"SOCRATES candidate {c} -> HTTP {e.code}")
            if e.code in (403, 429) or e.code >= 500:
                break   # respect CelesTrak: stop on refusals
        except Exception as e:
            status["notes"].append(f"SOCRATES candidate {c} -> {e}")
        time.sleep(2)
    status["errors"].append("SOCRATES: no candidate URL returned CSV")
    return None


# ---------------------------------------------------------------- Launch Library mirror
def launches():
    base = "https://ll.thespacedevs.com/2.3.0/launches/"
    out = {}
    for name, q in (("launches-upcoming.json", "upcoming/?limit=60&mode=normal&hide_recent_previous=true"),
                    ("launches-previous.json", "previous/?limit=40&mode=normal")):
        try:
            code, body = get(base + q)
            if code == 200:
                save(name, body)
                out[name] = json.loads(body)
            else:
                status["errors"].append(f"Launch Library {name}: HTTP {code}")
        except Exception as e:
            status["errors"].append(f"Launch Library {name}: {e}")
        time.sleep(3)
    return out.get("launches-upcoming.json", {}).get("results", [])


# ---------------------------------------------------------------- sky events (same table as the app)
SHOWERS = [("QUA", "Quadrantids", 1, 4, 110), ("LYR", "Lyrids", 4, 22, 18), ("ETA", "Eta Aquariids", 5, 6, 50),
           ("SDA", "Southern Delta Aquariids", 7, 30, 25), ("PER", "Perseids", 8, 12, 100), ("DRA", "Draconids", 10, 8, 10),
           ("ORI", "Orionids", 10, 21, 20), ("STA", "Southern Taurids", 11, 5, 5), ("NTA", "Northern Taurids", 11, 12, 5),
           ("LEO", "Leonids", 11, 17, 15), ("GEM", "Geminids", 12, 14, 150), ("URS", "Ursids", 12, 22, 10)]
ECLIPSES = [("2027-02-06", "solar", "Annular", "S America, Antarctica, W & S Africa"),
            ("2027-02-20", "lunar", "Penumbral", "Americas, Europe, Africa, Asia"),
            ("2027-07-18", "lunar", "Penumbral", "E Africa, Asia, Australia, Pacific"),
            ("2027-08-02", "solar", "Total", "Africa, Europe, Middle East, W & S Asia; totality Spain, N Africa, Egypt, Arabia"),
            ("2027-08-17", "lunar", "Penumbral", "Pacific, Americas"),
            ("2028-01-12", "lunar", "Partial", "Americas, Europe, Africa"),
            ("2028-01-26", "solar", "Annular", "E N America, C & S America, W Europe, NW Africa"),
            ("2028-07-06", "lunar", "Partial", "Europe, Africa, Asia, Australia"),
            ("2028-07-22", "solar", "Total", "SE Asia, East Indies, Australia, New Zealand"),
            ("2028-12-31", "lunar", "Total", "Europe, Africa, Asia, Australia")]


def sky_events(days=120):
    today = dt.date.today()
    items = []
    for code, name, m, d, zhr in SHOWERS:
        for y in (today.year, today.year + 1):
            day = dt.date(y, m, d)
            if 0 <= (day - today).days <= days:
                items.append((f"event:met-{code}-{y}", f"{name} meteor shower peak around {day.isoformat()}, up to about {zhr} meteors per hour under dark skies (IMO)."))
    for date, kind, typ, region in ECLIPSES:
        day = dt.date.fromisoformat(date)
        if 0 <= (day - today).days <= days * 2:
            items.append((f"event:ecl-{date}", f"{typ} {kind} eclipse on {date}, visible from {region} (NASA Eclipse Web Site)."))
    return items


FAMOUS = [("obj:25544", "International Space Station (ISS), NORAD 25544, crewed station in ~420 km low Earth orbit, inclination 51.6°."),
          ("obj:48274", "Chinese space station Tiangong (core module Tianhe), NORAD 48274, ~390 km orbit, inclination 41.5°."),
          ("obj:20580", "Hubble Space Telescope, NORAD 20580, launched 1990, ~520 km orbit."),
          ("obj:44804", "Cartosat-3, NORAD 44804, ISRO high-resolution Earth-observation satellite launched 2019 on PSLV-C47, sun-synchronous orbit.")]


# ---------------------------------------------------------------- Gemini
def gemini(prompt, key, model, fast=True):
    url = f"https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent?key={urllib.parse.quote(key)}"
    cfg = {"temperature": 0.3, "responseMimeType": "application/json", "maxOutputTokens": 8192}
    if fast:   # short factual text: no long "thinking" (keeps each call to seconds)
        cfg["thinkingConfig"] = {"thinkingBudget": 0} if "2.5" in model else {"thinkingLevel": "low"}
    body = json.dumps({"contents": [{"role": "user", "parts": [{"text": prompt}]}], "generationConfig": cfg}).encode()
    req = urllib.request.Request(url, data=body, headers={"Content-Type": "application/json", "User-Agent": UA})
    try:
        with urllib.request.urlopen(req, timeout=90) as r:
            data = json.loads(r.read().decode())
    except urllib.error.HTTPError as e:
        if e.code == 400 and fast:
            return gemini(prompt, key, model, fast=False)
        raise
    text = data["candidates"][0]["content"]["parts"][0]["text"]
    return json.loads(text)


def pick_models(key):
    """Ask Google which models this key can use; prefer the newest 'flash' text models."""
    wanted = os.environ.get("GEMINI_MODEL", "").strip()
    found = []
    try:
        code, body = get("https://generativelanguage.googleapis.com/v1beta/models?pageSize=200&key=" + urllib.parse.quote(key))
        for m in json.loads(body).get("models", []):
            name = m.get("name", "").removeprefix("models/")
            if "generateContent" in m.get("supportedGenerationMethods", []) and "flash" in name and not any(
                    x in name for x in ("image", "tts", "audio", "live", "exp", "preview", "thinking", "8b")):
                found.append(name)
    except Exception as e:
        status["errors"].append(f"Gemini model list: {e}")
    def ver(n):
        import re
        v = re.findall(r"(\d+(?:\.\d+)?)", n)
        return (float(v[0]) if v else 0.0, "lite" not in n, -len(n))
    found = sorted(set(found), key=ver, reverse=True)
    out = ([wanted] if wanted else []) + found[:3]
    return out or ["gemini-2.5-flash"]


def explain_batch(batch, key, models):
    lang_list = ", ".join(f'"{k}" ({v})' for k, v in LANGS.items())
    facts = "\n".join(f'- id "{i}": {f}' for i, f in batch)
    prompt = (
        "You write short, friendly explainers for XCosmo, a satellite-tracking app for the general public.\n"
        "For EACH item below write 2-3 short sentences (max 60 words) explaining what it is and why it is interesting "
        "or what to look for. Use ONLY the facts given plus well-established general knowledge; never invent dates, "
        "numbers, names or outcomes. If unsure, stay general.\n"
        f"Write every explainer in these languages: {lang_list}.\n"
        'Return JSON: {"<id>": {"en": "...", "hi": "...", ...}, ...} with exactly the ids given.\n\nItems:\n' + facts)
    last = None
    for m in models:
        for attempt in range(2 if m == models[0] else 1):
            try:
                res = gemini(prompt, key, m)
                return {k: {l: str(v.get(l, "")).strip() for l in LANGS} for k, v in res.items() if isinstance(v, dict) and k in dict(batch)}
            except urllib.error.HTTPError as e:
                last = f"{m}: HTTP {e.code} {e.read()[:300]!r}"
                status["notes"].append("Gemini " + last)
                if e.code in (400, 404):
                    break
                time.sleep(15)
            except Exception as e:
                last = f"{m}: {e}"
                time.sleep(5)
    status["errors"].append("Gemini batch failed: " + str(last))
    return {}


def check_app_sources():
    """Same URLs the app calls — so problems show up in status.json."""
    d = (dt.date.today() - dt.timedelta(days=7)).isoformat()
    urls = {
        "jpl-cad": f"https://ssd-api.jpl.nasa.gov/cad.api?dist-max=0.05&date-min={d}&date-max=%2B60&sort=date&fullname=true&diameter=true",
        "jpl-sentry": "https://ssd-api.jpl.nasa.gov/sentry.api",
        "jpl-fireball": "https://ssd-api.jpl.nasa.gov/fireball.api?limit=25",
        "jpl-comets": "https://ssd-api.jpl.nasa.gov/sbdb_query.api?fields=full_name,q,e,tp,M1&sb-kind=c&sb-cdata=" + urllib.parse.quote('{"AND":["q|LT|1.6"]}'),
    }
    # The app also falls back to these copies (some Android versions reject JPL's certificate chain).
    names = {"jpl-cad": "deep-cad.json", "jpl-sentry": "deep-sentry.json", "jpl-fireball": "deep-fireball.json", "jpl-comets": "deep-comets.json"}
    for k, u in urls.items():
        try:
            code, body = get(u, timeout=60)
            status["notes"].append(f"{k}: HTTP {code} {body[:160]!r}")
            if code == 200:
                save(names[k], body)
            time.sleep(1)
        except urllib.error.HTTPError as e:
            status["errors"].append(f"{k}: HTTP {e.code} {e.read()[:200]!r}")
        except Exception as e:
            status["errors"].append(f"{k}: {e}")



# ---------------------------------------------------------------- CelesTrak mirror (fallback for the app)
GP_GROUPS = ["active", "stations", "visual", "last-30-days", "cosmos-1408-debris", "fengyun-1c-debris",
             "iridium-33-debris", "cosmos-2251-debris"]


def gp_mirror():
    """One request per group (CelesTrak policy: no more often than every 2 h). Falls back to the last published copy."""
    ids = set()
    ok = 0
    for g in GP_GROUPS:
        body = None
        try:
            code, text = get(f"https://celestrak.org/NORAD/elements/gp.php?GROUP={g}&FORMAT=csv", timeout=120)
            if code == 200 and text.startswith("OBJECT_NAME"):
                body = text
                ok += 1
            else:
                status["errors"].append(f"CelesTrak {g}: HTTP {code} {text[:60]!r}")
        except Exception as e:
            status["errors"].append(f"CelesTrak {g}: {e}")
        if body is None:
            try:
                code, text = get(LIVE + f"gp/{g}.csv", timeout=60)
                if code == 200 and text.startswith("OBJECT_NAME"):
                    body = text
                    status["notes"].append(f"gp {g}: kept previous copy")
            except Exception:
                pass
        if body is not None:
            os.makedirs(os.path.join(OUT, "gp"), exist_ok=True)
            with open(os.path.join(OUT, "gp", f"{g}.csv"), "w", encoding="utf-8") as f:
                f.write(body)
            hdr = body.split("\n", 1)[0].split(",")
            try:
                k = hdr.index("NORAD_CAT_ID")
                for line in body.splitlines()[1:]:
                    parts = line.split(",")
                    if len(parts) > k and parts[k].strip().isdigit():
                        ids.add(int(parts[k]))
            except ValueError:
                pass
        time.sleep(2)
    status["notes"].append(f"gp mirror: {ok}/{len(GP_GROUPS)} groups fresh, {len(ids)} objects")
    # slim SATCAT for those objects
    try:
        code, text = get("https://celestrak.org/pub/satcat.csv", timeout=180)
        if code != 200 or "NORAD_CAT_ID" not in text[:400]:
            raise RuntimeError(f"HTTP {code}")
        import csv, io
        rows = csv.DictReader(io.StringIO(text))
        cols = ["NORAD_CAT_ID", "OBJECT_TYPE", "OWNER", "LAUNCH_DATE", "LAUNCH_SITE", "DECAY_DATE", "OPS_STATUS_CODE", "RCS", "ORBIT_TYPE"]
        out = io.StringIO()
        w = csv.writer(out, lineterminator="\n")
        w.writerow(cols)
        n = 0
        for r in rows:
            try:
                nid = int(r.get("NORAD_CAT_ID", ""))
            except ValueError:
                continue
            if nid in ids:
                w.writerow([r.get(c, "") for c in cols])
                n += 1
        save("satcat-min.csv", out.getvalue())
        status["notes"].append(f"satcat-min: {n} rows")
    except Exception as e:
        status["errors"].append(f"SATCAT: {e}")
        try:
            code, text = get(LIVE + "satcat-min.csv", timeout=60)
            if code == 200 and text.startswith("NORAD_CAT_ID"):
                save("satcat-min.csv", text)
        except Exception:
            pass

def main():
    full = os.environ.get("FULL", "1") == "1"
    gp_mirror()
    check_app_sources()
    # 1. config
    prev_cfg = load_previous("config.json") or {}
    soc = probe_socrates() or prev_cfg.get("socratesUrl")
    save("config.json", {"generated": status["generated"], "socratesUrl": soc or "", "notice": prev_cfg.get("notice", "")})

    # 2. launches mirror
    upcoming = launches()

    # 3. explainers
    key = os.environ.get("GEMINI_API_KEY", "").strip() if full else ""
    prev = (load_previous("explainers.json") or {}).get("items", {})
    items = {}
    if not key:
        status["notes"].append("explainers kept from the last full run" if not full else "GEMINI_API_KEY not set — explainers not refreshed")
        old = load_previous("explainers.json")
        if old:
            save("explainers.json", old)
    else:
        models = pick_models(key)
        status["notes"].append("Gemini models to try: " + ", ".join(models))
        todo = []
        now = dt.datetime.now(dt.timezone.utc)
        for l in upcoming[:25]:
            try:
                net = dt.datetime.fromisoformat(l.get("net", "").replace("Z", "+00:00"))
            except Exception:
                continue
            if (net - now).days > 14:
                continue
            mission = l.get("mission") or {}
            orbit = (mission.get("orbit") or {}).get("name", "")
            prov = (l.get("launch_service_provider") or {}).get("name", "")
            rocket = ((l.get("rocket") or {}).get("configuration") or {}).get("full_name", "")
            pad = ((l.get("pad") or {}).get("location") or {}).get("name", "")
            desc = (mission.get("description") or "")[:600]
            todo.append((f"launch:{l.get('id')}", f"Launch '{l.get('name')}' by {prov} on {rocket} from {pad}, NET {l.get('net')} UTC, "
                                                 f"target orbit {orbit}. Mission description (Launch Library 2): {desc}"))
        todo += sky_events() + FAMOUS
        # reuse yesterday's text for items whose facts did not change
        prev_facts = (load_previous("explainers.json") or {}).get("facts", {})
        fresh = [(i, f) for i, f in todo if not (i in prev and prev_facts.get(i) == f)]
        for i, f in todo:
            if i in prev and prev_facts.get(i) == f:
                items[i] = prev[i]
        t_start = time.time()
        for b in range(0, len(fresh), 3):
            if time.time() - t_start > 15 * 60:
                status["errors"].append("explainers: time budget used, rest tomorrow")
                break
            items.update(explain_batch(fresh[b:b + 3], key, models))
            time.sleep(4)
        save("explainers.json", {"generated": status["generated"], "items": items, "facts": {i: f for i, f in todo if i in items}})
        status["notes"].append(f"explainers: {len(items)} items ({len(fresh)} new)")
    # for the app's System health: when explainers were last refreshed by a full run (carried over by mirror-only runs)
    status["run"] = "full" if key else "mirror"
    status["last_full"] = status["generated"] if key else ((load_previous("status.json") or {}).get("last_full") or "")
    save("status.json", status)
    print(json.dumps(status, indent=1))


if __name__ == "__main__":
    main()
    sys.exit(0)
