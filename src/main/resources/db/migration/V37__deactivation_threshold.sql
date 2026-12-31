-- =============================================================================
-- V37 — Le seuil de desactivation rejoint les parametres (suite de T20)
-- =============================================================================
-- La tache T20 a desactive le compte dont la dette de solidarite atteint
-- 250 000 FCFA. Ce montant etait ecrit a DEUX endroits du programme : dans
-- l'entite Membre et dans la requete qui recalcule les etats a l'ouverture d'un
-- exercice. Le changer supposait de le changer aux deux, et personne au bureau
-- ne pouvait verifier lequel s'appliquait.
--
-- C'est une regle de la mutuelle, pas une constante technique : elle se decide
-- en assemblee, comme les bornes de montant de la tache T6 et le seuil des
-- operations sensibles de la tache T11. Elle rejoint donc les parametres.
--
-- La valeur par defaut est celle qui s'appliquait : rien ne change pour les
-- comptes existants.
-- =============================================================================

ALTER TABLE parametres_generaux
    ADD COLUMN seuil_desactivation NUMERIC(15,2) NOT NULL DEFAULT 250000.00;

-- Un seuil nul ou negatif desactiverait tous les comptes des la premiere dette.
ALTER TABLE parametres_generaux
    ADD CONSTRAINT chk_parametres_seuil_desactivation CHECK (seuil_desactivation > 0);
