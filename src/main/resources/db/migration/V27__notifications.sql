-- =============================================================================
-- V27 — Notifications (tâche T8)
-- =============================================================================
-- Le logiciel reçu écrivait ses notifications dans les journaux du serveur, sous
-- la forme « [NOTIFICATION - TRESORIER] Nouveau versement… ». Personne ne les
-- lisait : un trésorier devait ouvrir l'application et deviner qu'une demande
-- l'attendait. Les notifications sont désormais enregistrées, consultables, et
-- envoyées sur le téléphone.
--
-- Noms en français comme tout le reste du schéma. La fiche les écrivait en
-- anglais ; mélanger « device_tokens » à « parametres_generaux » n'aiderait
-- personne, et le contrat de l'API est en français (décision déjà prise pour
-- langue_preferee en V23 et les bornes de montants en V25).
--
-- « type_compte » vaut 'MEMBRE' ou 'POSTE', en majuscules comme les autres
-- énumérations du schéma (intitule des postes, statuts) : c'est le nom de la
-- constante que Hibernate écrit. Les deux sortes de comptes se
-- connectent séparément, et un téléphone peut servir aux deux.
-- =============================================================================

-- Jetons des téléphones, un par appareil et par compte -------------------------
CREATE TABLE jetons_appareils (
    id              VARCHAR(36)  NOT NULL DEFAULT gen_random_uuid()::text,
    type_compte     VARCHAR(10)  NOT NULL,
    compte_id       VARCHAR(36)  NOT NULL,
    jeton           VARCHAR(255) NOT NULL,
    plateforme      VARCHAR(20)  NOT NULL DEFAULT 'android',
    langue          VARCHAR(2)   NOT NULL DEFAULT 'fr',
    date_creation   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    date_dernier_vu TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_jetons_appareils PRIMARY KEY (id),
    -- Un même jeton ne peut désigner qu'un appareil : s'il réapparaît pour un
    -- autre compte, c'est que le téléphone a changé de main, et l'ancien lien
    -- doit disparaître plutôt que de recevoir les notifications de quelqu'un d'autre.
    CONSTRAINT uq_jetons_appareils_jeton UNIQUE (jeton),
    CONSTRAINT chk_jetons_appareils_type CHECK (type_compte IN ('MEMBRE', 'POSTE')),
    CONSTRAINT chk_jetons_appareils_langue CHECK (langue IN ('fr', 'en'))
);
CREATE INDEX idx_jetons_appareils_compte ON jetons_appareils (type_compte, compte_id);

-- Notifications enregistrées, pour le centre de notifications ------------------
-- Le texte n'est pas stocké : seulement le type et ses valeurs. Une notification
-- de l'an dernier s'affiche ainsi dans la langue choisie aujourd'hui, et un
-- changement de formulation s'applique à tout l'historique.
CREATE TABLE notifications (
    id            VARCHAR(36) NOT NULL DEFAULT gen_random_uuid()::text,
    type_compte   VARCHAR(10) NOT NULL,
    compte_id     VARCHAR(36) NOT NULL,
    type          VARCHAR(50) NOT NULL,
    parametres    JSONB       NOT NULL DEFAULT '{}'::jsonb,
    route         VARCHAR(200),
    date_creation TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    date_lecture  TIMESTAMP,
    CONSTRAINT pk_notifications PRIMARY KEY (id),
    CONSTRAINT chk_notifications_type_compte CHECK (type_compte IN ('MEMBRE', 'POSTE'))
);
CREATE INDEX idx_notifications_compte ON notifications (type_compte, compte_id, date_creation DESC);

-- Préférences, par compte et par type de notification --------------------------
CREATE TABLE preferences_notifications (
    type_compte VARCHAR(10) NOT NULL,
    compte_id   VARCHAR(36) NOT NULL,
    type        VARCHAR(50) NOT NULL,
    push        BOOLEAN     NOT NULL DEFAULT TRUE,
    courriel    BOOLEAN     NOT NULL DEFAULT FALSE,
    son         VARCHAR(30) NOT NULL DEFAULT 'mutuelle-default',
    CONSTRAINT pk_preferences_notifications PRIMARY KEY (type_compte, compte_id, type),
    CONSTRAINT chk_preferences_type_compte CHECK (type_compte IN ('MEMBRE', 'POSTE'))
);

-- Rappels déjà envoyés, pour ne pas les répéter --------------------------------
-- « decalage_jours » vaut 7, 3, 1 ou 0 : un rappel J-7 et un rappel J-1 sont deux
-- lignes différentes pour la même échéance.
CREATE TABLE rappels_envoyes (
    type           VARCHAR(50) NOT NULL,
    cible_id       VARCHAR(36) NOT NULL,
    decalage_jours INT         NOT NULL,
    date_envoi     TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_rappels_envoyes PRIMARY KEY (type, cible_id, decalage_jours)
);

-- Date limite de la solidarité, fixée par le secrétaire général ----------------
-- Sans elle, aucun rappel de solidarité n'est possible : on ne sait pas de quand
-- compter. Laissée vide sur les exercices existants, les rappels ne concernant
-- alors que les emprunts.
ALTER TABLE exercices ADD COLUMN date_limite_solidarite DATE;
