-- =============================================================================
-- V35 — Moyen de paiement choisi pour chaque opération (tâche T19)
-- =============================================================================
-- Demande de Steve : l'arrivée du Mobile Money (MTN MoMo, Orange Money) NE
-- REMPLACE PAS le paiement direct. Pour chaque opération, la personne choisit :
-- Mobile Money, ou espèces remises de la main à la main au trésorier, au
-- secrétaire général ou à un responsable désigné. Et ce choix doit être
-- enregistré.
--
-- Pourquoi cela compte, au-delà du confort : aujourd'hui, le trésorier valide un
-- versement « quand il a reçu la somme », sans que rien ne dise COMMENT elle est
-- arrivée ni À QUI. Le jour où une somme manque, personne ne peut dire si elle
-- devait passer par l'opérateur ou par les mains de quelqu'un. Le journal de la
-- tâche T13 dit qui a validé ; il ne disait pas par où l'argent est passé.
--
-- La colonne reste facultative : les opérations déjà enregistrées n'ont jamais
-- porté cette information, et on n'invente pas un choix que personne n'a fait.
-- L'application la renseignera pour les nouvelles.
--
-- Choisir « Mobile Money » ici n'est PAS un paiement : c'est une intention. Le
-- paiement par l'opérateur est la tâche T16, qui n'est pas faite.
-- =============================================================================

ALTER TABLE versements ADD COLUMN moyen_paiement VARCHAR(20);
ALTER TABLE versements ADD COLUMN remis_a VARCHAR(40);
ALTER TABLE sorties    ADD COLUMN moyen_paiement VARCHAR(20);
ALTER TABLE sorties    ADD COLUMN remis_a VARCHAR(40);
ALTER TABLE remboursements ADD COLUMN moyen_paiement VARCHAR(20);
ALTER TABLE remboursements ADD COLUMN remis_a VARCHAR(40);

ALTER TABLE versements ADD CONSTRAINT chk_versements_moyen
    CHECK (moyen_paiement IS NULL OR moyen_paiement IN ('MOBILE_MONEY', 'ESPECES'));
ALTER TABLE sorties ADD CONSTRAINT chk_sorties_moyen
    CHECK (moyen_paiement IS NULL OR moyen_paiement IN ('MOBILE_MONEY', 'ESPECES'));
ALTER TABLE remboursements ADD CONSTRAINT chk_remboursements_moyen
    CHECK (moyen_paiement IS NULL OR moyen_paiement IN ('MOBILE_MONEY', 'ESPECES'));

-- « remis_a » n'a de sens qu'en espèces : en Mobile Money, l'argent ne passe par
-- les mains de personne. Une ligne qui prétendrait les deux serait incohérente.
ALTER TABLE versements ADD CONSTRAINT chk_versements_remis_a
    CHECK (moyen_paiement <> 'MOBILE_MONEY' OR remis_a IS NULL);
ALTER TABLE sorties ADD CONSTRAINT chk_sorties_remis_a
    CHECK (moyen_paiement <> 'MOBILE_MONEY' OR remis_a IS NULL);
ALTER TABLE remboursements ADD CONSTRAINT chk_remboursements_remis_a
    CHECK (moyen_paiement <> 'MOBILE_MONEY' OR remis_a IS NULL);
