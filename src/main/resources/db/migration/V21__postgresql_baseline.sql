-- =============================================================================
-- Schéma de la Mutuelle pour PostgreSQL (version 1.4.0)
-- =============================================================================
-- Ce fichier crée d'un coup le schéma obtenu sous MySQL par les migrations V1 à V21
-- (conservées pour mémoire dans db/mysql-legacy). Il porte le numéro 21 pour que les
-- prochaines migrations continuent la même numérotation : V22, V23...
--
-- Différences voulues avec la version MySQL :
--   * types PostgreSQL : BOOLEAN au lieu de TINYINT(1), TIMESTAMP au lieu de DATETIME,
--     NUMERIC au lieu de DECIMAL, JSONB pour la répartition des intérêts d'un prêt ;
--   * identifiants par défaut générés par gen_random_uuid() (PostgreSQL 13 et plus) ;
--   * courriel des membres et identifiant des postes en CITEXT : comme sous MySQL, une
--     majuscule ne change ni la connexion ni l'unicité (Ernest.Mballa = ernest.mballa) ;
--   * « date de dernière connexion » mise à jour par un déclencheur, comme le faisait
--     ON UPDATE CURRENT_TIMESTAMP sous MySQL ;
--   * un seul exercice « en cours » garanti par un index unique partiel (sous MySQL :
--     colonne générée exercice_en_cours) ;
--   * statut « refuse_tr » autorisé pour un remboursement : le service le posait déjà au
--     refus du trésorier, mais la contrainte MySQL ne l'acceptait pas (refus impossible) ;
--   * index sur les clés étrangères, que MySQL créait seul et PostgreSQL non.
-- =============================================================================

CREATE EXTENSION IF NOT EXISTS citext;

-- Équivalent de ON UPDATE CURRENT_TIMESTAMP : la date est rafraîchie à chaque mise à jour,
-- sauf si la requête la fixe elle-même.
CREATE OR REPLACE FUNCTION refresh_last_connection_date() RETURNS trigger AS $$
BEGIN
    IF NEW.date_derniere_connexion IS NOT DISTINCT FROM OLD.date_derniere_connexion THEN
        NEW.date_derniere_connexion := CURRENT_TIMESTAMP;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- -----------------------------------------------------------------------------
-- Membres
-- -----------------------------------------------------------------------------
CREATE TABLE membres (
    id                      VARCHAR(36)   NOT NULL DEFAULT gen_random_uuid()::text,
    nom                     VARCHAR(255)  NOT NULL,
    prenom                  VARCHAR(255),
    couriel                 CITEXT        NOT NULL,
    telephone               VARCHAR(50)   NOT NULL,
    photo                   VARCHAR(512),
    mot_de_passe            VARCHAR(255)  NOT NULL,
    compte_verifie          BOOLEAN       NOT NULL DEFAULT FALSE,
    inscription_payee       BOOLEAN       NOT NULL DEFAULT FALSE,
    solidarite_payee        BOOLEAN       NOT NULL DEFAULT FALSE,
    dette_solidarite        NUMERIC(15,2) NOT NULL DEFAULT 150000.00,
    dette_inscription       NUMERIC(15,2) NOT NULL DEFAULT 50000.00,
    epargne                 NUMERIC(15,2) NOT NULL DEFAULT 0.00,
    interet                 NUMERIC(15,2) NOT NULL DEFAULT 0.00,
    dette                   NUMERIC(15,2) NOT NULL DEFAULT 0.00,
    etat                    VARCHAR(50)   NOT NULL DEFAULT 'non a jour',
    date_creation           TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    date_derniere_connexion TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_membres PRIMARY KEY (id),
    CONSTRAINT uq_membres_couriel UNIQUE (couriel),
    CONSTRAINT chk_membres_couriel CHECK (couriel ~ '^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$'),
    CONSTRAINT chk_membres_photo CHECK (photo IS NULL OR photo ~* '\.(jpe?g|png)$'),
    CONSTRAINT chk_membres_dette_solidarite CHECK (dette_solidarite >= 0.00),
    CONSTRAINT chk_membres_dette_inscription CHECK (dette_inscription >= 0.00),
    CONSTRAINT chk_membres_epargne CHECK (epargne >= 0.00),
    CONSTRAINT chk_membres_interet CHECK (interet >= 0.00),
    CONSTRAINT chk_membres_dette CHECK (dette >= 0.00),
    CONSTRAINT chk_membres_etat CHECK (etat IN ('Inactif', 'non a jour', 'a jour'))
);

