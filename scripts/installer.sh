#!/usr/bin/env bash
# =============================================================================
# Installation complète de l'environnement de l'API Mutuelle (Linux, macOS)
# =============================================================================
# Une seule commande, depuis le dépôt cloné OU depuis le kit portable (clé USB) :
#     ./scripts/installer.sh            (dépôt)
#     ./installer.sh                    (kit portable)
#
# Ce que fait le script, dans l'ordre :
#   1. vérifie que Docker et Docker Compose sont installés et démarrés ;
#   2. crée .env à partir de .env.example s'il n'existe pas (clé JWT générée) ;
#   3. choisit, pour l'API, MySQL et Adminer, le premier port libre de chaque liste
#      (API_PORTS, DB_PORTS, ADMINER_PORTS) et l'écrit dans .env ;
#   4. kit portable : charge les images fournies (docker load), sans Internet ;
#      dépôt : construit l'image de l'API (Maven télécharge les dépendances dans Docker) ;
#   5. démarre MySQL, l'API et Adminer, puis attend que l'API réponde ;
#   6. affiche les adresses utiles et les comptes de test.
#
# Options :
#   --reinitialiser   efface la base de développement avant de démarrer (données de test neuves)
#   --arreter         arrête l'environnement (les données sont conservées)
#   --aide            affiche cette aide
#
# Rien n'est installé en dehors de Docker : ni Java, ni Maven, ni MySQL sur la machine.
set -euo pipefail

# --- Emplacements -------------------------------------------------------------
DOSSIER_SCRIPT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
if [ -f "$DOSSIER_SCRIPT/docker-compose.yml" ]; then
  RACINE="$DOSSIER_SCRIPT"            # kit portable : tout est à côté du script
else
  RACINE="$(dirname "$DOSSIER_SCRIPT")" # dépôt : le script est dans scripts/
fi
cd "$RACINE"
ARCHIVE_IMAGES="$RACINE/images/mutuelle-images.tar.gz"
DELAI_DEMARRAGE=300

# --- Affichage ----------------------------------------------------------------
etape()   { printf '\n\033[1;34m==> %s\033[0m\n' "$*"; }
info()    { printf '    %s\n' "$*"; }
alerte()  { printf '\033[1;33m    ATTENTION : %s\033[0m\n' "$*"; }
echec()   { printf '\033[1;31mERREUR : %s\033[0m\n' "$*" >&2; exit 1; }

aide() { sed -n '2,25p' "$0" | sed 's/^# \{0,1\}//'; exit 0; }

# --- Options ------------------------------------------------------------------
REINITIALISER=0
for argument in "$@"; do
  case "$argument" in
    --reinitialiser) REINITIALISER=1 ;;
    --arreter) docker compose down; exit 0 ;;
    --aide|-h|--help) aide ;;
    *) echec "option inconnue : $argument (voir --aide)" ;;
  esac
done

# --- Lecture et écriture de .env ----------------------------------------------
lire_variable() { # nom -> valeur dans .env (vide si absente)
  grep -E "^$1=" .env 2>/dev/null | tail -1 | cut -d= -f2- || true
}
ecrire_variable() { # nom valeur -> remplace ou ajoute la ligne dans .env
  if grep -qE "^$1=" .env; then
    local temporaire; temporaire="$(mktemp)"
    awk -v nom="$1" -v valeur="$2" 'BEGIN{FS=OFS="="} $1==nom{print nom "=" valeur; next} {print}' .env > "$temporaire"
    cat "$temporaire" > .env && rm -f "$temporaire"
  else
    printf '%s=%s\n' "$1" "$2" >> .env
  fi
}

