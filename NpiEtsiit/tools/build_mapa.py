#!/usr/bin/env python3
"""Convierte mapa_interior.txt (nodos = fotos, conexiones entre ellos) en el bloque "graph"
de content.json. NO toca nada más de content.json (rutas de autobús/metro incluidas).

Uso (desde la raíz del proyecto):
    python3 tools/build_mapa.py                       # lee mapa_interior.txt y actualiza content.json
    python3 tools/build_mapa.py --dry                 # solo comprueba y enseña el resumen
    python3 tools/build_mapa.py --mapa otro.txt --content otro.json

Formato: ver la cabecera de mapa_interior.txt.
"""
import argparse, collections, json, os, re, sys

TIPOS = {"andar": "walk", "walk": "walk", "escalera": "stairs", "stairs": "stairs",
         "ascensor": "elevator", "elevator": "elevator", "rampa": "ramp", "ramp": "ramp"}
SECCIONES = {"NODOS", "CONEXIONES", "DESTINOS", "ENTRADAS"}
ID = r"[a-z0-9_]+"


def zona(txt, err, ctx):
    """'x,y,w,h' o 'circulo:x,y,r' -> dict de highlight (fracciones 0..1)."""
    txt = txt.strip()
    if txt in ("", "-"):
        return None
    try:
        if txt.lower().startswith(("circulo:", "círculo:", "circle:")):
            x, y, r = [float(v) for v in txt.split(":", 1)[1].split(",")]
            h = {"x": round(x - r, 4), "y": round(y - r, 4), "w": round(2 * r, 4), "h": round(2 * r, 4), "shape": "circle"}
        else:
            x, y, w, hh = [float(v) for v in txt.split(",")]
            h = {"x": x, "y": y, "w": w, "h": hh, "shape": "rect"}
    except ValueError:
        err.append("%s: zona no válida '%s' (usa x,y,w,h o circulo:x,y,r)" % (ctx, txt))
        return None
    if not (0 <= h["x"] <= 1 and 0 <= h["y"] <= 1 and h["w"] > 0 and h["h"] > 0
            and h["x"] + h["w"] <= 1.0001 and h["y"] + h["h"] <= 1.0001):
        err.append("%s: la zona se sale de la foto (valores de 0 a 1): %s" % (ctx, txt))
    return h


def nombre(txt):
    partes = [p.strip() for p in txt.split("/")]
    d = {"es": partes[0]}
    if len(partes) > 1 and partes[1]:
        d["en"] = partes[1]
    return d


def leer(path):
    seccion = None
    out = {s: [] for s in SECCIONES}
    for n, linea in enumerate(open(path, encoding="utf-8"), 1):
        linea = linea.rstrip("\n").strip()
        if not linea or linea.startswith("#"):
            continue
        m = re.match(r"^\[(\w+)\]$", linea)
        if m:
            seccion = m.group(1).upper()
            if seccion not in SECCIONES:
                raise SystemExit("línea %d: sección desconocida [%s]" % (n, m.group(1)))
            continue
        if seccion is None:
            raise SystemExit("línea %d: falta una sección ([NODOS], [CONEXIONES]...) antes de esta línea" % n)
        out[seccion].append((n, linea))
    return out


def fotos_disponibles(proyecto):
    fotos = set()
    for d in os.listdir(os.path.join(proyecto, "app/src/main/res")):
        if d.startswith("drawable"):
            for f in os.listdir(os.path.join(proyecto, "app/src/main/res", d)):
                fotos.add(os.path.splitext(f)[0])
    return fotos