CREATE TRIGGER trg_membres_last_connection BEFORE UPDATE ON membres
    FOR EACH ROW EXECUTE FUNCTION refresh_last_connection_date();

-- -----------------------------------------------------------------------------
-- Postes du bureau
-- -----------------------------------------------------------------------------
CREATE TABLE postes (
    id                      VARCHAR(36)  NOT NULL DEFAULT gen_random_uuid()::text,
    intitule                VARCHAR(50)  NOT NULL,
    description             TEXT,
    login                   CITEXT       NOT NULL,
    mot_de_passe            VARCHAR(255) NOT NULL,
    date_creation           TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    date_derniere_connexion TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    membre_id               VARCHAR(36)  NOT NULL,
    CONSTRAINT pk_postes PRIMARY KEY (id),
    CONSTRAINT uq_postes_intitule UNIQUE (intitule),
    CONSTRAINT uq_postes_login UNIQUE (login),
    CONSTRAINT chk_postes_login CHECK (login ~ '^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$'),
    CONSTRAINT chk_postes_intitule CHECK (intitule IN ('SECRETAIRE_GENERAL', 'TRESORIER', 'PRESIDENT', 'COMMISSAIRE_AUX_COMPTES')),
    CONSTRAINT fk_postes_membre FOREIGN KEY (membre_id) REFERENCES membres (id) ON DELETE RESTRICT ON UPDATE CASCADE
);
CREATE INDEX ix_postes_membre ON postes (membre_id);

CREATE TRIGGER trg_postes_last_connection BEFORE UPDATE ON postes
    FOR EACH ROW EXECUTE FUNCTION refresh_last_connection_date();

-- -----------------------------------------------------------------------------
-- Paramètres généraux (une seule ligne) et caisses
-- -----------------------------------------------------------------------------
CREATE TABLE parametres_generaux (
    id                      VARCHAR(36)   NOT NULL DEFAULT gen_random_uuid()::text,
    montant_inscription     NUMERIC(15,2) NOT NULL DEFAULT 50000.00,
    montant_solidarite      NUMERIC(15,2) NOT NULL DEFAULT 150000.00,
    taux_interet_emprunts   NUMERIC(5,4)  NOT NULL DEFAULT 0.0300,
    montant_penalite_retard NUMERIC(15,2) NOT NULL DEFAULT 15000.00,
    facteur_emprunt         INTEGER       NOT NULL DEFAULT 5,
    duree_maximale_emprunt  INTEGER       NOT NULL DEFAULT 3,
    mensualite_renflouement NUMERIC(15,2) NOT NULL DEFAULT 45000.00,
    nb_mois_renflouement    INTEGER       NOT NULL DEFAULT 12,
    complement_renflouement NUMERIC(15,2) NOT NULL DEFAULT 60000.00,
    forfait_renflouement    NUMERIC(15,2) NOT NULL DEFAULT 150000.00,
    caisse_inscriptions     NUMERIC(15,2) NOT NULL DEFAULT 0.00,
    caisse_solidarites      NUMERIC(15,2) NOT NULL DEFAULT 0.00,
    caisse_epargnes         NUMERIC(15,2) NOT NULL DEFAULT 0.00,
    singleton_guard         SMALLINT      NOT NULL DEFAULT 1,
    CONSTRAINT pk_parametres_generaux PRIMARY KEY (id),
    CONSTRAINT uq_parametres_singleton UNIQUE (singleton_guard),
    CONSTRAINT chk_parametres_singleton CHECK (singleton_guard = 1),
    CONSTRAINT chk_parametres_caisse_solidarites CHECK (caisse_solidarites >= 0.00),
    CONSTRAINT chk_parametres_caisse_epargnes CHECK (caisse_epargnes >= 0.00)
);

