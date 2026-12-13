#!/usr/bin/env python3
"""Recopie toutes les données de la base MySQL vers la base PostgreSQL de l'API.

Utilisé une seule fois, pour le passage de la production à PostgreSQL (version 1.4.0),
puis rejoué par la CI sur des données fictives pour vérifier la procédure.

  * La base PostgreSQL doit déjà contenir le schéma : démarrer l'API une fois dessus
    (Flyway crée les tables), puis l'arrêter.
  * Les tables PostgreSQL sont vidées puis remplies, dans l'ordre des clés étrangères,
    en une seule transaction : en cas d'erreur, rien n'est écrit.
  * Les valeurs sont converties selon le type de la colonne PostgreSQL : TINYINT(1) vers
    BOOLEAN, texte JSON vers JSONB. Les colonnes absentes de PostgreSQL (colonne générée
    exercice_en_cours de MySQL) sont ignorées.
  * Aucune donnée n'est affichée : seulement le nombre de lignes par table, lu des deux
    côtés après la copie, pour vérifier qu'il ne manque rien.

Connexions (variables d'environnement, jamais écrites dans le code) :
    MYSQL_HOST, MYSQL_PORT, MYSQL_DATABASE, MYSQL_USER, MYSQL_PASSWORD, MYSQL_SSL (true/false)
    POSTGRES_URL   ex. postgresql://user:motdepasse@hote:port/base?sslmode=require
    ou, sans URL (mot de passe quelconque, sans encodage) :
    PG_HOST, PG_PORT, PG_DATABASE, PG_USER, PG_PASSWORD (connexion chiffrée sslmode=require)

Dépendances : pip install pymysql "psycopg[binary]"
"""
import json
import os
import sys

import psycopg
import pymysql
from psycopg.types.json import Jsonb

# Ordre imposé par les clés étrangères
TABLES = [
    "membres", "postes", "parametres_generaux", "parametres_aides", "exercices",
    "versements", "sorties", "prets", "remboursements",
]


def mysql_connection():
    ssl = {"ssl": {}} if os.environ.get("MYSQL_SSL", "false").lower() == "true" else {}
    return pymysql.connect(
        host=os.environ["MYSQL_HOST"], port=int(os.environ.get("MYSQL_PORT", "3306")),
        user=os.environ["MYSQL_USER"], password=os.environ["MYSQL_PASSWORD"],
        database=os.environ["MYSQL_DATABASE"], charset="utf8mb4", **ssl)


def postgres_connection():
    if os.environ.get("POSTGRES_URL"):
        return psycopg.connect(os.environ["POSTGRES_URL"])
    return psycopg.connect(
        host=os.environ["PG_HOST"], port=int(os.environ.get("PG_PORT", "5432")),
        dbname=os.environ["PG_DATABASE"], user=os.environ["PG_USER"],
        password=os.environ["PG_PASSWORD"], sslmode="require")


def postgres_columns(cursor, table):
    cursor.execute(
        "SELECT column_name, data_type FROM information_schema.columns "
        "WHERE table_schema = 'public' AND table_name = %s ORDER BY ordinal_position", (table,))
    return dict(cursor.fetchall())


def convert(value, pg_type):
    if value is None:
        return None
    if pg_type == "boolean":
        return bool(value)
    if pg_type in ("jsonb", "json"):
        return Jsonb(json.loads(value) if isinstance(value, str) else value)
    return value


def main():
    source = mysql_connection()
    with postgres_connection() as target:
        with target.cursor() as pg:
            pg.execute("TRUNCATE " + ", ".join(TABLES) + " CASCADE")
            for table in TABLES:
                columns = postgres_columns(pg, table)
                if not columns:
                    sys.exit(f"table {table} absente de PostgreSQL : démarrer l'API une fois sur la base")
                with source.cursor() as my:
                    my.execute(f"SHOW COLUMNS FROM {table}")
                    # SHOW COLUMNS : nom en 1re position, « Extra » en 6e. Les colonnes calculées
                    # par MySQL (GENERATED, comme exercices.exercice_en_cours, remplacée dans
                    # PostgreSQL par un index unique partiel) ne contiennent aucune donnée propre.
                    described = my.fetchall()
                    mysql_names = {row[0] for row in described}
                    generated = {row[0] for row in described if "GENERATED" in str(row[5]).upper()}
                    # Aucune autre colonne MySQL ne doit être perdue en silence : on s'arrête avant
                    # d'enregistrer quoi que ce soit (seuls les noms de colonnes sont affichés)
                    lost = sorted(mysql_names - generated - set(columns))
                    if lost:
                        sys.exit(f"{table} : colonnes MySQL absentes de PostgreSQL : {', '.join(lost)}")
                    shared = [c for c in columns if c in mysql_names]
                    my.execute(f"SELECT {', '.join(shared)} FROM {table}")
                    rows = [tuple(convert(v, columns[c]) for v, c in zip(row, shared)) for row in my.fetchall()]
                placeholders = ", ".join(["%s"] * len(shared))
                pg.executemany(f"INSERT INTO {table} ({', '.join(shared)}) VALUES ({placeholders})", rows)
        target.commit()

        # Vérification : mêmes nombres de lignes des deux côtés
        missing = 0
        print(f"{'table':<22}{'MySQL':>8}{'PostgreSQL':>12}")
        with target.cursor() as pg, source.cursor() as my:
            for table in TABLES:
                my.execute(f"SELECT COUNT(*) FROM {table}")
                pg.execute(f"SELECT COUNT(*) FROM {table}")
                a, b = my.fetchone()[0], pg.fetchone()[0]
                print(f"{table:<22}{a:>8}{b:>12}{'' if a == b else '   DIFFERENCE'}")
                missing += a != b
    source.close()
    if missing:
        sys.exit(f"{missing} table(s) avec un nombre de lignes différent")
    print("copie complète")


def describe(error):
    """Cause d'un échec sans aucune valeur des tables : pour PostgreSQL, seuls le code
    d'erreur et les noms (table, colonne, contrainte) ; sinon la première ligne du message
    (erreurs de connexion MySQL)."""
    diag = getattr(error, "diag", None)
    if diag is not None:
        return (f"{type(error).__name__} : code {error.sqlstate}, table {diag.table_name}, "
                f"colonne {diag.column_name}, contrainte {diag.constraint_name}")
    text = str(error).strip()
    return f"{type(error).__name__} : {text.splitlines()[0][:200] if text else ''}"


if __name__ == "__main__":
    try:
        main()
    except SystemExit:
        raise
    except Exception as error:  # noqa: BLE001 - message volontairement réduit
        sys.exit(describe(error))
