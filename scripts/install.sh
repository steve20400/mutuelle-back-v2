#!/usr/bin/env bash
# =============================================================================
# Installation complète de l'environnement de l'API Mutuelle (Linux, macOS)
# =============================================================================
# Une seule commande, depuis le dépôt cloné OU depuis le kit portable (clé USB) :
#     ./scripts/install.sh              (dépôt)
#     ./install.sh                      (kit portable)
#
# Ce que fait le script, dans l'ordre :
#   1. vérifie que Docker et Docker Compose sont installés et démarrés ;
#   2. crée .env à partir de .env.example s'il n'existe pas (clé JWT générée) ;
#   3. choisit, pour l'API, PostgreSQL et Adminer, le premier port libre de chaque liste
#      (API_PORTS, DB_PORTS, ADMINER_PORTS) et l'écrit dans .env ;
#   4. kit portable : charge les images fournies (docker load), sans Internet ;
#      dépôt : construit l'image de l'API (Maven télécharge les dépendances dans Docker) ;
#   5. démarre PostgreSQL, l'API et Adminer, puis attend que l'API réponde ;
#   6. affiche les adresses utiles et les comptes de test.
#
# Options :
#   --reset   efface la base de développement avant de démarrer (données de test neuves)
#   --stop    arrête l'environnement (les données sont conservées)
#   --help    affiche cette aide
#
# Rien n'est installé en dehors de Docker : ni Java, ni Maven, ni PostgreSQL sur la machine.
set -euo pipefail

# --- Locations ----------------------------------------------------------------
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
if [ -f "$SCRIPT_DIR/docker-compose.yml" ]; then
  ROOT_DIR="$SCRIPT_DIR"               # kit portable : tout est à côté du script
else
  ROOT_DIR="$(dirname "$SCRIPT_DIR")"  # dépôt : le script est dans scripts/
fi
cd "$ROOT_DIR"
IMAGES_ARCHIVE="$ROOT_DIR/images/mutuelle-images.tar.gz"
STARTUP_TIMEOUT=300

# --- Output -------------------------------------------------------------------
step() { printf '\n\033[1;34m==> %s\033[0m\n' "$*"; }
info() { printf '    %s\n' "$*"; }
warn() { printf '\033[1;33m    ATTENTION : %s\033[0m\n' "$*"; }
fail() { printf '\033[1;31mERREUR : %s\033[0m\n' "$*" >&2; exit 1; }
usage() { sed -n '2,24p' "$0" | sed 's/^# \{0,1\}//'; exit 0; }

# --- Options ------------------------------------------------------------------
RESET=0
for arg in "$@"; do
  case "$arg" in
    --reset) RESET=1 ;;
    --stop) docker compose down; exit 0 ;;
    -h|--help) usage ;;
    *) fail "option inconnue : $arg (voir --help)" ;;
  esac
done

# --- .env helpers ---------------------------------------------------------------
read_var() { # name -> value in .env (empty when missing)
  grep -E "^$1=" .env 2>/dev/null | tail -1 | cut -d= -f2- || true
}
write_var() { # name value -> replaces or appends the line in .env
  if grep -qE "^$1=" .env; then
    local tmp_file; tmp_file="$(mktemp)"
    awk -v key="$1" -v value="$2" 'BEGIN{FS=OFS="="} $1==key{print key "=" value; next} {print}' .env > "$tmp_file"
    cat "$tmp_file" > .env && rm -f "$tmp_file"
  else
    printf '%s=%s\n' "$1" "$2" >> .env
  fi
}

