# API Mutuelle — back-end Spring Boot

API REST de la mutuelle des enseignants : membres, versements, épargne, prêts, aides,
exercices et comptes du bureau. **Spring Boot 4.1 / Java 21 / PostgreSQL 17 / Flyway**.

- Production : <https://mutuelle-back-v2.onrender.com> (Render, base Aiven), redéployée
  automatiquement à chaque fusion dans `main`.
- Application cliente : dépôt `mutuelle-mobile-v2` (Expo / React Native).

## Installation en une commande

Seul prérequis : **Docker** (Docker Desktop sous Windows et macOS).

```bash
./scripts/install.sh          # Linux, macOS
scripts\install.bat           # Windows (double-clic possible)
```

Le script vérifie Docker, crée `.env` à partir de `.env.example`, choisit des ports libres,
construit l'image de l'API, démarre **PostgreSQL + API + Adminer**, attend que l'API réponde et
affiche les adresses et les comptes de test. Aucune dépendance n'est installée sur la machine
ni stockée dans le dépôt : Maven les télécharge à l'intérieur de Docker.

| Action | Linux, macOS | Windows |
|---|---|---|
| Arrêter (données conservées) | `./scripts/install.sh --stop` | `scripts\install.bat -Stop` |
| Données de test neuves | `./scripts/install.sh --reset` | `scripts\install.bat -Reset` |

## Kit portable (clé USB, sans Internet)

Pour tester sur une autre machine sans cloner ni compiler : le kit contient les images Docker
déjà construites (API, PostgreSQL, Adminer) et les mêmes scripts de lancement.

- Téléchargement : page **Releases** du dépôt, fichier `mutuelle-api-kit-<version>.zip`
  (fabriqué et testé par le workflow `portable-kit.yml` à chaque version `v*`).
- Fabrication manuelle (poste avec Docker et une bonne connexion) : `./scripts/export-kit.sh`.
- Sur la machine de test : dézipper, puis `install.bat` ou `./install.sh` (mode d'emploi :
  `LISEZMOI.md` dans le kit).

## Données de test

La base de développement est remplie par Flyway avec des **données fictives**
(`src/main/resources/db/test-data/R__test_data.sql`) : 10 membres, les 4 postes du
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
| `docker-compose.yml` | services PostgreSQL, API et Adminer |
| `src/main/java/.../config/Routes.java` | adresses de base de toutes les routes de l'API |

**Ports.** Chaque service a une liste de ports essayés dans l'ordre (`API_PORTS`, `DB_PORTS`,
`ADMINER_PORTS`) : si 8080 est déjà pris, l'API passe sur 8090, et ainsi de suite. Lancée sans
Docker, l'API applique la même règle avec `SERVER_PORTS` (classe `config/PortSelector.java`).
Sur Render, le port imposé par l'hébergeur (`PORT`) est utilisé tel quel.

**Production (Render).** Variables saisies dans le tableau de bord : `SPRING_DATASOURCE_URL`,
`SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`, `PORT`, `JAVA_TOOL_OPTIONS`.
`FLYWAY_LOCATIONS` n'y est pas définie : seul le schéma est chargé, jamais les données de test.

## Base de données et migrations

| Dossier | Contenu | Chargé |
|---|---|---|
| `db/migration` | schéma PostgreSQL : `V21__postgresql_baseline.sql` (état complet), puis V22… | partout |
| `db/test-data` | données fictives | développement et CI |
| `db/mysql-legacy` | anciennes migrations MySQL V1 à V15 et V21, pour mémoire | nulle part |
| `db/real-data` | reprise des données réelles sous MySQL (V16 à V20) | nulle part |

Hibernate (l'implémentation de JPA utilisée par Spring Boot) ne crée ni ne modifie jamais les
tables (`ddl-auto=validate`) : toute évolution du schéma passe par une nouvelle migration
`V22__...sql` dans `db/migration`. Les requêtes du code sont écrites en JPQL, indépendant de la
base : le passage de MySQL à PostgreSQL (version 1.4.0) n'a demandé que le schéma SQL, le pilote,
les données de test et trois annotations de colonnes (`citext`, `jsonb`).

**Passage de la production.** `scripts/tools/copy_mysql_to_postgresql.py` recopie toutes les
tables de MySQL vers PostgreSQL en une transaction et n'affiche que le nombre de lignes par table ;
la CI le rejoue à chaque modification sur des données fictives (job `mysql-to-postgresql-copy`).

## Routes

Les adresses de base sont centralisées dans `config/Routes.java`. La liste complète (62 routes)
est dans [`docs/ROUTES-API.md`](docs/ROUTES-API.md), régénérée par `python3 scripts/list-routes.py`.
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
scripts/                 installation, kit portable, liste des routes, outils SQL
load-test/               montée en charge (k6) et test d'accès simultanés
docs/                    documentation fonctionnelle et technique
```

**Langue de développement : l'anglais.** Tout ce que le groupe écrit (classes, méthodes,
variables, scripts, clés de configuration, variables d'environnement, noms de fichiers et de
dossiers) est en anglais. Restent en français : le code repris tel quel du stage (entités
`Membre`, `Versement`…, services et contrôleurs d'origine), et le **contrat de l'API** — noms des
routes (`/api/membres`), champs JSON (`couriel`, `detteSolidarite`) et colonnes de la base — que
renommer casserait pour les applications clientes. Les commentaires, la documentation et les
messages affichés sont en français.

## Versions

Chaque version livrée porte une étiquette Git (`v1.1.2`, `v1.2.0`…) visible dans l'onglet
**Tags** / **Releases** ; la version courante figure dans `pom.xml` et dans `API_VERSION`.

## Dépendances

Liste complète avec les versions exactes : [`DEPENDANCES.md`](DEPENDANCES.md).

## Intégration continue

| Workflow | Vérifie |
|---|---|
| `ci.yml` | compilation, démarrage sur PostgreSQL 17 avec les données de test, tests de fumée et de sécurité, repli de port, mise à jour de la production, installation Docker complète |
| `portable-kit.yml` | fabrication du kit, essai sur une machine vierge, publication |
| `load-test.yml` | tenue en charge (20 à 200 utilisateurs simultanés) |
| `keep-awake.yml` | réveil périodique du serveur Render (offre gratuite) |

## Développement sans Docker pour l'API

```bash
./scripts/install.sh          # une fois, pour PostgreSQL et le fichier .env
docker compose stop api         # libère le port de l'API
./mvnw spring-boot:run          # relit .env, rechargement à chaud (DevTools)
```
