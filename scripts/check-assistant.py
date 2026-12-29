#!/usr/bin/env python3
"""Vérifie que l'assistant et son fichier de connaissances restent d'accord (tâche T14).

L'assistant ne répond qu'à partir de « knowledge_fr.md », et ne peut désigner que les écrans
de « ecrans.txt ». Si les deux fichiers s'écartent, l'assistant renvoie vers un écran qu'il
ne sait pas décrire, ou décrit un écran qu'il ne peut pas proposer. Ce contrôle évite les
deux.

Le pendant côté mobile — vérifier que chaque libellé cité entre « » existe encore dans les
textes de l'application — est décrit dans taches/T14-assistant.md ; il ne peut pas tourner ici,
les textes de l'application vivant dans l'autre dépôt.

Usage : python3 scripts/check-assistant.py
"""

import pathlib
import re
import sys

DOSSIER = pathlib.Path("src/main/resources/assistant")


def lire_ecrans() -> list[str]:
    lignes = (DOSSIER / "ecrans.txt").read_text(encoding="utf-8").splitlines()
    return [l.strip() for l in lignes if l.strip() and not l.strip().startswith("#")]


def main() -> int:
    fautes = []
    ecrans = lire_ecrans()
    if not ecrans:
        fautes.append("  ecrans.txt ne contient aucun ecran")

    doublons = {e for e in ecrans if ecrans.count(e) > 1}
    if doublons:
        fautes.append(f"  ecrans.txt : ecran(s) en double -> {', '.join(sorted(doublons))}")

    for fichier in ("knowledge_fr.md", "knowledge_en.md"):
        chemin = DOSSIER / fichier
        texte = chemin.read_text(encoding="utf-8")
        if len(texte) < 500:
            fautes.append(f"  {fichier} est trop court pour decrire l'application")

        # Les ecrans cites dans le document, sous la forme `member.home`
        cites = set(re.findall(r"`((?:account|auth|member|board)(?:\.[A-Za-z]+)?)`", texte))
        manquants = [e for e in ecrans if e not in cites]
        if manquants:
            fautes.append(f"  {fichier} ne decrit pas : {', '.join(manquants)}")
        inconnus = sorted(cites - set(ecrans))
        if inconnus:
            fautes.append(f"  {fichier} cite des ecrans absents de ecrans.txt : {', '.join(inconnus)}")

    if fautes:
        print("Assistant et fichier de connaissances en desaccord (tache T14) :", file=sys.stderr)
        print("\n".join(fautes), file=sys.stderr)
        return 1
    print(f"assistant : {len(ecrans)} ecrans, tous decrits en francais et en anglais")
    return 0


if __name__ == "__main__":
    sys.exit(main())
