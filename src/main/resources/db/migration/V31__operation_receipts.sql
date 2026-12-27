-- =============================================================================
-- V31 — Reçus d'opération et lien « Ce n'est pas moi » (tâche T11)
-- =============================================================================
-- Les protections d'avant l'opération (code secret, code reçu par courriel) ne
-- valent que si la personne est prévenue de ce qui s'est passé sur son compte.
-- Chaque opération donne donc lieu à un reçu, envoyé par courriel, portant un
-- lien qui permet de la contester.
--
-- Ce que fait le lien dépend de l'état de l'opération, et c'est tout l'intérêt
-- chez nous : le trésorier valide, donc une demande est presque toujours encore
-- en attente, et le lien l'ANNULE avant que l'argent ne bouge. Si elle est déjà
-- exécutée, il BLOQUE LE COMPTE et prévient le trésorier et le président, qui
-- traitent l'incident à la main. Il ne promet jamais un remboursement : nous ne
-- pouvons pas rendre un argent déjà sorti de la caisse.
--
-- L'empreinte du jeton est un SHA-256, et non un BCrypt comme pour les codes à
-- six chiffres. La raison est précise : BCrypt est lent EXPRÈS, pour protéger un
-- secret devinable — six chiffres, c'est un million de possibilités. Ici le
-- jeton fait 256 bits tirés au sort : il n'est pas devinable, et le hachage
-- n'a plus qu'à être déterministe pour qu'on puisse retrouver la ligne par son
-- empreinte, ce que BCrypt (sel aléatoire) ne permet pas.
-- =============================================================================

CREATE TABLE recus_operation (
    id               VARCHAR(36)  NOT NULL DEFAULT gen_random_uuid()::text,
    type_operation   VARCHAR(20)  NOT NULL,
    operation_id     VARCHAR(36)  NOT NULL,
    membre_id        VARCHAR(36)  NOT NULL,
    montant          NUMERIC(15,2) NOT NULL,
    -- Nom court de l'operation (epargne, retrait, pret...) : le reçu doit pouvoir dire
    -- DE QUOI il parle, et les trois tables d'operations ne partagent aucun champ commun
    -- qui le donne. Traduit a l'affichage par la cle « operation.<nom> ».
    libelle          VARCHAR(40),
    empreinte        VARCHAR(64)  NOT NULL,
    date_creation    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    date_fin         TIMESTAMP    NOT NULL,
    date_utilisation TIMESTAMP,
    suite            VARCHAR(20),
    CONSTRAINT pk_recus_operation PRIMARY KEY (id),
    CONSTRAINT fk_recus_operation_membre FOREIGN KEY (membre_id) REFERENCES membres(id),
    CONSTRAINT chk_recus_type_operation CHECK (type_operation IN ('VERSEMENT', 'SORTIE', 'REMBOURSEMENT')),
    CONSTRAINT chk_recus_suite CHECK (suite IS NULL OR suite IN ('ANNULEE', 'COMPTE_BLOQUE'))
);

-- Le lien est retrouvé par l'empreinte de son jeton, et par rien d'autre.
CREATE UNIQUE INDEX uq_recus_operation_empreinte ON recus_operation (empreinte);
-- Les reçus d'un membre, pour le registre des actions à venir (tâche T13).
CREATE INDEX idx_recus_operation_membre ON recus_operation (membre_id, date_creation DESC);

-- --- Blocage d'un compte après contestation --------------------------------
-- Distinct du verrouillage de la tâche T7, qui dure un quart d'heure après des
-- mots de passe faux, et distinct de la désactivation pour dette : ici c'est le
-- titulaire lui-même qui signale une opération qu'il n'a pas faite, et le compte
-- reste fermé jusqu'à ce que le bureau ait traité l'incident.
ALTER TABLE membres ADD COLUMN compte_bloque BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE membres ADD COLUMN date_blocage TIMESTAMP;
ALTER TABLE membres ADD COLUMN raison_blocage VARCHAR(200);
