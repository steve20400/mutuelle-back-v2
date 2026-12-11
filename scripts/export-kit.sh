#!/usr/bin/env bash
# =============================================================================
# Fabrique le kit portable de l'API Mutuelle (à copier sur une clé USB)
# =============================================================================
# Résultat : kit/mutuelle-api-kit-<version>.zip, qui contient
#   images/mutuelle-images.tar.gz   images Docker de l'API, de MySQL et d'Adminer
#   docker-compose.yml, .env.example
#   install.sh, install.ps1, install.bat
#   LISEZMOI.md                     mode d'emploi du kit
#   mobile/                         APK Android et installateur Windows, si fournis
#
# Sur la machine de test, il suffit de Docker : le kit se lance sans Internet,
# sans cloner le dépôt et sans compiler (install.sh ou install.bat).
#
# Le kit est fabriqué automatiquement par GitHub Actions (workflow portable-kit.yml)
# à chaque version publiée ; ce script peut aussi être lancé sur un poste disposant
# de Docker et d'une bonne connexion :
#     ./scripts/export-kit.sh [--apk chemin.apk] [--windows chemin.exe]
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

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
KIT_NAME="mutuelle-api-kit-$VERSION"
OUTPUT_DIR="kit/$KIT_NAME"

echo "==> Kit $KIT_NAME"
rm -rf "$OUTPUT_DIR" "kit/$KIT_NAME.zip"
mkdir -p "$OUTPUT_DIR/images"

# Les valeurs du modèle servent à nommer les images exactement comme dans le kit
kit_compose() { docker compose --env-file .env.example "$@"; }

echo "==> Construction de l'image de l'API"
kit_compose build api
echo "==> Téléchargement des images MySQL et Adminer"
kit_compose pull db adminer

IMAGES="$(kit_compose config --images | sort -u | tr '\n' ' ')"
echo "==> Sauvegarde des images : $IMAGES"
# shellcheck disable=SC2086
docker save $IMAGES | gzip -1 > "$OUTPUT_DIR/images/mutuelle-images.tar.gz"

echo "==> Copie des fichiers de lancement"
cp docker-compose.yml .env.example "$OUTPUT_DIR/"
cp scripts/install.sh scripts/install.ps1 scripts/install.bat "$OUTPUT_DIR/"
cp scripts/LISEZMOI-KIT.md "$OUTPUT_DIR/LISEZMOI.md"
chmod +x "$OUTPUT_DIR/install.sh"

if [ -n "$APK" ] || [ -n "$WINDOWS" ]; then
  mkdir -p "$OUTPUT_DIR/mobile"
  [ -z "$APK" ] || cp "$APK" "$OUTPUT_DIR/mobile/"
  [ -z "$WINDOWS" ] || cp "$WINDOWS" "$OUTPUT_DIR/mobile/"
fi

echo "==> Archive"
# Les images sont déjà compressées : le zip se contente de les ranger (-0)
(cd kit && zip -q -r -0 "$KIT_NAME.zip" "$KIT_NAME")
du -sh "kit/$KIT_NAME.zip"
echo "Kit prêt : kit/$KIT_NAME.zip"
