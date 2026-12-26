-- =============================================================================
-- V22 — Verrou optimiste sur les tables modifiables (tâche T0)
-- =============================================================================
-- Deux validations simultanées de la même opération passaient toutes les deux :
-- la campagne de montée en charge du 26/11/2026 avait mesuré 9 à 10 acceptations
-- sur 20 validations concurrentes du même versement, chacune écrasant la
-- précédente (mise à jour perdue). Le contrôle de statut en tête de service ne
-- suffit pas : les deux transactions le franchissent avant que l'une écrive.
--
-- La colonne « version » est lue avec la ligne et comparée au moment de l'écriture.
-- Hibernate (@Version) l'incrémente à chaque modification : la seconde écriture ne
-- trouve plus sa version, échoue, et l'API répond 409 OPERATION_ALREADY_PROCESSED.
--
-- DEFAULT 0 pour que les lignes déjà en base, production comprise, soient valides
-- sans reprise de données.
-- =============================================================================

ALTER TABLE membres        ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE exercices      ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE versements     ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE sorties        ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE prets          ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE remboursements ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
