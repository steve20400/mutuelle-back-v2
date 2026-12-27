# Dépendances de l'API Mutuelle — version 1.12.2

Ce fichier recense tout ce dont le back-end a besoin, avec les versions exactes.
Aucune dépendance n'est stockée dans le dépôt : Maven les télécharge à la compilation
(dans Docker ou sur GitHub Actions) d'après `pom.xml`.

Les versions marquées « BOM » ne sont pas écrites dans `pom.xml` : elles sont fixées par
la nomenclature (*Bill of Materials*) de Spring Boot 4.1.0, ce qui garantit des bibliothèques
compatibles entre elles. Elles ont été relevées dans `spring-boot-dependencies-4.1.0.pom`
(Maven Central).

## 1. Outils nécessaires

| Outil | Version | Rôle | Obligatoire ? |
|---|---|---|---|
| Docker Engine / Docker Desktop | 24 ou plus récent | exécute PostgreSQL, l'API et Adminer | oui (seul prérequis) |
| Docker Compose (module `docker compose`) | 2.20 ou plus récent | orchestre les trois services | oui, fourni avec Docker |
| Java (JDK Temurin) | 21 | compiler et lancer l'API hors Docker | non |
| Maven | 3.9 (fourni par `./mvnw`) | compilation hors Docker | non |
| PostgreSQL | 18 | base de données hors Docker | non |

## 2. Images Docker

| Image | Étiquette | Rôle |
|---|---|---|
| `maven` | `3.9.6-eclipse-temurin-21` | étape de compilation du `Dockerfile` |
| `eclipse-temurin` | `21-jre-jammy` | exécution de l'API (Java 21, Ubuntu 22.04) |
| `postgres` | `18` | base de données, même version majeure que la production (Aiven) |
| `adminer` | `6.3.2` | consultation de la base dans le navigateur (développement) |
| `mutuelle-api` | `1.12.2` | image de l'API construite par `docker compose build` |

## 3. Bibliothèques de l'application (`pom.xml`)

Parent : `org.springframework.boot:spring-boot-starter-parent` **4.1.0**, Java **21**.

### Exécution

| Dépendance | Version | Rôle dans le projet |
|---|---|---|
| `spring-boot-starter-webmvc` | 4.1.0 (BOM) | API REST, serveur Tomcat intégré |
| `spring-boot-starter-data-jpa` | 4.1.0 (BOM) | accès à la base par entités JPA (Hibernate) |
| `spring-boot-starter-validation` | 4.1.0 (BOM) | validation des requêtes (`@NotNull`, `@Email`…) |
| `spring-boot-starter-security` | 4.1.0 (BOM) | filtres de sécurité, droits par rôle |
| `spring-security-oauth2-resource-server` | 7.1.0 (BOM) | vérification des jetons JWT reçus |
| `spring-security-oauth2-jose` | 7.1.0 (BOM) | signature et lecture des jetons JWT |
| `spring-boot-starter-flyway` | 4.1.0 (BOM) | migrations de la base au démarrage |
| `flyway-database-postgresql` | 12.4.0 (BOM) | prise en charge de PostgreSQL par Flyway |
| `postgresql` | 42.7.11 (BOM) | pilote JDBC PostgreSQL |
| `springdoc-openapi-starter-webmvc-ui` | 2.8.5 | documentation Swagger (`/swagger-ui.html`) |
| `lombok` | 1.18.46 (BOM) | génération des accesseurs à la compilation (absent du jar livré) |
| `spring-boot-devtools` | 4.1.0 (BOM) | rechargement à chaud en développement (absent du jar livré) |

### Tests

| Dépendance | Version | Rôle |
|---|---|---|
| `spring-boot-starter-data-jpa-test` | 4.1.0 (BOM) | tests de la couche JPA |
| `spring-boot-starter-security-test` | 4.1.0 (BOM) | tests de la sécurité |
| `spring-boot-starter-validation-test` | 4.1.0 (BOM) | tests de la validation |
| `spring-boot-starter-webmvc-test` | 4.1.0 (BOM) | tests des contrôleurs |
| `h2` | 2.4.240 (BOM) | base en mémoire pour les tests |

### Principales bibliothèques apportées par les précédentes (transitives)

| Bibliothèque | Version |
|---|---|
| Spring Framework | 7.0.8 |
| Spring Security | 7.1.0 |
| Spring Data (BOM) | 2026.0.0 |
| Hibernate ORM | 7.4.1.Final |
| Hibernate Validator | 9.1.0.Final |
| Jakarta Persistence | 3.2.0 |
| Jakarta Validation | 3.1.1 |
| Apache Tomcat (intégré) | 11.0.22 |
| HikariCP (pool de connexions) | 7.0.2 |
| Jackson | 3.1.4 (annotations Jackson 2 : 2.21.4) |
| Logback | 1.5.34 |
| SLF4J | 2.0.18 |
| JUnit Jupiter (tests) | 6.0.3 |
| Mockito (tests) | 5.23.0 |
| AssertJ (tests) | 3.27.7 |

L'arbre complet, transitives comprises, s'obtient avec :

```bash
./mvnw dependency:tree            # arbre
./mvnw dependency:list -DincludeScope=runtime   # liste à plat de ce qui part dans le jar
```

## 4. Extensions de compilation (`pom.xml`, section `build`)

| Extension | Version | Rôle |
|---|---|---|
| `spring-boot-maven-plugin` | 4.1.0 (BOM) | produit le jar exécutable |
| `maven-compiler-plugin` | 3.15.0 (BOM) | compile Java 21, active Lombok |
| `flyway-maven-plugin` | 12.4.0 (BOM) | migrations manuelles (`./mvnw flyway:info`) |

## 5. Intégration continue (GitHub Actions)

| Action | Version | Utilisée par |
|---|---|---|
| `actions/checkout` | v5 | tous les workflows |
| `actions/setup-java` | v5 (Temurin 21) | `ci.yml` |
| `actions/upload-artifact` | v4 | `portable-kit.yml`, `load-test.yml` |
| Service `postgres` | 18 | `ci.yml`, `load-test.yml` |
| Service `mysql` | 8.4 | `ci.yml` (répétition de la copie MySQL vers PostgreSQL) |
| `pymysql`, `psycopg` (Python) | dernières versions | `scripts/tools/copy_mysql_to_postgresql.py` |
