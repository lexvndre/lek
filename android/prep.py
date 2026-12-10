"""Monta os assets do APK a partir de jornada/index.html: fontes locais, sem manifest web."""
import os, re, shutil

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "build", "assets")
os.makedirs(os.path.join(OUT, "fonts"), exist_ok=True)

FONTS = [
    ("Fraunces", "normal", 400, "fraunces-latin-400-normal.woff2"),
    ("Fraunces", "normal", 600, "fraunces-latin-600-normal.woff2"),
    ("Fraunces", "italic", 400, "fraunces-latin-400-italic.woff2"),
    ("Fraunces", "italic", 600, "fraunces-latin-600-italic.woff2"),
    ("Inter Tight", "normal", 400, "inter-tight-latin-400-normal.woff2"),
    ("Inter Tight", "normal", 500, "inter-tight-latin-500-normal.woff2"),
    ("Inter Tight", "normal", 600, "inter-tight-latin-600-normal.woff2"),
    ("Inter Tight", "normal", 700, "inter-tight-latin-700-normal.woff2"),
]
css = "".join(
    f'@font-face{{font-family:"{f}";font-style:{st};font-weight:{wt};font-display:swap;src:url(fonts/{fn}) format("woff2")}}'
    for f, st, wt, fn in FONTS
)
for *_, fn in FONTS:
    shutil.copy(os.path.join(ROOT, "android", "fonts", fn), os.path.join(OUT, "fonts", fn))

html = open(os.path.join(ROOT, "jornada", "index.html"), encoding="utf-8").read()
html = re.sub(r'<link rel="preconnect"[^>]*>\s*', "", html)
html, n = re.subn(r'<link href="https://fonts\.googleapis\.com[^>]*>', "<style>" + css + "</style>", html)
assert n == 1, "link das fontes não encontrado"
html = re.sub(r'<link rel="(manifest|icon|apple-touch-icon)"[^>]*>\s*', "", html)
open(os.path.join(OUT, "index.html"), "w", encoding="utf-8").write(html)
print("assets prontos:", len(html), "bytes")