-- Configuration par défaut (la seule ligne autorisée)
INSERT INTO parametres_generaux (montant_inscription, montant_solidarite, taux_interet_emprunts, montant_penalite_retard, facteur_emprunt)
VALUES (50000.00, 150000.00, 0.0300, 15000.00, 5);

-- -----------------------------------------------------------------------------
-- Types d'aides
-- -----------------------------------------------------------------------------
CREATE TABLE parametres_aides (
    id        VARCHAR(36)   NOT NULL DEFAULT gen_random_uuid()::text,
    type_aide VARCHAR(100)  NOT NULL,
    montant   NUMERIC(15,2) NOT NULL,
    CONSTRAINT pk_parametres_aides PRIMARY KEY (id),
    CONSTRAINT uq_parametres_aides_type UNIQUE (type_aide),
    CONSTRAINT chk_parametres_aides_montant CHECK (montant > 0.00)
);

INSERT INTO parametres_aides (type_aide, montant) VALUES
    ('deces', 500000.00),
    ('maladie', 100000.00),
    ('mariage', 50000.00);

-- -----------------------------------------------------------------------------
-- Exercices
-- -----------------------------------------------------------------------------
CREATE TABLE exercices (
    id               VARCHAR(36)   NOT NULL DEFAULT gen_random_uuid()::text,
    date_ouverture   TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    date_fermeture   TIMESTAMP,
    statut           VARCHAR(50)   NOT NULL DEFAULT 'en cours',
    part_inscription NUMERIC(15,2),
    part_solidarite  NUMERIC(15,2),
    CONSTRAINT pk_exercices PRIMARY KEY (id),
    CONSTRAINT chk_exercices_statut CHECK (statut IN ('en cours', 'ferme'))
);
-- Un seul exercice ouvert à la fois
CREATE UNIQUE INDEX uq_exercice_en_cours ON exercices (statut) WHERE statut = 'en cours';