def construir(mapa, content, proyecto):
    err, warn = [], []
    lugares = {p["id"] for p in content.get("places", [])}
    fotos = fotos_disponibles(proyecto)
    plantas = {f["id"] for f in content.get("floors", [])}

    nodos = collections.OrderedDict()
    for n, l in mapa["NODOS"]:
        m = re.match(r"^(%s)\s*=\s*([\w]+)\s*\|\s*(-?\d+)\s*\|\s*(.+)$" % ID, l)
        if not m:
            err.append("línea %d: nodo no válido (id = foto | planta | nombre): %s" % (n, l))
            continue
        nid, foto, planta, nom = m.group(1), m.group(2), int(m.group(3)), m.group(4)
        if nid in nodos:
            err.append("línea %d: el nodo '%s' está repetido" % (n, nid))
        if foto not in fotos:
            err.append("línea %d: la foto '%s' no existe en res/drawable*" % (n, foto))
        if plantas and planta not in plantas:
            err.append("línea %d: la planta %d no existe" % (n, planta))
        nodos[nid] = {"id": nid, "photo": foto, "floor": planta, "name": nombre(nom)}
    usadas = collections.Counter(v["photo"] for v in nodos.values())
    for f, k in usadas.items():
        if k > 1:
            warn.append("la foto '%s' se usa en %d nodos (¿es a propósito?)" % (f, k))

    aristas = collections.OrderedDict()   # (from,to,type) -> edge ; las explícitas mandan sobre las de "<->"
    explicitas = set()
    patron = re.compile(r"^(%s)\s*(<->|->)\s*(%s)\s*(?:\[(\w+)\])?\s*(?:coste\s*=\s*(\d+))?\s*$" % (ID, ID))
    for n, l in mapa["CONEXIONES"]:
        partes = [p.strip() for p in l.split("|")]
        cab = partes[0]
        # "coste=N" puede ir también al final de la línea
        extra = re.search(r"coste\s*=\s*(\d+)\s*$", partes[-1])
        if extra and len(partes) > 1:
            partes[-1] = partes[-1][:extra.start()].strip()
        m = patron.match(cab)
        if not m:
            err.append("línea %d: conexión no válida (A -> B [tipo] | texto es | texto en | zona): %s" % (n, l))
            continue
        a, flecha, b, tipo, coste = m.groups()
        if extra and coste is None:
            coste = extra.group(1)
        tipo = (tipo or "andar").lower()
        if tipo not in TIPOS:
            err.append("línea %d: tipo '%s' desconocido (andar, escalera, ascensor, rampa)" % (n, tipo))
            continue
        for x in (a, b):
            if x not in nodos:
                err.append("línea %d: el nodo '%s' no está en [NODOS]" % (n, x))
        if a == b:
            err.append("línea %d: una conexión no puede ir de un nodo a sí mismo" % n)
        texto = {}
        if len(partes) > 1 and partes[1] not in ("", "-"):
            texto["es"] = partes[1]
        if len(partes) > 2 and partes[2] not in ("", "-"):
            texto["en"] = partes[2]
        hl = zona(partes[3], err, "línea %d" % n) if len(partes) > 3 else None
        e = {"from": a, "to": b, "type": TIPOS[tipo]}
        if coste:
            e["cost"] = int(coste)
        if texto:
            e["text"] = texto
        if hl:
            e["highlight"] = hl
        key = (a, b, TIPOS[tipo])
        if flecha == "->":
            if key in explicitas:
                warn.append("línea %d: la conexión %s -> %s [%s] está repetida; manda la última" % (n, a, b, tipo))
            aristas[key] = e
            explicitas.add(key)
        else:   # "<->": ida (con el texto) y vuelta sin texto; la vuelta no pisa una explícita
            if key in explicitas:
                warn.append("línea %d: la conexión %s -> %s [%s] está repetida; manda la última" % (n, a, b, tipo))
            aristas[key] = e
            explicitas.add(key)
            back = {"from": b, "to": a, "type": TIPOS[tipo]}
            if coste:
                back["cost"] = int(coste)
            rk = (b, a, TIPOS[tipo])
            if rk not in explicitas:
                aristas[rk] = back

    dest = collections.OrderedDict()
    for n, l in mapa["DESTINOS"]:
        m = re.match(r"^(%s)\s*=\s*(%s)$" % (ID, ID), l)
        if not m:
            err.append("línea %d: destino no válido (lugar = nodo): %s" % (n, l))
            continue
        lugar, nodo = m.groups()
        if lugar not in lugares:
            err.append("línea %d: el lugar '%s' no existe en content.json (places)" % (n, lugar))
        if nodo not in nodos:
            err.append("línea %d: el nodo '%s' no está en [NODOS]" % (n, nodo))
        dest[lugar] = nodo

    entradas = {}
    for n, l in mapa["ENTRADAS"]:
        m = re.match(r"^(\w+)\s*=\s*(%s)$" % ID, l)
        if not m:
            err.append("línea %d: entrada no válida (fuera = nodo): %s" % (n, l))
            continue
        clave, nodo = m.groups()
        if clave != "fuera":
            warn.append("línea %d: solo se usa la entrada 'fuera'; '%s' se ignora" % (n, clave))
            continue
        if nodo not in nodos:
            err.append("línea %d: el nodo '%s' no está en [NODOS]" % (n, nodo))
        entradas["outside"] = nodo

    graph = {"nodes": list(nodos.values()), "edges": list(aristas.values()), "dest": dest, "entries": entradas}
    comprobar_alcance(graph, warn)
    return graph, err, warn


