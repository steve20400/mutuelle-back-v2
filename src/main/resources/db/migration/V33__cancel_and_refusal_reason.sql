-- =============================================================================
-- V33 — Annulation par le demandeur et motif de refus obligatoire (tâche T15)
-- =============================================================================
-- Deux manques que la relecture des parcours a mis en évidence.
--
-- 1. UN MEMBRE NE POUVAIT PAS ANNULER SA PROPRE DEMANDE. Une épargne déclarée
--    par erreur, un retrait demandé puis plus nécessaire : il fallait demander
--    au trésorier de la refuser, c'est-à-dire déranger quelqu'un pour défaire
--    ce qu'on vient de faire. L'annulation n'est possible que tant que la
--    demande attend : une fois validée, l'argent a bougé.
--
-- 2. UN REFUS N'AVAIT PAS DE MOTIF. Le membre voyait « demande refusée » sans
--    savoir pourquoi, et n'avait d'autre recours que d'aller demander. Le motif
--    devient obligatoire et lui est montré.
--
-- Le statut « annule » est ajouté aux contraintes des deux tables. Un statut que
-- le programme écrit mais que la base refuse donne une erreur incompréhensible
-- au moment où le membre appuie sur le bouton — c'est arrivé à la version 1.13,
-- avec les types de compte écrits en minuscules.
-- =============================================================================

-- --- Statut « annule » ------------------------------------------------------
ALTER TABLE versements DROP CONSTRAINT chk_versements_statut;
ALTER TABLE versements ADD CONSTRAINT chk_versements_statut
    CHECK (statut IN ('en_attente', 'accepte', 'refuse', 'annule'));

ALTER TABLE sorties DROP CONSTRAINT chk_sorties_statut;
ALTER TABLE sorties ADD CONSTRAINT chk_sorties_statut CHECK (statut IN (
    'en_attente_secretaire_general',
    'en_attente_tresorier',
    'accepte_par_sg_refuse_par_tr',
    'accepte_par_sg_accepte_par_tr',
    'refuse_par_sg_accepte_par_tr',
    'refuse_par_sg_refuse_par_tr',
    'recue_par_membre',
    'annule'
));

-- --- Motif de refus ---------------------------------------------------------
-- Rempli au moment du refus, et montré au membre. Nul pour tout ce qui n'a pas
-- été refusé, et pour les refus antérieurs à cette version : on n'invente pas un
-- motif qui n'a jamais été donné.
ALTER TABLE versements      ADD COLUMN motif_refus VARCHAR(300);
ALTER TABLE sorties         ADD COLUMN motif_refus VARCHAR(300);
ALTER TABLE remboursements  ADD COLUMN motif_refus VARCHAR(300);
