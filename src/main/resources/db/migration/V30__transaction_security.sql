-- =============================================================================
-- V30 — Niveaux de sécurité des transactions (tâche T11)
-- =============================================================================
-- Réponse à la question posée en évaluation : « à quoi sert le courriel si
-- l'argent est déjà parti ? ». Une vérification ne vaut que AVANT que l'argent
-- bouge. Les opérations portent désormais un niveau déclaré dans le code ; ce
-- qui ne peut pas l'être, c'est le seuil à partir duquel un montant rend une
-- opération sensible quel que soit son type — il se décide en assemblée, et
-- doit donc se régler sans toucher au programme.
--
-- 100 000 FCFA par défaut, comme le proposait le document des tâches. À zéro,
-- le seuil ne s'applique pas : seul le niveau déclaré compte.
-- =============================================================================

ALTER TABLE parametres_generaux
    ADD COLUMN seuil_operation_sensible NUMERIC(15,2) NOT NULL DEFAULT 100000.00;

ALTER TABLE parametres_generaux
    ADD CONSTRAINT chk_seuil_operation_sensible CHECK (seuil_operation_sensible >= 0);