# --- Ports --------------------------------------------------------------------
port_occupe() { # un service écoute-t-il déjà sur ce port de la machine ?
  (exec 3<>"/dev/tcp/127.0.0.1/$1") 2>/dev/null
}
choisir_port() { # NOM_LISTE NOM_PORT libellé
  local liste; liste="$(lire_variable "$1")"
  [ -n "$liste" ] || echec "$1 est vide dans .env"
  local port
  for port in ${liste//,/ }; do
    if ! port_occupe "$port"; then
      ecrire_variable "$2" "$port"
      if [ "$port" != "${liste%%,*}" ]; then
        alerte "$3 : port(s) précédent(s) de la liste occupé(s), port $port retenu"
      else
        info "$3 : port $port"
      fi
      return 0
    fi
  done
  echec "$3 : aucun port libre parmi $liste. Libérez-en un ou complétez $1 dans .env"
}

# =============================================================================
etape "1/6 Vérification de Docker"
command -v docker >/dev/null 2>&1 || echec "Docker n'est pas installé.
  Linux   : https://docs.docker.com/engine/install/
  macOS   : https://docs.docker.com/desktop/setup/install/mac-install/"
docker info >/dev/null 2>&1 || echec "Docker est installé mais ne répond pas. Démarrez Docker (ou ajoutez votre compte au groupe docker), puis relancez."
docker compose version >/dev/null 2>&1 || echec "Le module « docker compose » est absent : installez docker-compose-plugin."
command -v curl >/dev/null 2>&1 || echec "curl est nécessaire pour vérifier le démarrage de l'API : installez-le (paquet curl)."
info "$(docker --version)"
info "$(docker compose version)"

# =============================================================================
etape "2/6 Fichier de configuration .env"
if [ ! -f .env ]; then
  [ -f .env.example ] || echec ".env.example introuvable dans $RACINE"
  cp .env.example .env
  secret="$(head -c 48 /dev/urandom | od -An -tx1 | tr -d ' \n')"
  ecrire_variable SECURITE_JWT_SECRET "$secret"
  info ".env créé à partir de .env.example (clé JWT générée)"
else
  info ".env existant conservé"
fi

# =============================================================================
etape "3/6 Choix des ports"
# Un environnement déjà lancé occupe ses propres ports : on l'arrête avant de tester.
if [ -n "$(docker compose ps -q 2>/dev/null)" ]; then
  info "Arrêt de l'environnement déjà lancé (les données sont conservées)"
  docker compose down >/dev/null
fi
choisir_port API_PORTS API_PORT "API"
choisir_port DB_PORTS DB_PORT "MySQL"
choisir_port ADMINER_PORTS ADMINER_PORT "Adminer"

# =============================================================================
etape "4/6 Images Docker"
OPTION_CONSTRUCTION="--build"
if [ -f "$ARCHIVE_IMAGES" ]; then
  version="$(lire_variable API_VERSION)"
  if docker image inspect "mutuelle-api:${version:-local}" >/dev/null 2>&1; then
    info "Images déjà chargées"
  else
    info "Chargement des images du kit (sans Internet, une à deux minutes)"
    docker load -i "$ARCHIVE_IMAGES"
  fi
  OPTION_CONSTRUCTION="--no-build"
elif [ ! -f Dockerfile ]; then
  echec "ni images/mutuelle-images.tar.gz ni Dockerfile : kit incomplet"
else
  info "Construction de l'image de l'API (première fois : plusieurs minutes, Maven télécharge les dépendances)"
fi

# =============================================================================
etape "5/6 Démarrage de MySQL, de l'API et d'Adminer"
if [ "$REINITIALISER" = 1 ]; then
  alerte "base de développement effacée (--reinitialiser)"
  docker compose down -v >/dev/null 2>&1 || true
fi
docker compose up -d $OPTION_CONSTRUCTION

API_PORT="$(lire_variable API_PORT)"
info "Attente de l'API sur le port $API_PORT ($DELAI_DEMARRAGE s au plus)"
debut=$SECONDS
until curl -fs -o /dev/null "http://localhost:$API_PORT/api/hello" 2>/dev/null; do
  if [ $((SECONDS - debut)) -ge "$DELAI_DEMARRAGE" ]; then
    docker compose logs --tail 40 api || true
    echec "l'API n'a pas répondu en $DELAI_DEMARRAGE s (journal ci-dessus)"
  fi
  if [ "$(docker inspect -f '{{.State.Status}}' mutuelle-api 2>/dev/null)" = "exited" ]; then
    docker compose logs --tail 40 api || true
    echec "le conteneur de l'API s'est arrêté (journal ci-dessus)"
  fi
  sleep 3
done
info "API prête en $((SECONDS - debut)) s"

# =============================================================================
etape "6/6 Environnement prêt"
ip_reseau="$( (hostname -I 2>/dev/null || ipconfig getifaddr en0 2>/dev/null || true) | awk '{print $1}')"
cat <<RESUME

    API                 http://localhost:$API_PORT/api/hello
    Documentation       http://localhost:$API_PORT/swagger-ui.html
    Adminer (base)      http://localhost:$(lire_variable ADMINER_PORT)   serveur db, utilisateur $(lire_variable DB_USER)
    MySQL               localhost:$(lire_variable DB_PORT)   base $(lire_variable DB_NAME)

    Application mobile : dans le fichier .env du dépôt mobile
        EXPO_PUBLIC_API_URLS=http://${ip_reseau:-ADRESSE_IP_DU_PC}:$API_PORT
    (le téléphone et ce PC doivent être sur le même réseau Wi-Fi)

    Comptes de test (mot de passe Test2026!) :
        Bureau   secretaire.general@mutuelle.test   tresorier@mutuelle.test
                 president@mutuelle.test            commissaire@mutuelle.test
        Membre   ernest.mballa@mutuelle.test (et les autres membres du README)

    Arrêter : $0 --arreter     Repartir de zéro : $0 --reinitialiser
RESUME
