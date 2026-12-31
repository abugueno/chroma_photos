"""Genera el icono adaptable y los gráficos de Google Play. Necesita Pillow y shapely.

    python3 tools/icon.py
"""
from math import pi, sin
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont
from shapely.geometry import MultiPolygon, Point, Polygon, box

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app/src/main/res"
STORE = ROOT / "fastlane/metadata/android/es-ES/images"
INK, SKY, SUN, HILL, SAND = "#101113", "#e27045", "#ffe8b6", "#264b53", "#ecb45e"


def rounded(x0, y0, x1, y1, r):
    return box(x0 + r, y0 + r, x1 - r, y1 - r).buffer(r, quad_segs=8)


def wave(left, right, bottom, base, height, length, phase):
    steps = 90
    xs = [left + (right - left) * i / steps for i in range(steps + 1)]
    top = [(x, base + height * sin(2 * pi * (x - left) / length + phase)) for x in xs]
    return Polygon([(left, bottom), *top, (right, bottom)])


def spread(panels, l, t, r, b, sun, scale=1.0):
    """Un único paisaje que continúa de una página a la siguiente."""
    h = b - t
    far = wave(l, r, b, t + h * .56, h * .13, 40 * scale, 2.5)
    near = wave(l, r, b, t + h * .76, h * .11, 48 * scale, .3)
    disc = Point(*sun[:2]).buffer(sun[2], quad_segs=16)
    result = []
    for p in panels:
        result += [(p.difference(disc).difference(far).difference(near), SKY),
                   (p.intersection(disc).difference(far).difference(near), SUN),
                   (p.intersection(far).difference(near), HILL), (p.intersection(near), SAND)]
    return [(s, c) for s, c in result if not s.is_empty]


def polygons(shape):
    return [g for g in (shape.geoms if hasattr(shape, "geoms") else [shape]) if isinstance(g, Polygon) and g.area > .01]


def vector(layers, name):
    # Rellena por debajo de cada unión para que no aparezcan líneas finas al suavizar los bordes.
    out = ['<vector xmlns:android="http://schemas.android.com/apk/res/android"',
           '    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">']
    for shape, color, alpha in layers:
        data = "".join("M" + "L".join(f"{x:.2f},{y:.2f}" for x, y in ring.coords[:-1]) + "Z"
                       for g in polygons(shape.simplify(.02)) for ring in (g.exterior, *g.interiors))
        extra = f' android:fillAlpha="{alpha}"' if alpha < 1 else ""
        out.append(f'    <path android:fillColor="{color}"{extra} android:fillType="evenOdd" android:pathData="{data}" />')
    (RES / f"drawable/{name}.xml").write_text("\n".join([*out, "</vector>", ""]))


def stacked(panels, *args, **kw):
    """Las mismas capas, solapadas: cielo completo, sol, colinas."""
    flat = spread(panels, *args, **kw)
    merged = {c: MultiPolygon([g for s, k in flat if k == c for g in polygons(s)]) for c in (SUN, HILL, SAND)}
    whole = MultiPolygon([g for p in panels for g in polygons(p)])
    return [(whole, SKY), (merged[SUN], SUN), (merged[HILL], HILL), (merged[SAND], SAND)]


def paint(size, unit, dx, dy, layers, background=INK, k=4):
    image = Image.new("RGB", (size[0] * k, size[1] * k), background)
    draw = ImageDraw.Draw(image)
    for shape, color in layers:
        for g in polygons(shape):
            draw.polygon([((x * unit + dx) * k, (y * unit + dy) * k) for x, y in g.exterior.coords], fill=color)
    return image.resize(size, Image.LANCZOS)


# Tres páginas dentro del círculo seguro de 66 dp.
pages = [rounded(30, 37, 45, 71, 3), rounded(46.5, 32, 61.5, 76, 3), rounded(63, 37, 78, 71, 3)]
art = dict(l=30, t=32, r=78, b=76, sun=(62.2, 46.5, 7.2))
icon = stacked(pages, **art)
vector([(s, c, 1) for s, c in icon], "ic_launcher_foreground")
flat = spread(pages, **art)
vector([(s, "#ffffff", {SKY: .35, SUN: 1, HILL: .6, SAND: 1}[c]) for s, c in flat], "ic_launcher_monochrome")

STORE.mkdir(parents=True, exist_ok=True)
unit = 512 / 72
store_icon = paint((512, 512), unit, -18 * unit, -18 * unit, icon).convert("RGBA")

wide = [rounded(x, 8 + (0 if i % 2 else 5), x + 24, 58 - (0 if i % 2 else 5), 3) for i, x in enumerate((62, 88, 114, 140))]
font = next((f for f in ("/usr/share/fonts/google-noto-vf/NotoSans[wght].ttf", "/System/Library/Fonts/HelveticaNeue.ttc") if Path(f).exists()), None)


def face(size, weight):
    f = ImageFont.truetype(font, size) if font else ImageFont.load_default(size)
    if font and font.endswith("[wght].ttf"):
        f.set_variation_by_axes([weight])
    return f


for language, lines in {
    "es-ES": ("Carruseles que", "fluyen de foto a foto"),
    "en-US": ("Carousels that flow", "from photo to photo"),
}.items():
    feature = paint((1024, 500), 1024 / 160, 0, 41, stacked(wide, 62, 8, 164, 58, (113, 25, 8.5), 1.9))
    draw = ImageDraw.Draw(feature)
    draw.text((52, 172), "CHROMA", "#ffffff", face(72, 900))
    draw.text((54, 268), lines[0], "#ffffff", face(33, 500))
    draw.text((54, 310), lines[1], "#ffffff", face(33, 500))
    images = STORE.parents[1] / language / "images"
    images.mkdir(parents=True, exist_ok=True)
    store_icon.save(images / "icon.png")
    feature.save(images / "featureGraphic.png")