# --- Ports --------------------------------------------------------------------
port_in_use() { # is a service already listening on this port of the machine?
  (exec 3<>"/dev/tcp/127.0.0.1/$1") 2>/dev/null
}
pick_port() { # LIST_VAR PORT_VAR label
  local candidates; candidates="$(read_var "$1")"
  [ -n "$candidates" ] || fail "$1 est vide dans .env"
  local port
  for port in ${candidates//,/ }; do
    if ! port_in_use "$port"; then
      write_var "$2" "$port"
      if [ "$port" != "${candidates%%,*}" ]; then
        warn "$3 : port(s) précédent(s) de la liste occupé(s), port $port retenu"
      else
        info "$3 : port $port"
      fi
      return 0
    fi
  done
  fail "$3 : aucun port libre parmi $candidates. Libérez-en un ou complétez $1 dans .env"
}

# =============================================================================
step "1/6 Vérification de Docker"
command -v docker >/dev/null 2>&1 || fail "Docker n'est pas installé.
  Linux   : https://docs.docker.com/engine/install/
  macOS   : https://docs.docker.com/desktop/setup/install/mac-install/"
docker info >/dev/null 2>&1 || fail "Docker est installé mais ne répond pas. Démarrez Docker (ou ajoutez votre compte au groupe docker), puis relancez."
docker compose version >/dev/null 2>&1 || fail "Le module « docker compose » est absent : installez docker-compose-plugin."
command -v curl >/dev/null 2>&1 || fail "curl est nécessaire pour vérifier le démarrage de l'API : installez-le (paquet curl)."
info "$(docker --version)"
info "$(docker compose version)"

# =============================================================================
step "2/6 Fichier de configuration .env"
if [ ! -f .env ]; then
  [ -f .env.example ] || fail ".env.example introuvable dans $ROOT_DIR"
  cp .env.example .env
  jwt_secret="$(head -c 48 /dev/urandom | od -An -tx1 | tr -d ' \n')"
  write_var SECURITY_JWT_SECRET "$jwt_secret"
  info ".env créé à partir de .env.example (clé JWT générée)"
else
  info ".env existant conservé"
  example_var() { grep -E "^$1=" .env.example | tail -1 | cut -d= -f2-; }
  # .env créé avant le passage à PostgreSQL (version 1.4.0) : ports et options MySQL
  if grep -qE '^DB_ROOT_PASSWORD=' .env; then
    for key in DB_PORTS DB_PORT DB_OPTIONS; do write_var "$key" "$(example_var "$key")"; done
    tmp_file="$(mktemp)"
    grep -vE '^DB_ROOT_PASSWORD=' .env > "$tmp_file" || true
    cat "$tmp_file" > .env && rm -f "$tmp_file"
    info ".env de l'époque MySQL adapté à PostgreSQL (ports et options de la base)"
  fi
  # .env créé avant la tâche T0 : le jeton n'était pas exigé, et la clé pouvait être vide
  if grep -qE '^SECURITY_JWT_REQUIRED=false' .env; then
    write_var SECURITY_JWT_REQUIRED true
    info "jeton désormais exigé (SECURITY_JWT_REQUIRED=true)"
  fi
  if grep -qE '^SECURITY_JWT_SECRET=$' .env; then
    write_var SECURITY_JWT_SECRET "$(head -c 48 /dev/urandom | od -An -tx1 | tr -d ' \n')"
    info "clé de signature JWT générée"
  fi
  # Version de l'API toujours celle du dépôt, et réglages apparus depuis ajoutés
  write_var API_VERSION "$(example_var API_VERSION)"
  added=""
  for key in $(grep -oE '^[A-Z_][A-Z0-9_]*=' .env.example | tr -d '='); do
    grep -qE "^$key=" .env || { write_var "$key" "$(example_var "$key")"; added="$added $key"; }
  done
  [ -z "$added" ] || info "réglages ajoutés depuis .env.example :$added"
fi

# =============================================================================
step "3/6 Choix des ports"
# Un environnement déjà lancé occupe ses propres ports : on l'arrête avant de tester.
if [ -n "$(docker compose ps -q 2>/dev/null)" ]; then
  info "Arrêt de l'environnement déjà lancé (les données sont conservées)"
  docker compose down >/dev/null
fi
pick_port API_PORTS API_PORT "API"
pick_port DB_PORTS DB_PORT "PostgreSQL"
pick_port ADMINER_PORTS ADMINER_PORT "Adminer"

# =============================================================================
step "4/6 Images Docker"
BUILD_OPTION="--build"
if [ -f "$IMAGES_ARCHIVE" ]; then
  api_version="$(read_var API_VERSION)"
  if docker image inspect "mutuelle-api:${api_version:-local}" >/dev/null 2>&1; then
    info "Images déjà chargées"
  else
    info "Chargement des images du kit (sans Internet, une à deux minutes)"
    docker load -i "$IMAGES_ARCHIVE"
  fi
  BUILD_OPTION="--no-build"
elif [ ! -f Dockerfile ]; then
  fail "ni images/mutuelle-images.tar.gz ni Dockerfile : kit incomplet"
else
  info "Construction de l'image de l'API (première fois : plusieurs minutes, Maven télécharge les dépendances)"
fi

# =============================================================================
step "5/6 Démarrage de PostgreSQL, de l'API et d'Adminer"
if [ "$RESET" = 1 ]; then
  warn "base de développement effacée (--reset)"
  docker compose down -v >/dev/null 2>&1 || true
fi
docker compose up -d $BUILD_OPTION

API_PORT="$(read_var API_PORT)"
info "Attente de l'API sur le port $API_PORT ($STARTUP_TIMEOUT s au plus)"
started=$SECONDS
until curl -fs -o /dev/null "http://localhost:$API_PORT/api/hello" 2>/dev/null; do
  if [ $((SECONDS - started)) -ge "$STARTUP_TIMEOUT" ]; then
    docker compose logs --tail 40 api || true
    fail "l'API n'a pas répondu en $STARTUP_TIMEOUT s (journal ci-dessus)"
  fi
  if [ "$(docker inspect -f '{{.State.Status}}' mutuelle-api 2>/dev/null)" = "exited" ]; then
    docker compose logs --tail 40 api || true
    fail "le conteneur de l'API s'est arrêté (journal ci-dessus)"
  fi
  sleep 3
done
info "API prête en $((SECONDS - started)) s"

# =============================================================================
step "6/6 Environnement prêt"
lan_ip="$( (hostname -I 2>/dev/null || ipconfig getifaddr en0 2>/dev/null || true) | awk '{print $1}')"
cat <<SUMMARY

    API                 http://localhost:$API_PORT/api/hello
    Documentation       http://localhost:$API_PORT/swagger-ui.html
    Adminer (base)      http://localhost:$(read_var ADMINER_PORT)   système PostgreSQL, serveur db, utilisateur $(read_var DB_USER)
    PostgreSQL          localhost:$(read_var DB_PORT)   base $(read_var DB_NAME)

    Application mobile : dans le fichier .env du dépôt mobile
        EXPO_PUBLIC_API_URLS=http://${lan_ip:-ADRESSE_IP_DU_PC}:$API_PORT
    (le téléphone et ce PC doivent être sur le même réseau Wi-Fi)

    Comptes de test (mot de passe Test2026!) :
        Bureau   secretaire.general@mutuelle.test   tresorier@mutuelle.test
                 president@mutuelle.test            commissaire@mutuelle.test
        Membre   ernest.mballa@mutuelle.test (et les autres membres du README)

    Arrêter : $0 --stop     Repartir de zéro : $0 --reset
SUMMARY
