-- =============================================================================
-- V34 — Inscription par lien envoyé par courriel (tâche T18)
-- =============================================================================
-- Le secrétaire général saisissait lui-même chaque membre : nom, prénom,
-- adresse, téléphone. La mutuelle vise environ deux cents membres. Outre le
-- temps que cela prend, c'est lui qui se trompe sur le nom ou le numéro de
-- quelqu'un d'autre, et c'est le membre qui en subit les conséquences — une
-- adresse mal recopiée, et plus aucun courriel n'arrive.
--
-- Désormais : le secrétaire général envoie un lien à une ou plusieurs adresses,
-- chaque personne remplit sa propre fiche, et il n'a plus qu'à valider.
--
-- Le lien est une page web, et non un écran de l'application : la personne
-- invitée n'a pas encore l'application, et c'est justement ce qu'on lui demande
-- de rejoindre. Même raison que pour la page « Ce n'est pas moi » (tâche T11).
--
-- Le jeton est conservé sous forme d'empreinte SHA-256 : il fait 256 bits tirés
-- au sort, il n'est donc pas devinable, et le hachage n'a qu'à être déterministe
-- pour qu'on retrouve la ligne. Même raisonnement qu'à la migration V31.
-- =============================================================================

CREATE TABLE invitations_inscription (
    id                VARCHAR(36)  NOT NULL DEFAULT gen_random_uuid()::text,
    -- L'adresse invitée. CITEXT comme les autres adresses : « A@b.c » et « a@b.c »
    -- sont la même personne.
    courriel          CITEXT       NOT NULL,
    empreinte         VARCHAR(64)  NOT NULL,
    statut            VARCHAR(20)  NOT NULL DEFAULT 'ENVOYEE',
    date_creation     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    date_fin          TIMESTAMP    NOT NULL,
    date_remplissage  TIMESTAMP,
    date_decision     TIMESTAMP,
    -- Le poste qui a invité, pour le journal des opérations.
    invite_par        VARCHAR(36),
    -- Ce que la personne a rempli elle-même. Nul tant qu'elle ne l'a pas fait.
    nom               VARCHAR(100),
    prenom            VARCHAR(100),
    telephone         VARCHAR(20),
    -- Renseigné au refus, et montré à personne d'autre qu'au bureau : l'invité
    -- n'a pas de compte où le lire.
    motif_refus       VARCHAR(300),
    -- Renseigné à la validation : le membre qui en est né.
    membre_id         VARCHAR(36),
    CONSTRAINT pk_invitations_inscription PRIMARY KEY (id),
    CONSTRAINT fk_invitations_membre FOREIGN KEY (membre_id) REFERENCES membres (id),
    CONSTRAINT chk_invitations_statut CHECK (statut IN ('ENVOYEE', 'REMPLIE', 'VALIDEE', 'REFUSEE'))
);

-- Le lien est retrouvé par l'empreinte de son jeton, et par rien d'autre.
CREATE UNIQUE INDEX uq_invitations_empreinte ON invitations_inscription (empreinte);
-- Une seule invitation en cours par adresse : réinviter quelqu'un remplace son lien,
-- sinon deux liens ouvriraient deux fiches pour la même personne.
CREATE UNIQUE INDEX uq_invitations_courriel_en_cours
    ON invitations_inscription (courriel) WHERE statut IN ('ENVOYEE', 'REMPLIE');
-- La liste du secrétaire général, triée par arrivée.
CREATE INDEX idx_invitations_statut ON invitations_inscription (statut, date_creation DESC);
