-- =============================================================================
-- V29 — Changement et oubli du mot de passe (tâche T10)
-- =============================================================================
-- Deux manques dans le logiciel reçu : on ne pouvait pas récupérer un mot de
-- passe oublié — il fallait demander au secrétariat de le changer en base — et
-- un mot de passe changé ne fermait aucune session : la personne qui connaissait
-- l'ancien restait connectée sur son téléphone, indéfiniment.
--
-- « version_jeton » ferme ce second trou. Le numéro est recopié dans chaque
-- jeton délivré ; l'incrémenter rend d'un coup caducs tous les jetons déjà en
-- circulation, sur tous les téléphones. C'est ce qui donne un sens au
-- changement de mot de passe : sans cela, il ne protège de rien.
--
-- « doit_changer_mot_de_passe » sert au mot de passe provisoire : celui que le
-- secrétaire général attribue à un membre dont l'adresse n'est pas vérifiée, et
-- qui ne peut donc pas recevoir de code.
-- =============================================================================

ALTER TABLE membres ADD COLUMN version_jeton INT NOT NULL DEFAULT 0;
ALTER TABLE membres ADD COLUMN doit_changer_mot_de_passe BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE postes  ADD COLUMN version_jeton INT NOT NULL DEFAULT 0;
ALTER TABLE postes  ADD COLUMN doit_changer_mot_de_passe BOOLEAN NOT NULL DEFAULT FALSE;

-- --- Quota de demandes de code -----------------------------------------------
-- Le mot de passe oublié envoie un courriel à chaque demande. Sans quota, taper
-- l'adresse de quelqu'un en boucle remplit sa boîte aux lettres et abîme la
-- réputation du domaine d'expédition. Trois demandes par heure et par compte
-- suffisent largement, y compris quand le premier courriel se perd.
--
-- La date de première demande est séparée de « date_creation » : la ligne est
-- réutilisée d'une demande à l'autre, alors que la fenêtre d'une heure, elle,
-- redémarre. Les lignes déjà en base (tâche T9) l'ont à NULL, ce que le code lit
-- comme « fenêtre écoulée », donc comme une première demande.
ALTER TABLE codes_usage_unique ADD COLUMN demandes INT NOT NULL DEFAULT 0;
ALTER TABLE codes_usage_unique ADD COLUMN date_premiere_demande TIMESTAMP;
