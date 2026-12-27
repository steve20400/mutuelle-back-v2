-- =============================================================================
-- V28 — Vérification des adresses courriel (tâche T9)
-- =============================================================================
-- Le logiciel reçu n'envoyait aucun courriel. Avant d'en envoyer, il faut savoir
-- à quelles adresses on peut écrire : sur les 61 vrais membres, 42 ont une
-- adresse fictive en @mutuelle.com, saisie pour remplir le formulaire. Écrire à
-- ces adresses ferait rejeter nos envois et abîmerait la réputation du domaine.
--
-- D'où la règle : tant qu'une adresse n'est pas vérifiée, RIEN d'autre que le
-- code de vérification n'y est envoyé.
--
-- Les codes sont à usage unique, valables dix minutes, et enregistrés sous forme
-- d'empreinte : un code en clair en base serait lisible par qui accède à la base.
-- La table sert aussi au mot de passe oublié (tâche T10), d'où la colonne
-- « usage ».
-- =============================================================================

ALTER TABLE membres ADD COLUMN courriel_verifie BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE membres ADD COLUMN date_verification_courriel TIMESTAMP;

CREATE TABLE codes_usage_unique (
    id            VARCHAR(36)  NOT NULL DEFAULT gen_random_uuid()::text,
    type_compte   VARCHAR(10)  NOT NULL,
    compte_id     VARCHAR(36)  NOT NULL,
    usage_prevu   VARCHAR(40)  NOT NULL,
    empreinte     VARCHAR(100) NOT NULL,
    date_creation TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    date_fin      TIMESTAMP    NOT NULL,
    essais        INT          NOT NULL DEFAULT 0,
    CONSTRAINT pk_codes_usage_unique PRIMARY KEY (id),
    CONSTRAINT chk_codes_type_compte CHECK (type_compte IN ('MEMBRE', 'POSTE'))
);
-- Un seul code valable à la fois par compte et par usage : en demander un nouveau
-- remplace le précédent, sinon cinq demandes donneraient cinq codes acceptés.
CREATE UNIQUE INDEX uq_codes_usage_unique_compte
    ON codes_usage_unique (type_compte, compte_id, usage_prevu);
