-- =============================================================================
-- V23 — Langue préférée du compte (tâche T2)
-- =============================================================================
-- L'application sait déjà dire dans quelle langue répondre : elle l'indique dans
-- l'en-tête de chaque demande. Mais un courriel ou une notification part sans
-- qu'aucune demande soit en cours (rappel d'échéance, compte créé, alerte) : il
-- faut alors savoir dans quelle langue écrire à cette personne. C'est ce que
-- cette colonne retient.
--
-- Nom en français, comme le reste de la table : mélanger « preferred_language »
-- à « dette_inscription » ne rendrait service à personne. Deux valeurs
-- seulement, 'fr' et 'en', contrôlées par une contrainte : une langue sans
-- traduction donnerait des messages à moitié traduits.
--
-- 'fr' par défaut : c'est la langue de la mutuelle, et celle des membres déjà
-- en base, dont aucun n'a exprimé de préférence.
-- =============================================================================

ALTER TABLE membres ADD COLUMN langue_preferee VARCHAR(2) NOT NULL DEFAULT 'fr';

ALTER TABLE membres ADD CONSTRAINT ck_membres_langue_preferee
    CHECK (langue_preferee IN ('fr', 'en'));
