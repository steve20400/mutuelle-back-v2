-- =============================================================================
-- V25 — Bornes des montants, réglables par le secrétaire général (tâche T6)
-- =============================================================================
-- Jusqu'ici, une demande n'était refusée que si son montant était nul ou négatif.
-- L'épargne n'avait aucun plafond, et les colonnes étant en NUMERIC(15,2), un
-- montant d'au moins dix mille milliards faisait répondre une erreur 500 : la
-- base refusait d'écrire la ligne, après que tout le reste eut été calculé.
--
-- Les bornes vivent ici, et non dans le code, parce que ce sont des décisions de
-- la mutuelle : le secrétaire général les modifie dans l'écran des paramètres,
-- sans qu'on recompile quoi que ce soit.
--
-- Valeurs de départ proposées : 500 FCFA au minimum, 5 000 000 au maximum. Elles
-- se discutent en assemblée, pas ici.
--
-- Pas de maximum pour le remboursement ni pour la solidarité : ils sont déjà
-- plafonnés par ce que la personne doit réellement. Pas de bornes non plus pour
-- l'inscription : son montant doit être exactement celui de la dette.
-- =============================================================================

ALTER TABLE parametres_generaux
    ADD COLUMN montant_min_epargne       NUMERIC(15,2) NOT NULL DEFAULT 500.00,
    ADD COLUMN montant_max_epargne       NUMERIC(15,2) NOT NULL DEFAULT 5000000.00,
    ADD COLUMN montant_min_emprunt       NUMERIC(15,2) NOT NULL DEFAULT 500.00,
    ADD COLUMN montant_max_emprunt       NUMERIC(15,2) NOT NULL DEFAULT 5000000.00,
    ADD COLUMN montant_min_retrait       NUMERIC(15,2) NOT NULL DEFAULT 500.00,
    ADD COLUMN montant_max_retrait       NUMERIC(15,2) NOT NULL DEFAULT 5000000.00,
    ADD COLUMN montant_min_remboursement NUMERIC(15,2) NOT NULL DEFAULT 500.00,
    ADD COLUMN montant_min_solidarite    NUMERIC(15,2) NOT NULL DEFAULT 500.00;

-- Un maximum au-dessous du minimum rendrait toute demande impossible : la base
-- refuse la combinaison plutôt que de laisser découvrir le blocage à l'usage.
ALTER TABLE parametres_generaux
    ADD CONSTRAINT chk_parametres_bornes_epargne CHECK (montant_max_epargne >= montant_min_epargne),
    ADD CONSTRAINT chk_parametres_bornes_emprunt CHECK (montant_max_emprunt >= montant_min_emprunt),
    ADD CONSTRAINT chk_parametres_bornes_retrait CHECK (montant_max_retrait >= montant_min_retrait);
