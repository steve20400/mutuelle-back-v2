# API Mutuelle — back-end Spring Boot

API REST de la mutuelle des enseignants : membres, versements, épargne, prêts, aides,
exercices et comptes du bureau. **Spring Boot 4.1 / Java 21 / MySQL 8.4 / Flyway**.

- Production : <https://mutuelle-back-v2.onrender.com> (Render, base MySQL Aiven), redéployée
  automatiquement à chaque fusion dans `main`.
- Application cliente : dépôt `mutuelle-mobile-v2` (Expo / React Native).

## Installation en une commande

Seul prérequis : **Docker** (Docker Desktop sous Windows et macOS).

```bash
./scripts/installer.sh          # Linux, macOS
scripts\installer.bat           # Windows (double-clic possible)
```

Le script vérifie Docker, crée `.env` à partir de `.env.example`, choisit des ports libres,
construit l'image de l'API, démarre **MySQL + API + Adminer**, attend que l'API réponde et
affiche les adresses et les comptes de test. Aucune dépendance n'est installée sur la machine
ni stockée dans le dépôt : Maven les télécharge à l'intérieur de Docker.

| Action | Linux, macOS | Windows |
|---|---|---|
| Arrêter (données conservées) | `./scripts/installer.sh --arreter` | `scripts\installer.bat -Arreter` |
| Données de test neuves | `./scripts/installer.sh --reinitialiser` | `scripts\installer.bat -Reinitialiser` |

## Kit portable (clé USB, sans Internet)

Pour tester sur une autre machine sans cloner ni compiler : le kit contient les images Docker
déjà construites (API, MySQL, Adminer) et les mêmes scripts de lancement.

- Téléchargement : page **Releases** du dépôt, fichier `mutuelle-api-kit-<version>.zip`
  (fabriqué et testé par le workflow `kit-portable.yml` à chaque version `v*`).
- Fabrication manuelle (poste avec Docker et une bonne connexion) : `./scripts/exporter-kit.sh`.
- Sur la machine de test : dézipper, puis `installer.bat` ou `./installer.sh` (mode d'emploi :
  `LISEZMOI.md` dans le kit).

## Données de test

La base de développement est remplie par Flyway avec des **données fictives**
(`src/main/resources/db/donnees-de-test/R__donnees_de_test.sql`) : 10 membres, les 4 postes du
bureau, un exercice en cours, des versements validés, en attente et refusés, un prêt en cours
avec ses remboursements, une aide et un retrait en attente. L'application ne contient aucune
donnée simulée dans son code : tout vient de la base.

Mot de passe commun : `Test2026!`

| Compte | Identifiant | Situation |
|---|---|---|
| Secrétaire général | `secretaire.general@mutuelle.test` | poste du bureau |
| Trésorier | `tresorier@mutuelle.test` | 2 versements, 1 remboursement et 1 retrait à valider |
| Président | `president@mutuelle.test` | poste du bureau |
| Commissaire aux comptes | `commissaire@mutuelle.test` | poste du bureau |
| Membre | `ernest.mballa@mutuelle.test` | à jour, épargne 300 000 |
| Membre | `alain.tchoupo@mutuelle.test` | prêt de 200 000 en cours |
| Membre | `brigitte.nana@mutuelle.test` | solidarité non versée, épargne en attente |
| Membre | `didier.essomba@mutuelle.test` | rien versé, épargne refusée |
| Membre | `sandrine.abega@mutuelle.test` | aide maladie en attente |
| Membre | `herve.kamga@mutuelle.test` | inactif (dette de solidarité ≥ 250 000) |
| Membre | `laure.djoumessi@mutuelle.test` | nouveau, mot de passe provisoire `MonMot2Passe!` |

## Configuration

Tous les réglages passent par des variables d'environnement, décrites une à une dans
[`.env.example`](.env.example) ; aucune adresse ni aucun mot de passe n'est écrit dans le code.

