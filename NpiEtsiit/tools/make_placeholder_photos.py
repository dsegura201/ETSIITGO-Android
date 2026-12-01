#!/usr/bin/env python3
"""
Genera fotos PROVISIONALES para cada paso de las rutas de content.json, de modo que la app
se pueda probar sin haber hecho todavía las fotos reales. Cada imagen muestra un pasillo
dibujado, el texto del paso y la zona resaltada donde irá la puerta / escalera.

Uso:   python3 tools/make_placeholder_photos.py
Requiere Pillow (pip install pillow).

IMPORTANTE: las fotos reales deben llamarse igual (por ejemplo step_hall_1.jpg), ir en
app/src/main/res/drawable-nodpi/ y sustituir a las provisionales. No hace falta cambiar código.
Si una foto tiene varias puertas, usa UNA foto y define varias zonas ("highlight") en
content.json, una por paso.
"""
import json
import os
import sys

from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CONTENT = os.path.join(ROOT, "app/src/main/assets/content.json")
OUT = os.path.join(ROOT, "app/src/main/res/drawable-nodpi")
W, H = 1024, 768


def font(size):
    try:
        return ImageFont.load_default(size=size)
    except TypeError:  # Pillow antiguo
        return ImageFont.load_default()


def wrap(draw, text, fnt, max_width):
    lines, line = [], ""
    for word in text.split():
        test = (line + " " + word).strip()
        if draw.textlength(test, font=fnt) <= max_width:
            line = test
        else:
            lines.append(line)
            line = word
    if line:
        lines.append(line)
    return lines


def make(photo, text, highlight, seed):
    palette = [(120, 144, 156), (141, 110, 99), (129, 150, 120), (149, 133, 168), (160, 140, 100)]
    base = palette[seed % len(palette)]
    img = Image.new("RGB", (W, H), base)
    d = ImageDraw.Draw(img)
    # Pasillo en perspectiva muy simple
    d.polygon([(0, H), (W, H), (W * 0.7, H * 0.55), (W * 0.3, H * 0.55)], fill=(200, 200, 205))
    d.polygon([(0, 0), (W * 0.3, H * 0.55), (0, H)], fill=tuple(int(c * 0.8) for c in base))
    d.polygon([(W, 0), (W * 0.7, H * 0.55), (W, H)], fill=tuple(int(c * 0.8) for c in base))
    d.rectangle([W * 0.3, H * 0.2, W * 0.7, H * 0.55], fill=tuple(int(c * 0.9) for c in base))
    # Puerta / escalera en la zona resaltada (solo para que se vea el efecto)
    if highlight:
        x, y, w, h = (highlight[k] for k in ("x", "y", "w", "h"))
        d.rectangle([x * W, y * H, (x + w) * W, (y + h) * H], fill=(90, 62, 40), outline=(40, 25, 10), width=6)
    # Texto
    d.rectangle([0, 0, W, 110], fill=(0, 0, 0))
    d.text((24, 14), "FOTO PROVISIONAL / PLACEHOLDER", fill=(255, 193, 7), font=font(34))
    d.text((24, 62), photo + ".jpg  ->  sustituir por la foto real", fill=(255, 255, 255), font=font(26))
    fnt = font(34)
    lines = wrap(d, text, fnt, W - 80)
    top = H - 30 - 46 * len(lines)
    d.rectangle([0, top - 16, W, H], fill=(0, 0, 0))
    for i, line in enumerate(lines):
        d.text((40, top + 46 * i), line, fill=(255, 255, 255), font=fnt)
    img.save(os.path.join(OUT, photo + ".jpg"), quality=72)


def main():
    with open(CONTENT, encoding="utf-8") as f:
        content = json.load(f)
    os.makedirs(OUT, exist_ok=True)
    count = 0
    for r_index, route in enumerate(content["routes"]):
        for key in ("steps", "stepsStepFree"):
            for s_index, step in enumerate(route.get(key, [])):
                target = os.path.join(OUT, step["photo"] + ".jpg")
                if os.path.exists(target) and "--force" not in sys.argv:
                    continue  # no pisar fotos reales
                make(step["photo"], step["text"].get("en", ""), step.get("highlight"), r_index + s_index)
                count += 1
    # Imagen que se muestra si falta alguna foto
    if not os.path.exists(os.path.join(OUT, "photo_missing.jpg")) or "--force" in sys.argv:
        make("photo_missing", "Photo not found / Foto no encontrada", None, 0)
        count += 1
    print("Fotos provisionales generadas:", count)


if __name__ == "__main__":
    main()
