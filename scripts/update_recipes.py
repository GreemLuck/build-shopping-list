#!/usr/bin/env python3
"""Regenerate src/main/resources/com/buildshoppinglist/recipes.json from the OSRS Wiki recipe bucket.

Usage: python3 scripts/update_recipes.py
"""
import json
import pathlib
import urllib.parse
import urllib.request

API = "https://oldschool.runescape.wiki/api.php"
SKILLS = ("Construction", "Sailing")
OUT = pathlib.Path(__file__).resolve().parent.parent / "src/main/resources/com/buildshoppinglist/recipes.json"


def fetch(offset):
    q = ("bucket('recipe').select('page_name','production_json')"
         f".limit(5000).offset({offset}).run()")
    url = API + "?" + urllib.parse.urlencode({"action": "bucket", "format": "json", "query": q})
    req = urllib.request.Request(url, headers={"User-Agent": "build-shopping-list recipe updater"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return json.load(r).get("bucket", [])


rows, off = [], 0
while True:
    page = fetch(off)
    rows += page
    if len(page) < 5000:
        break
    off += 5000

out = {}
for r in rows:
    p = json.loads(r["production_json"])
    skills = p.get("skills") or []
    skill = next((s for s in skills if s.get("name") in SKILLS), None)
    mats = [{"name": m["name"], "qty": int(float(m.get("quantity") or 1))}
            for m in (p.get("materials") or []) if m.get("name")]
    if not skill or not mats:
        continue
    name = (p.get("output") or {}).get("name") or r["page_name"]
    out.setdefault((name.lower(), skill["name"]), {
        "name": name, "skill": skill["name"],
        "level": int(float(skill.get("level") or 0)), "materials": mats})

recipes = sorted(out.values(), key=lambda r: (r["skill"], r["level"], r["name"]))
OUT.write_text("[\n" + ",\n".join(json.dumps(r, separators=(",", ":")) for r in recipes) + "\n]\n")
print(f"Wrote {len(recipes)} recipes to {OUT}")