| Fichier | Rôle |
|---|---|
| `.env.example` | modèle commenté de toutes les variables (versionné) |
| `.env` | valeurs de la machine, créé par l'installateur (jamais versionné) |
| `src/main/resources/application.properties` | lit les variables, avec des valeurs par défaut de développement |
| `docker-compose.yml` | services MySQL, API et Adminer |
| `src/main/java/.../config/Routes.java` | adresses de base de toutes les routes de l'API |

**Ports.** Chaque service a une liste de ports essayés dans l'ordre (`API_PORTS`, `DB_PORTS`,
`ADMINER_PORTS`) : si 8080 est déjà pris, l'API passe sur 8090, et ainsi de suite. Lancée sans
Docker, l'API applique la même règle avec `SERVER_PORTS` (classe `config/ChoixDuPort.java`).
Sur Render, le port imposé par l'hébergeur (`PORT`) est utilisé tel quel.

**Production (Render).** Variables saisies dans le tableau de bord : `SPRING_DATASOURCE_URL`,
`SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`, `PORT`, `JAVA_TOOL_OPTIONS`.
`FLYWAY_LOCATIONS` n'y est pas définie : seul le schéma est chargé, jamais les données de test.

## Base de données et migrations

| Dossier | Contenu | Chargé |
|---|---|---|
| `db/migration` | schéma : tables, colonnes, contraintes (V1 à V15, V21) | partout |
| `db/donnees-de-test` | données fictives | développement et CI |
| `db/donnees-reelles` | reprise des données réelles (V16 à V20), déjà appliquée en production | nulle part |

Hibernate ne crée ni ne modifie jamais les tables (`ddl-auto=validate`) : toute évolution du
schéma passe par une nouvelle migration `V22__...sql` dans `db/migration`.

## Routes

Les adresses de base sont centralisées dans `config/Routes.java`. La liste complète (62 routes)
est dans [`docs/ROUTES-API.md`](docs/ROUTES-API.md), régénérée par `python3 scripts/lister-routes.py`.
Documentation interactive : `http://localhost:<port>/swagger-ui.html`.

## Structure

```
src/main/java/com/mutuelle/api/
  config/       sécurité, JWT, CORS, routes, choix du port, notifications
  controller/   points d'entrée HTTP (un contrôleur par domaine)
  service/      règles métier (calculs de dettes, prêts, renflouement…)
  repository/   accès à la base (Spring Data JPA)
  entity/       tables de la base
  dto/          formats des requêtes et réponses
  event/        diffusion des changements en temps réel (SSE)
src/main/resources/db/   migrations Flyway (voir plus haut)
scripts/                 installation, kit portable, liste des routes
docs/                    documentation fonctionnelle et technique
```

Les identifiants du code (classes, méthodes, variables) sont en **français**, comme le domaine
métier ; seuls les noms imposés par les frameworks (`Controller`, `Repository`, `get…`) et
quelques classes reprises de la première version restent en anglais.

## Versions

Chaque version livrée porte une étiquette Git (`v1.1.2`, `v1.2.0`…) visible dans l'onglet
**Tags** / **Releases** ; la version courante figure dans `pom.xml` et dans `API_VERSION`.

## Dépendances

Liste complète avec les versions exactes : [`DEPENDANCES.md`](DEPENDANCES.md).

## Intégration continue

| Workflow | Vérifie |
|---|---|
| `ci.yml` | compilation, démarrage sur MySQL 8.4 avec les données de test, tests de fumée et de sécurité, repli de port, mise à jour de la production, installation Docker complète |
| `kit-portable.yml` | fabrication du kit, essai sur une machine vierge, publication |
| `charge.yml` | tenue en charge (20 à 200 utilisateurs simultanés) |
| `garder-eveille.yml` | réveil périodique du serveur Render (offre gratuite) |

## Développement sans Docker pour l'API

```bash
./scripts/installer.sh          # une fois, pour MySQL et le fichier .env
docker compose stop api         # libère le port de l'API
./mvnw spring-boot:run          # relit .env, rechargement à chaud (DevTools)
```
