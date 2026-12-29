#!/usr/bin/env python3
"""Vérifie la syntaxe des scripts shell du workflow d'intégration continue.

Pourquoi ce contrôle existe : les étapes de vérification sont de longs scripts shell écrits
dans un fichier YAML, avec des guillemets imbriqués dans des substitutions de commandes. Une
faute de syntaxe n'y apparaît qu'à l'exécution — c'est-à-dire après la compilation, le
démarrage de l'application et plusieurs minutes de vérifications, parfois à la toute dernière
ligne. « bash -n » la trouve en une seconde, et au début du workflow.

Usage : python3 scripts/check-ci-shell.py [chemin du workflow]
"""

import pathlib
import re
import subprocess
import sys
import tempfile
import unicodedata

import yaml


def fragments_de_journal(workflow_texte: str) -> list[str]:
    """Signale un texte cherche dans un journal qui ne s'y trouvera jamais.

    Les verifications s'assurent qu'un courriel est bien parti en cherchant son objet dans les
    journaux du serveur. Si le fragment cherche a perdu ses accents en route — « operation » au
    lieu de « operation » accentue — il ne sera jamais trouve, et la verification echoue en
    accusant le code alors que c'est elle qui a tort. C'est arrive deux fois.
    """
    textes = pathlib.Path("src/main/resources/i18n/messages.properties").read_text(encoding="utf-8")
    sans_accents = "".join(c for c in unicodedata.normalize("NFD", textes)
                           if unicodedata.category(c) != "Mn")
    fautes = []
    for m in re.finditer(r"grep -c[FE]? '([^']{8,})' \w+\.log", workflow_texte):
        fragment = m.group(1)
        if fragment not in textes and fragment in sans_accents:
            fautes.append(f"  « {fragment} » ne se trouve dans les textes qu'une fois les accents "
                          f"retires : cherche tel quel, il ne sera jamais trouve")
    return fautes


def main() -> int:
    chemin = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else ".github/workflows/ci.yml")
    workflow = yaml.safe_load(chemin.read_text(encoding="utf-8"))

    fautes = []
    verifies = 0
    for nom_job, job in (workflow.get("jobs") or {}).items():
        for etape in job.get("steps") or []:
            script = etape.get("run")
            if not script:
                continue
            verifies += 1
            nom = etape.get("name", "(sans nom)")
            with tempfile.NamedTemporaryFile("w", suffix=".sh", delete=False) as fichier:
                fichier.write(script)
                temporaire = pathlib.Path(fichier.name)
            try:
                resultat = subprocess.run(["bash", "-n", str(temporaire)],
                                          capture_output=True, text=True, check=False)
            finally:
                temporaire.unlink(missing_ok=True)
            if resultat.returncode != 0:
                fautes.append(f"  {nom_job} / {nom}\n"
                              + "\n".join("    " + l for l in resultat.stderr.strip().splitlines()))

    if fautes:
        print(f"Faute de syntaxe shell dans {len(fautes)} etape(s) de {chemin} :", file=sys.stderr)
        print("\n".join(fautes), file=sys.stderr)
        return 1
    accents = fragments_de_journal(chemin.read_text(encoding="utf-8"))
    if accents:
        print("Texte cherche dans un journal, introuvable a cause des accents :", file=sys.stderr)
        print("\n".join(accents), file=sys.stderr)
        return 1

    print(f"{verifies} scripts shell du workflow : syntaxe correcte, fragments de journal coherents")
    return 0


if __name__ == "__main__":
    sys.exit(main())
