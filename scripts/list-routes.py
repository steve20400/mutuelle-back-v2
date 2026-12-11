#!/usr/bin/env python3
"""Génère docs/ROUTES-API.md : la liste de toutes les routes de l'API, groupées par contrôleur.

Lit config/Routes.java (adresses de base) et les annotations des contrôleurs
(@RequestMapping, @GetMapping, @PostMapping...). À relancer après tout ajout de route :
    python3 scripts/list-routes.py
"""
import pathlib
import re

ROOT_DIR = pathlib.Path(__file__).resolve().parent.parent
SOURCES = ROOT_DIR / "src/main/java/com/mutuelle/api"

# Constants of Routes.java: NAME -> full path
constants = {}
for name, expression in re.findall(r'public static final String (\w+) = ([^;]+);',
                                   (SOURCES / "config/Routes.java").read_text(encoding="utf-8")):
    parts = [p.strip() for p in expression.split("+")]
    constants[name] = "".join(constants.get(p, p.strip('"')) for p in parts)


def to_path(expression: str) -> str:
    """Routes.MEMBERS + "/x" or "/x" -> literal path."""
    result = ""
    for part in expression.split("+"):
        part = part.strip()
        result += constants[part[7:]] if part.startswith("Routes.") else part.strip('"')
    return result


lines = ["# Routes de l'API Mutuelle", "",
         "Fichier généré par `scripts/list-routes.py` à partir du code : ne pas modifier à la main.",
         "Adresses de base : `src/main/java/com/mutuelle/api/config/Routes.java`.",
         "Documentation interactive (paramètres, corps, réponses) : `/swagger-ui.html`.", ""]
total = 0
for source_file in sorted((SOURCES / "controller").glob("*Controller.java")):
    text = source_file.read_text(encoding="utf-8")
    header = text.split("public class", 1)[0]
    base = re.search(r'@RequestMapping\(([^)]*)\)', header)
    prefix = to_path(base.group(1)) if base else ""
    routes = []
    for verb, argument in re.findall(r'@(Get|Post|Put|Delete|Patch)Mapping(?:\(([^)]*)\))?', text):
        value = re.search(r'(?:value\s*=\s*)?("[^"]*"(?:\s*\+\s*"[^"]*")*|Routes\.\w+(?:\s*\+\s*"[^"]*")?)', argument or "")
        routes.append((verb.upper(), prefix + (to_path(value.group(1)) if value else "")))
    routes.sort(key=lambda r: (r[1], r[0]))
    if not routes:
        continue
    lines += [f"## {source_file.stem.replace('Controller', '')}", "", "| Méthode | Route |", "|---|---|"]
    lines += [f"| {verb} | `{route}` |" for verb, route in routes]
    lines.append("")
    total += len(routes)
lines.insert(6, f"**{total} routes.**\n")
(ROOT_DIR / "docs/ROUTES-API.md").write_text("\n".join(lines), encoding="utf-8")
print(f"docs/ROUTES-API.md : {total} routes")
