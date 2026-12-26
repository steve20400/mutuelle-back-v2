-- =============================================================================
-- V24 — Code secret lié au compte (tâche T4)
-- =============================================================================
-- Le code secret était jusqu'ici enregistré dans le téléphone, sous une clé
-- unique et partagée : sur un téléphone utilisé par deux personnes, la seconde
-- déverrouillait le compte de la première. Il appartient désormais au COMPTE :
-- on le crée à la première connexion, et on saisit le même sur n'importe quel
-- téléphone.
--
-- Les deux sortes de comptes en ont un : un membre, et un poste du bureau, qui
-- se connecte avec ses propres identifiants.
--
-- Le code n'est jamais enregistré en clair : pin_hash contient une empreinte
-- BCrypt, comme les mots de passe (60 caractères, 100 par prudence).
-- pin_failed_attempts et pin_locked_until portent le blocage après cinq essais.
--
-- La fiche T4 proposait V23 : ce numéro a été pris entre-temps par la langue
-- préférée (tâche T2).
-- =============================================================================

ALTER TABLE membres ADD COLUMN pin_hash            VARCHAR(100);
ALTER TABLE membres ADD COLUMN pin_failed_attempts INT NOT NULL DEFAULT 0;
ALTER TABLE membres ADD COLUMN pin_locked_until    TIMESTAMP;

ALTER TABLE postes  ADD COLUMN pin_hash            VARCHAR(100);
ALTER TABLE postes  ADD COLUMN pin_failed_attempts INT NOT NULL DEFAULT 0;
ALTER TABLE postes  ADD COLUMN pin_locked_until    TIMESTAMP;