-- -----------------------------------------------------------------------------
-- Versements (entrées d'argent)
-- -----------------------------------------------------------------------------
CREATE TABLE versements (
    id             VARCHAR(36)   NOT NULL DEFAULT gen_random_uuid()::text,
    montant        NUMERIC(15,2) NOT NULL,
    date_versement TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    membre_id      VARCHAR(36)   NOT NULL,
    exercice_id    VARCHAR(36),
    raison         VARCHAR(50)   NOT NULL,
    statut         VARCHAR(50)   NOT NULL,
    description    VARCHAR(512),
    CONSTRAINT pk_versements PRIMARY KEY (id),
    CONSTRAINT fk_versements_membre FOREIGN KEY (membre_id) REFERENCES membres (id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_versements_exercice FOREIGN KEY (exercice_id) REFERENCES exercices (id),
    CONSTRAINT chk_versements_montant CHECK (montant > 0.00),
    CONSTRAINT chk_versements_raison CHECK (raison IN ('inscription', 'epargne', 'solidarite', 'remboursement')),
    CONSTRAINT chk_versements_statut CHECK (statut IN ('en_attente', 'accepte', 'refuse'))
);
CREATE INDEX ix_versements_membre ON versements (membre_id);
CREATE INDEX ix_versements_exercice ON versements (exercice_id);

-- -----------------------------------------------------------------------------
-- Sorties (aides, retraits, prêts demandés)
-- -----------------------------------------------------------------------------
CREATE TABLE sorties (
    id          VARCHAR(36)   NOT NULL DEFAULT gen_random_uuid()::text,
    montant     NUMERIC(15,2) NOT NULL,
    date_sortie TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    membre_id   VARCHAR(36)   NOT NULL,
    exercice_id VARCHAR(36),
    raison      VARCHAR(255)  NOT NULL,
    statut      VARCHAR(50)   NOT NULL DEFAULT 'en_attente_secretaire_general',
    CONSTRAINT pk_sorties PRIMARY KEY (id),
    CONSTRAINT fk_sorties_membre FOREIGN KEY (membre_id) REFERENCES membres (id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_sorties_exercice FOREIGN KEY (exercice_id) REFERENCES exercices (id),
    CONSTRAINT chk_sorties_montant CHECK (montant > 0.00),
    CONSTRAINT chk_sorties_statut CHECK (statut IN (
        'en_attente_secretaire_general',
        'en_attente_tresorier',
        'accepte_par_sg_refuse_par_tr',
        'accepte_par_sg_accepte_par_tr',
        'refuse_par_sg_accepte_par_tr',
        'refuse_par_sg_refuse_par_tr',
        'recue_par_membre'
    ))
);
CREATE INDEX ix_sorties_membre ON sorties (membre_id);
CREATE INDEX ix_sorties_exercice ON sorties (exercice_id);

-- -----------------------------------------------------------------------------
-- Prêts
-- -----------------------------------------------------------------------------
CREATE TABLE prets (
    id                   VARCHAR(36)   NOT NULL DEFAULT gen_random_uuid()::text,
    montant              NUMERIC(15,2) NOT NULL,
    date_pret            TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    membre_id            VARCHAR(36)   NOT NULL,
    exercice_id          VARCHAR(36),
    raison               VARCHAR(255)  NOT NULL,
    montant_a_rembourser NUMERIC(15,2) NOT NULL,
    date_echeance        TIMESTAMP     NOT NULL,
    statut               VARCHAR(50)   NOT NULL DEFAULT 'non rembourse',
    date_remboursement   TIMESTAMP,
    -- Part de chaque épargnant dans les intérêts du prêt : { "id membre": part (0 à 1) }
    liste_creatiers      JSONB,
    CONSTRAINT pk_prets PRIMARY KEY (id),
    CONSTRAINT fk_prets_membre FOREIGN KEY (membre_id) REFERENCES membres (id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_prets_exercice FOREIGN KEY (exercice_id) REFERENCES exercices (id),
    CONSTRAINT chk_prets_montant CHECK (montant > 0.00),
    CONSTRAINT chk_prets_montant_a_rembourser CHECK (montant_a_rembourser > 0.00),
    CONSTRAINT chk_prets_statut CHECK (statut IN ('rembourse', 'non rembourse'))
);
CREATE INDEX ix_prets_membre ON prets (membre_id);
CREATE INDEX ix_prets_exercice ON prets (exercice_id);

-- -----------------------------------------------------------------------------
-- Remboursements
-- -----------------------------------------------------------------------------
CREATE TABLE remboursements (
    id                 VARCHAR(36)   NOT NULL DEFAULT gen_random_uuid()::text,
    date_remboursement TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    pret_id            VARCHAR(36)   NOT NULL,
    exercice_id        VARCHAR(36),
    montant            NUMERIC(15,2) NOT NULL,
    statut             VARCHAR(50)   NOT NULL DEFAULT 'en_attente_tr',
    CONSTRAINT pk_remboursements PRIMARY KEY (id),
    CONSTRAINT fk_remboursements_pret FOREIGN KEY (pret_id) REFERENCES prets (id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_remboursements_exercice FOREIGN KEY (exercice_id) REFERENCES exercices (id),
    CONSTRAINT chk_remboursements_montant CHECK (montant > 0.00),
    CONSTRAINT chk_remboursements_statut CHECK (statut IN ('en_attente_tr', 'valide_tr', 'refuse_tr'))
);
CREATE INDEX ix_remboursements_pret ON remboursements (pret_id);
CREATE INDEX ix_remboursements_exercice ON remboursements (exercice_id);