def alcanzables(aristas, origen, sin_escaleras):
    ady = collections.defaultdict(list)
    for e in aristas:
        if sin_escaleras and e["type"] == "stairs":
            continue
        ady[e["from"]].append(e["to"])
    vistos, cola = {origen}, [origen]
    while cola:
        for v in ady[cola.pop()]:
            if v not in vistos:
                vistos.add(v)
                cola.append(v)
    return vistos


def comprobar_alcance(graph, warn):
    entrada = graph["entries"].get("outside")
    if not entrada:
        warn.append("no hay [ENTRADAS] fuera = ...: las rutas desde 'la entrada' no podrán calcularse")
        return
    normal = alcanzables(graph["edges"], entrada, False)
    sin = alcanzables(graph["edges"], entrada, True)
    for lugar, nodo in graph["dest"].items():
        if nodo not in normal:
            warn.append("desde la entrada no se llega a '%s' (nodo %s): falta una conexión" % (lugar, nodo))
        elif nodo not in sin:
            warn.append("'%s' solo se alcanza por escaleras (no habrá ruta sin escaleras)" % lugar)
    destinos = set(graph["dest"].values())
    for nid in [n["id"] for n in graph["nodes"]]:
        if nid not in normal and nid not in destinos:
            warn.append("el nodo '%s' no es alcanzable desde la entrada" % nid)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--mapa", default="mapa_interior.txt")
    ap.add_argument("--content", default="app/src/main/assets/content.json")
    ap.add_argument("--dry", action="store_true", help="solo comprobar, no escribir")
    a = ap.parse_args()
    proyecto = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    content = json.load(open(a.content, encoding="utf-8"))
    graph, err, warn = construir(leer(a.mapa), content, proyecto)
    for w in warn:
        print("AVISO:", w)
    for e in err:
        print("ERROR:", e)
    tipos = collections.Counter(e["type"] for e in graph["edges"])
    sin_texto = sum(1 for e in graph["edges"] if "text" not in e)
    print("%d nodos, %d conexiones (%s), %d sin texto propio, %d destinos, entrada: %s"
          % (len(graph["nodes"]), len(graph["edges"]), ", ".join("%s %d" % kv for kv in sorted(tipos.items())),
             sin_texto, len(graph["dest"]), graph["entries"].get("outside", "-")))
    print("%d errores, %d avisos" % (len(err), len(warn)))
    if err:
        sys.exit(1)
    if a.dry:
        return
    content["graph"] = graph
    with open(a.content, "w", encoding="utf-8") as f:
        json.dump(content, f, ensure_ascii=False, indent=2)
        f.write("\n")
    print("content.json actualizado (solo el bloque graph).")


if __name__ == "__main__":
    main()
