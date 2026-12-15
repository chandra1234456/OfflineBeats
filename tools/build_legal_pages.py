"""Builds docs/privacy.html, docs/terms.html and docs/index.html from the texts the app ships
(app/src/main/assets/legal/*.txt), so the website and the app always say the same thing.

Run from the project folder after editing the texts:   python tools/build_legal_pages.py
Then commit and push; GitHub Pages serves the docs/ folder.
"""
import html
import os
import re

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LEGAL = os.path.join(ROOT, "app", "src", "main", "assets", "legal")
DOCS = os.path.join(ROOT, "docs")
APPINFO = os.path.join(ROOT, "app", "src", "main", "java", "com", "chandra", "offlinebeats", "AppInfo.kt")


def const(name):
    m = re.search(name + r'\s*=\s*"([^"]*)"', open(APPINFO, encoding="utf-8").read())
    return m.group(1) if m else ""


EMAIL = const("DEVELOPER_EMAIL")
DEVELOPER = const("DEVELOPER_NAME")
UPDATED = const("LAST_UPDATED")

CSS = """
:root{--bg:#0e1113;--card:#171b1e;--text:#e9eef0;--muted:#9aa6ab;--accent:#22c3b5}
@media (prefers-color-scheme:light){:root{--bg:#f6f8f8;--card:#fff;--text:#14181a;--muted:#5d686c;--accent:#0f8f84}}
*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--text);
font:16px/1.65 system-ui,-apple-system,"Segoe UI",Roboto,"Noto Sans",sans-serif}
main{max-width:760px;margin:0 auto;padding:40px 20px 64px}
.brand{color:var(--accent);font-weight:800;letter-spacing:.02em;text-decoration:none}
h1{font-size:2rem;line-height:1.2;margin:.4em 0 .2em}
.meta{color:var(--muted);font-size:.9rem;margin-bottom:28px}
section{background:var(--card);border-radius:14px;padding:18px 20px;margin:14px 0}
h2{font-size:1.1rem;margin:0 0 6px}p{margin:.4em 0;white-space:pre-line}
a{color:var(--accent)}footer{color:var(--muted);font-size:.85rem;margin-top:32px}
nav a{margin-right:18px}
"""


def linkify(text):
    out = html.escape(text)
    out = re.sub(r"(https?://[^\s<]+)", r'<a href="\1">\1</a>', out)
    return re.sub(r"([\w.+-]+@[\w-]+\.[\w.]+)", r'<a href="mailto:\1">\1</a>', out)


def page(title, body, desc):
    return f"""<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>{html.escape(title)} – OfflineBeats</title>
<meta name="description" content="{html.escape(desc)}">
<style>{CSS}</style></head>
<body><main>
<a class="brand" href="index.html">OfflineBeats</a>
{body}
<footer>OfflineBeats by {html.escape(DEVELOPER)} · <a href="mailto:{EMAIL}">{EMAIL}</a><br>
<nav><a href="privacy.html">Privacy Policy</a><a href="terms.html">Terms &amp; Conditions</a></nav></footer>
</main></body></html>
"""


def legal(src, out, title, desc):
    text = open(os.path.join(LEGAL, src), encoding="utf-8").read().replace("{email}", EMAIL)
    sections = []
    for block in re.split(r"(?m)^# ", text):
        if not block.strip():
            continue
        head, _, rest = block.partition("\n")
        sections.append(f"<section><h2>{html.escape(head.strip())}</h2><p>{linkify(rest.strip())}</p></section>")
    body = f"<h1>{title}</h1><div class=\"meta\">Last updated: {html.escape(UPDATED)}</div>" + "\n".join(sections)
    open(os.path.join(DOCS, out), "w", encoding="utf-8", newline="\n").write(page(title, body, desc))


os.makedirs(DOCS, exist_ok=True)
legal("privacy.txt", "privacy.html", "Privacy Policy", "OfflineBeats collects no personal data. The app has no internet permission.")
legal("terms.txt", "terms.html", "Terms &amp; Conditions", "Terms and conditions for using the OfflineBeats music player.")
index = """<h1>OfflineBeats</h1><div class="meta">A 100% offline music player for Android.</div>
<section><p>OfflineBeats plays the songs already on your phone. No internet permission, no accounts, no ads, no tracking.</p></section>
<section><h2>Legal</h2><p><a href="privacy.html">Privacy Policy</a>
<a href="terms.html">Terms &amp; Conditions</a></p></section>"""
open(os.path.join(DOCS, "index.html"), "w", encoding="utf-8", newline="\n").write(page("OfflineBeats", index, "OfflineBeats, an offline music player for Android."))
print("Wrote docs/index.html, docs/privacy.html, docs/terms.html")
