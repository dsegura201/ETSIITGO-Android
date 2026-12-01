#!/usr/bin/env python3
"""Genera códigos QR para la app ETSIIT Go (necesita:  pip install qrcode pillow).

  python3 tools/make_qrs.py friend "David" color=Azul movie=Matrix [--out qr_amigo.png]   (valores = opciones del desplegable)
      QR personal de prueba (el mismo formato que genera la app en «Mi QR»), para probar el
      escaneo de amigos en el emulador sin dos móviles. Claves: color movie series music food
      sport hobby game book subject anime place.
"""
import argparse, base64, json, os, random, sys

from PIL import Image, ImageDraw, ImageFont

try:
    import qrcode
except ImportError:      # alternativa: OpenCV (pip install opencv-contrib-python)
    qrcode = None

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CONTENT_DEFAULT = os.path.join(ROOT, "app/src/main/assets/content.json")
CONTENT = os.environ.get("CONTENT", CONTENT_DEFAULT)
FRIEND_PREFIX = "ETSIIT-F2|"
CODES = "cmsufphgbanl"      # una letra por categoría (mismo orden que KEYS)
KEYS = "color movie series music food sport hobby game book subject anime place".split()


def make_png(text, path, caption=None, box=14):
    if qrcode is not None:
        qr = qrcode.QRCode(error_correction=qrcode.constants.ERROR_CORRECT_M, box_size=box, border=3)
        qr.add_data(text)
        qr.make(fit=True)
        img = qr.make_image(fill_color="black", back_color="white").convert("RGB")
    else:
        import cv2
        import numpy as np
        enc = cv2.QRCodeEncoder_create()
        m = enc.encode(text)                      # módulos en gris, con borde
        m = cv2.copyMakeBorder(m, 3, 3, 3, 3, cv2.BORDER_CONSTANT, value=255)
        k = max(1, 700 // m.shape[0])             # ~700 px, módulos de tamaño entero
        m = cv2.resize(m, None, fx=k, fy=k, interpolation=cv2.INTER_NEAREST)
        img = Image.fromarray(np.uint8(m)).convert("RGB")
    if caption:
        try:
            font = ImageFont.truetype("DejaVuSans-Bold.ttf", 34)
        except OSError:
            font = ImageFont.load_default()
        canvas = Image.new("RGB", (img.width, img.height + 70), "white")
        canvas.paste(img, (0, 0))
        d = ImageDraw.Draw(canvas)
        w = d.textlength(caption, font=font)
        d.text(((img.width - w) / 2, img.height + 10), caption, fill="black", font=font)
        img = canvas
    img.save(path)


def options_es(key):
    """Opciones del desplegable de una categoría (las de res/values-es/strings.xml, en su orden)."""
    import xml.etree.ElementTree as ET
    root = ET.parse(os.path.join(ROOT, "app/src/main/res/values-es/strings.xml")).getroot()
    for arr in root.iter("string-array"):
        if arr.get("name") == "fav_opts_" + key:
            return [(i.text or "").replace("\\'", "'") for i in arr.iter("item")]
    sys.exit("categoría desconocida: " + key)


def friend_payload(name, items, uid=None):
    """Mismo formato corto que genera la app:  ETSIIT-F2|<id>|<nombre>|<c><n>|...  (n = nº de opción)."""
    uid = uid or "".join(random.choice("0123456789abcdef") for _ in range(8))
    parts = [FRIEND_PREFIX + uid, name.replace("|", " ").strip()[:20].strip()]
    for k, v in items:
        opts = options_es(k)
        match = [i for i, o in enumerate(opts) if o.lower() == v.lower()]
        if not match:
            sys.exit("opción no válida para %s: %r. Opciones: %s" % (k, v, ", ".join(opts)))
        parts.append(CODES[KEYS.index(k)] + "0123456789abcdefghijklmnopqrstuvwxyz"[match[0]])
    return "|".join(parts)


def friend(args):
    items = []
    for kv in args.items:
        k, _, v = kv.partition("=")
        if k not in KEYS or not v:
            sys.exit("dato no válido: %r (clave entre %s)" % (kv, ", ".join(KEYS)))
        items.append((k, v))
    text = friend_payload(args.name, items, args.id)
    make_png(text, args.out)
    print(args.out, "->", text)


if __name__ == "__main__":
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="cmd", required=True)
    f = sub.add_parser("friend"); f.add_argument("name"); f.add_argument("items", nargs="*")
    f.add_argument("--id"); f.add_argument("--out", default="qr_amigo.png"); f.set_defaults(fn=friend)
    a = ap.parse_args(); a.fn(a)
