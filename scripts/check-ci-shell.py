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
import subprocess
import sys
import tempfile

import yaml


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
    print(f"{verifies} scripts shell du workflow : syntaxe correcte")
    return 0


if __name__ == "__main__":
    sys.exit(main())
