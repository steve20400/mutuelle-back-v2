#!/usr/bin/env python3
"""Génère docs/ROUTES-API.md : la liste de toutes les routes de l'API, groupées par contrôleur.

Lit config/Routes.java (adresses de base) et les annotations des contrôleurs
(@RequestMapping, @GetMapping, @PostMapping...). À relancer après tout ajout de route :
    python3 scripts/lister-routes.py
"""
import pathlib
import re

RACINE = pathlib.Path(__file__).resolve().parent.parent
SOURCES = RACINE / "src/main/java/com/mutuelle/api"

# Constantes de Routes.java : NOM -> chemin complet
constantes = {}
for nom, expression in re.findall(r'public static final String (\w+) = ([^;]+);',
                                  (SOURCES / "config/Routes.java").read_text(encoding="utf-8")):
    morceaux = [m.strip() for m in expression.split("+")]
    constantes[nom] = "".join(constantes.get(m, m.strip('"')) for m in morceaux)


def chemin(expression: str) -> str:
    """Routes.MEMBRES + "/x" ou "/x" -> chemin littéral."""
    resultat = ""
    for morceau in expression.split("+"):
        morceau = morceau.strip()
        resultat += constantes[morceau[7:]] if morceau.startswith("Routes.") else morceau.strip('"')
    return resultat


lignes = ["# Routes de l'API Mutuelle", "",
          "Fichier généré par `scripts/lister-routes.py` à partir du code : ne pas modifier à la main.",
          "Adresses de base : `src/main/java/com/mutuelle/api/config/Routes.java`.",
          "Documentation interactive (paramètres, corps, réponses) : `/swagger-ui.html`.", ""]
total = 0
for fichier in sorted((SOURCES / "controller").glob("*Controller.java")):
    texte = fichier.read_text(encoding="utf-8")
    entete = texte.split("public class", 1)[0]
    base = re.search(r'@RequestMapping\(([^)]*)\)', entete)
    prefixe = chemin(base.group(1)) if base else ""
    routes = []
    for verbe, argument in re.findall(r'@(Get|Post|Put|Delete|Patch)Mapping(?:\(([^)]*)\))?', texte):
        valeur = re.search(r'(?:value\s*=\s*)?("[^"]*"(?:\s*\+\s*"[^"]*")*|Routes\.\w+(?:\s*\+\s*"[^"]*")?)', argument or "")
        routes.append((verbe.upper(), prefixe + (chemin(valeur.group(1)) if valeur else "")))
    routes.sort(key=lambda r: (r[1], r[0]))
    if not routes:
        continue
    lignes += [f"## {fichier.stem.replace('Controller', '')}", "", "| Méthode | Route |", "|---|---|"]
    lignes += [f"| {verbe} | `{route}` |" for verbe, route in routes]
    lignes.append("")
    total += len(routes)
lignes.insert(6, f"**{total} routes.**\n")
(RACINE / "docs/ROUTES-API.md").write_text("\n".join(lignes), encoding="utf-8")
print(f"docs/ROUTES-API.md : {total} routes")
