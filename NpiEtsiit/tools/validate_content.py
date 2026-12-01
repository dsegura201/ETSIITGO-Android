#!/usr/bin/env python3
"""
Valida app/src/main/assets/content.json antes de compilar:
  - todos los textos tienen español e inglés,
  - cada paso de ruta tiene su foto en res/drawable-nodpi/ y las zonas resaltadas están entre 0 y 1,
  - las referencias entre lugares, rutas, profesores, asignaturas y horarios existen,
  - las horas están en formato HH:mm y las franjas no se solapan en una misma aula real ("pdfRoom" si lo hay;
    dentro del mismo cuatrimestre, campo "term").

Uso:   python3 tools/validate_content.py
Devuelve código de salida 1 si hay errores (para usarlo antes de entregar).
"""
import glob
import json
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CONTENT = os.path.join(ROOT, "app/src/main/assets/content.json")
DRAWABLES = os.path.join(ROOT, "app/src/main/res/drawable-nodpi")

errors, warnings = [], []
HHMM = re.compile(r"^([01]\d|2[0-3]):[0-5]\d$")


def err(msg):
    errors.append(msg)


def warn(msg):
    warnings.append(msg)


def loc(obj, where):
    """Comprueba que un texto localizado tiene es y en."""
    if not isinstance(obj, dict):
        err("%s: falta el texto bilingüe" % where)
        return
    for lang in ("es", "en"):
        if lang == "en" and not obj.get("en") and obj.get("es"):
            warn("%s: falta la traducción al inglés" % where)
        if lang == "es" and not obj.get("es") and obj.get("en"):
            warn("%s: falta la traducción al español" % where)


def main():
    with open(CONTENT, encoding="utf-8") as f:
        c = json.load(f)

    available = {os.path.splitext(os.path.basename(p))[0] for p in glob.glob(DRAWABLES + "/*")}

    b = c.get("building", {})
    for k in ("lat", "lon"):
        if not isinstance(b.get(k), (int, float)):
            err("building.%s debe ser un número" % k)

    floors = {fl["id"] for fl in c.get("floors", [])}
    for fl in c.get("floors", []):
        if fl["drawable"] not in available:
            err("floor %s: falta la imagen %s" % (fl["id"], fl["drawable"]))
        loc(fl.get("name"), "floor %s" % fl["id"])

    places = {}
    for p in c.get("places", []):
        if p["id"] in places:
            err("lugar duplicado: %s" % p["id"])
        places[p["id"]] = p
        loc(p.get("name"), "place %s" % p["id"])
        if p.get("floor") not in floors:
            err("place %s: la planta %s no existe en 'floors'" % (p["id"], p.get("floor")))
        if p.get("type") not in ("place", "room", "lab", "office", "service"):
            warn("place %s: tipo '%s' sin traducción (type_%s en strings.xml)" % (p["id"], p.get("type"), p.get("type")))

    routes = {}
    for r in c.get("routes", []):
        routes[r["id"]] = r
        for key in ("steps", "stepsStepFree"):
            for i, s in enumerate(r.get(key, [])):
                where = "route %s %s[%d]" % (r["id"], key, i)
                loc(s.get("text"), where)
                if s.get("photo") not in available:
                    err("%s: falta la foto %s.jpg en res/drawable-nodpi" % (where, s.get("photo")))
                h = s.get("highlight")
                if h:
                    for k in ("x", "y", "w", "h"):
                        if not (0 <= h.get(k, -1) <= 1):
                            err("%s: highlight.%s debe estar entre 0 y 1" % (where, k))
                    if h["x"] + h["w"] > 1.0001 or h["y"] + h["h"] > 1.0001:
                        err("%s: la zona resaltada se sale de la foto" % where)
        if not r.get("steps"):
            err("route %s: no tiene pasos" % r["id"])
    for rid in routes:
        if rid not in places and not rid.startswith("walk_"):
            warn("route %s no corresponde a ningún lugar (id de lugar) ni empieza por walk_" % rid)
    for pid in places:
        if pid not in routes:
            warn("place %s no tiene ruta con fotos todavía (se mostrará el plano)" % pid)

    for o in c.get("outside", []):
        loc(o.get("title"), "outside %s" % o["id"])
        loc(o.get("description"), "outside %s" % o["id"])
        loc(o.get("getOff"), "outside %s" % o["id"])
        if o.get("walkRoute") and o["walkRoute"] not in routes:
            err("outside %s: la ruta %s no existe" % (o["id"], o["walkRoute"]))

    subjects = {s["id"] for s in c.get("subjects", [])}
    teachers = {t["id"]: t for t in c.get("teachers", [])}
    for t in teachers.values():
        if t.get("office") and t["office"] not in places:
            err("teacher %s: el despacho %s no existe" % (t["id"], t["office"]))
        for s in t.get("tutoring", []):
            if not (HHMM.match(s["start"]) and HHMM.match(s["end"]) and 1 <= s["day"] <= 7):
                err("teacher %s: tutoría con formato incorrecto %s" % (t["id"], s))

    by_room = {}
    for l in c.get("timetable", []):
        where = "timetable %s día %s %s" % (l["room"], l["day"], l["start"])
        if l["room"] not in places:
            err("%s: aula inexistente" % where)
        if l["subject"] not in subjects:
            err("%s: asignatura %s inexistente" % (where, l["subject"]))
        if l.get("teacher") and l["teacher"] not in teachers:
            err("%s: profesor %s inexistente" % (where, l["teacher"]))
        if not (HHMM.match(l["start"]) and HHMM.match(l["end"]) and l["start"] < l["end"] and 1 <= l["day"] <= 7):
            err("%s: horas o día incorrectos" % where)
        # Se compara el aula real ("pdfRoom"): "room" es solo el lugar del mapa al que se navega y lo comparten
        # muchas aulas de la misma planta.
        by_room.setdefault((l.get("pdfRoom") or l["room"], l["day"], l.get("term", 0)), []).append(
            (l["start"], l["end"], bool(l.get("pdfRoom"))))
    for (room, day, term), slots in by_room.items():
        slots.sort()
        for a, b in zip(slots, slots[1:]):
            if b[0] < a[1]:
                msg = "timetable %s día %s (cuatrimestre %s): franjas solapadas %s y %s" % (room, day, term, a[:2], b[:2])
                # Si las dos vienen del PDF oficial (laboratorio compartido o errata del PDF) solo se avisa.
                (warn if a[2] and b[2] else err)(msg)

    for e in c.get("events", []):
        loc(e.get("title"), "event %s" % e["id"])
        if e.get("place") and e["place"] not in places:
            err("event %s: el lugar %s no existe" % (e["id"], e["place"]))
    for s in c.get("services", []):
        loc(s.get("name"), "service %s" % s["id"])
        if s.get("place") and s["place"] not in places:
            err("service %s: el lugar %s no existe" % (s["id"], s["place"]))

    for w in warnings:
        print("AVISO:", w)
    for e in errors:
        print("ERROR:", e)
    print("%d errores, %d avisos" % (len(errors), len(warnings)))
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
