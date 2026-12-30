-- =============================================================================
-- V36 — Paiements conduits par un operateur de telephonie (tache T16)
-- =============================================================================
-- La tache T19 a enregistre le CHOIX du moyen de paiement. Celle-ci conduit
-- reellement le paiement chez MTN MoMo ou Orange Money.
--
-- Les deux operateurs fonctionnent de la meme facon : on DEMANDE, et la reponse
-- arrive PLUS TARD. D'ou cette table : une demande de paiement est un objet qui
-- vit, pas un appel dont on lit le resultat.
--
-- Trois precautions, chacune payee par une erreur classique :
--
-- 1. « 202 Accepted » ne veut pas dire « paye ». L'etat vaut donc DEMANDE tant
--    que l'operateur n'a pas confirme, et aucune somme n'est creditee avant.
--
-- 2. La reference est DERIVEE de l'operation, pas tiree au hasard : rejouer une
--    demande avec une nouvelle reference ferait payer deux fois le membre.
--    L'unicite ci-dessous est ce qui l'empeche, meme en cas de double appel.
--
-- 3. Le rappel de l'operateur vient d'Internet, pas du membre. Seule l'empreinte
--    du jeton de rappel est conservee — le jeton lui-meme n'existe que dans
--    l'adresse envoyee a l'operateur. Et un rappel n'est jamais cru sur parole :
--    on reinterroge l'operateur avant de crediter.
-- =============================================================================

CREATE TABLE paiements_operateur (
    id                      VARCHAR(36)  NOT NULL PRIMARY KEY,
    reference               VARCHAR(36)  NOT NULL,
    type_operation          VARCHAR(20)  NOT NULL,
    operation_id            VARCHAR(36)  NOT NULL,
    membre_id               VARCHAR(36)  NOT NULL,
    operateur               VARCHAR(20)  NOT NULL,
    montant                 NUMERIC(15,2) NOT NULL,
    numero                  VARCHAR(20)  NOT NULL,
    etat                    VARCHAR(20)  NOT NULL,
    jeton_rappel_empreinte  VARCHAR(64),
    derniere_reponse        TEXT,
    date_demande            TIMESTAMP    NOT NULL,
    date_resultat           TIMESTAMP,
    date_derniere_interrogation TIMESTAMP,
    CONSTRAINT chk_paiements_type CHECK (type_operation IN ('VERSEMENT', 'SORTIE', 'REMBOURSEMENT')),
    CONSTRAINT chk_paiements_operateur CHECK (operateur IN ('MTN_MOMO', 'ORANGE_MONEY')),
    CONSTRAINT chk_paiements_etat CHECK (etat IN ('DEMANDE', 'ABOUTI', 'ECHOUE', 'EXPIRE')),
    CONSTRAINT chk_paiements_montant CHECK (montant > 0),
    CONSTRAINT fk_paiements_membre FOREIGN KEY (membre_id) REFERENCES membres (id)
);

-- La reference est la cle d'idempotence envoyee a l'operateur : deux lignes ne
-- peuvent pas la partager, sinon le membre serait debite deux fois.
CREATE UNIQUE INDEX ux_paiements_reference ON paiements_operateur (reference);

-- Une operation ne peut avoir qu'un paiement en cours ou abouti a la fois. Un
-- paiement echoue ou expire, lui, peut etre repris : c'est tout l'interet.
CREATE UNIQUE INDEX ux_paiements_operation_en_cours
    ON paiements_operateur (type_operation, operation_id)
    WHERE etat IN ('DEMANDE', 'ABOUTI');

-- La reprise interroge les paiements restes « demandes » : notre serveur dort
-- apres un quart d'heure sans visite, et un rappel recu pendant son sommeil est
-- perdu. L'interrogation n'est donc pas un filet de secours, c'est le mecanisme
-- principal ; le rappel n'est qu'un raccourci.
CREATE INDEX ix_paiements_reprise ON paiements_operateur (etat, date_demande);
