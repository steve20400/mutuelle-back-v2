-- =============================================================================
-- V26 — Verrouillage du compte après des mots de passe faux (tâche T7)
-- =============================================================================
-- Rien n'empêchait d'essayer les mots de passe un par un : chaque tentative
-- fausse renvoyait simplement « identifiant ou mot de passe incorrect », sans
-- fin ni trace. Avec des mots de passe courts comme ceux des comptes de test,
-- un script les trouve en quelques minutes.
--
-- Même principe que le code secret (V24), mais sur la connexion : cinq mots de
-- passe faux de suite et le compte refuse la connexion pendant quinze minutes.
-- Les deux sortes de comptes sont concernées, membre comme poste du bureau.
--
-- Le compteur repart à zéro dès qu'une connexion réussit : ce sont bien cinq
-- échecs CONSÉCUTIFS, et non cinq échecs dans la vie du compte.
-- =============================================================================

ALTER TABLE membres ADD COLUMN failed_login_attempts INT NOT NULL DEFAULT 0;
ALTER TABLE membres ADD COLUMN login_locked_until    TIMESTAMP;

ALTER TABLE postes  ADD COLUMN failed_login_attempts INT NOT NULL DEFAULT 0;
ALTER TABLE postes  ADD COLUMN login_locked_until    TIMESTAMP;
