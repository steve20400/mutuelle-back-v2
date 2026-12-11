#!/usr/bin/env bash
# =============================================================================
# Fabrique le kit portable de l'API Mutuelle (à copier sur une clé USB)
# =============================================================================
# Résultat : kit/mutuelle-api-kit-<version>.zip, qui contient
#   images/mutuelle-images.tar.gz   images Docker de l'API, de MySQL et d'Adminer
#   docker-compose.yml, .env.example
#   installer.sh, installer.ps1, installer.bat
#   LISEZMOI.md                     mode d'emploi du kit
#   mobile/                         APK Android et installateur Windows, si fournis
#
# Sur la machine de test, il suffit de Docker : le kit se lance sans Internet,
# sans cloner le dépôt et sans compiler (installer.sh ou installer.bat).
#
# Le kit est fabriqué automatiquement par GitHub Actions (workflow kit-portable.yml)
# à chaque version publiée ; ce script peut aussi être lancé sur un poste disposant
# de Docker et d'une bonne connexion :
#     ./scripts/exporter-kit.sh [--apk chemin.apk] [--windows chemin.exe]
set -euo pipefail

RACINE="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$RACINE"

APK=""
WINDOWS=""
while [ $# -gt 0 ]; do
  case "$1" in
    --apk) APK="$2"; shift 2 ;;
    --windows) WINDOWS="$2"; shift 2 ;;
    *) echo "option inconnue : $1" >&2; exit 1 ;;
  esac
done

VERSION="$(grep -E '^API_VERSION=' .env.example | cut -d= -f2)"
[ -n "$VERSION" ] || { echo "API_VERSION absente de .env.example" >&2; exit 1; }
NOM="mutuelle-api-kit-$VERSION"
SORTIE="kit/$NOM"

echo "==> Kit $NOM"
rm -rf "$SORTIE" "kit/$NOM.zip"
mkdir -p "$SORTIE/images"

# Les valeurs du modèle servent à nommer les images exactement comme dans le kit
compose() { docker compose --env-file .env.example "$@"; }

echo "==> Construction de l'image de l'API"
compose build api
echo "==> Téléchargement des images MySQL et Adminer"
compose pull db adminer

IMAGES="$(compose config --images | sort -u | tr '\n' ' ')"
echo "==> Sauvegarde des images : $IMAGES"
# shellcheck disable=SC2086
docker save $IMAGES | gzip -1 > "$SORTIE/images/mutuelle-images.tar.gz"

echo "==> Copie des fichiers de lancement"
cp docker-compose.yml .env.example "$SORTIE/"
cp scripts/installer.sh scripts/installer.ps1 scripts/installer.bat "$SORTIE/"
cp scripts/LISEZMOI-KIT.md "$SORTIE/LISEZMOI.md"
chmod +x "$SORTIE/installer.sh"

if [ -n "$APK" ] || [ -n "$WINDOWS" ]; then
  mkdir -p "$SORTIE/mobile"
  [ -z "$APK" ] || cp "$APK" "$SORTIE/mobile/"
  [ -z "$WINDOWS" ] || cp "$WINDOWS" "$SORTIE/mobile/"
fi

echo "==> Archive"
# Les images sont déjà compressées : le zip se contente de les ranger (-0)
(cd kit && zip -q -r -0 "$NOM.zip" "$NOM")
du -sh "kit/$NOM.zip"
echo "Kit prêt : kit/$NOM.zip"
