#!/usr/bin/env python3
"""Repère une annotation séparée de ce qu'elle annote (garde-fou de relecture).

Pourquoi ce contrôle : en insérant une méthode avant une autre, il est facile de la glisser
ENTRE une annotation et la méthode à laquelle elle appartenait. Le compilateur le signale —
« @Transactional n'est pas répétable » — mais ce premier message est noyé : l'échec du
traitement des annotations fait disparaître tout ce que Lombok engendre, et des centaines de
« symbole introuvable » s'affichent ensuite dans des fichiers sans rapport. C'est arrivé à la
version 1.21.

Usage : python3 scripts/check-java-annotations.py
"""

import pathlib
import re
import sys

RACINE = pathlib.Path("src/main/java")
ANNOTATION = re.compile(r"\s*@[A-Z]\w*(\(.*\))?\s*$")


def main() -> int:
    fautes = []
    fichiers = 0
    for chemin in sorted(RACINE.rglob("*.java")):
        fichiers += 1
        lignes = chemin.read_text(encoding="utf-8").split("\n")
        for i, ligne in enumerate(lignes[:-1]):
            if not ANNOTATION.match(ligne):
                continue
            suivante = lignes[i + 1].strip()
            if suivante.startswith("/*"):
                fautes.append(f"  {chemin.relative_to(RACINE)}:{i + 1} — "
                              f"« {ligne.strip()} » precede un commentaire, pas une declaration")

    if fautes:
        print("Annotation separee de ce qu'elle annote :", file=sys.stderr)
        print("\n".join(fautes), file=sys.stderr)
        return 1
    print(f"{fichiers} fichiers Java : aucune annotation separee de sa declaration")
    return 0


if __name__ == "__main__":
    sys.exit(main())
