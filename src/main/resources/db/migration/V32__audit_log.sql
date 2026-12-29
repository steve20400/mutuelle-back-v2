-- =============================================================================
-- V32 — Journal des opérations et journal de sécurité (tâche T13)
-- =============================================================================
-- Le logiciel reçu ne gardait aucune trace de qui avait fait quoi. Le président
-- et le commissaire aux comptes n'avaient donc aucun moyen de contrôler le
-- bureau autrement qu'en croyant sur parole — ce qui, dans une structure qui
-- manie l'argent de soixante et une personnes, est précisément ce qu'un
-- commissaire aux comptes est là pour ne pas faire.
--
-- DEUX JOURNAUX SÉPARÉS, et c'est voulu :
--
--   * « journal_operations » enregistre les actes du bureau et les demandes des
--     membres. Il est lu par le président et le commissaire aux comptes.
--
--   * « journal_securite » enregistre ce qui ne concerne QUE le titulaire d'un
--     compte : ses connexions, ses changements de mot de passe ou de code
--     secret. Lui seul le voit. Mettre ces lignes dans le journal général
--     donnerait au bureau une vue sur la vie privée des comptes, sans aucun
--     rapport avec le contrôle des finances.
--
--   * EXCEPTION : une réinitialisation faite PAR le secrétaire général va dans
--     le journal général. Ce n'est plus la vie privée d'un titulaire, c'est
--     l'action d'un membre du bureau sur le compte d'un autre.
--
-- AUCUNE VALEUR SECRÈTE N'Y FIGURE JAMAIS : ni mot de passe, ni code secret, ni
-- code à usage unique, ni jeton. Les journaux disent qu'un mot de passe a
-- changé, jamais lequel.
--
-- AJOUT SEULEMENT. Le déclencheur ci-dessous refuse tout UPDATE et tout DELETE.
-- Un journal qu'on peut réécrire ne prouve rien : ni un bogue de notre part, ni
-- un membre du bureau mal intentionné, ni même quelqu'un qui aurait la main sur
-- l'application ne peuvent effacer une ligne. Seul un accès administrateur à la
-- base, capable de supprimer le déclencheur, le pourrait — et cela laisse des
-- traces côté hébergeur.
-- =============================================================================

CREATE TABLE journal_operations (
    id              VARCHAR(36)  NOT NULL DEFAULT gen_random_uuid()::text,
    date_action     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    -- Qui agit : MEMBRE ou POSTE, son identifiant, et son intitulé pour que la
    -- ligne reste lisible même si le poste change de titulaire plus tard.
    type_acteur     VARCHAR(10)  NOT NULL,
    acteur_id       VARCHAR(36),
    role_acteur     VARCHAR(40),
    -- 60 et non 40 : le plus long nom d'action en fait deja 39, et une ligne de
    -- journal qui ne s'ecrit pas fait echouer l'operation qu'elle devait tracer.
    action          VARCHAR(60)  NOT NULL,
    -- Sur quoi : versement, sortie, membre, paramètres...
    type_cible      VARCHAR(20),
    cible_id        VARCHAR(36),
    -- Le membre concerné, pour filtrer le journal par personne.
    membre_id       VARCHAR(36),
    montant         NUMERIC(15,2),
    statut_avant    VARCHAR(50),
    statut_apres    VARCHAR(50),
    details         JSONB,
    adresse_ip      VARCHAR(45),
    appareil        VARCHAR(200),
    CONSTRAINT pk_journal_operations PRIMARY KEY (id),
    CONSTRAINT chk_journal_type_acteur CHECK (type_acteur IN ('MEMBRE', 'POSTE', 'SYSTEME'))
);

-- Lecture par période, par type d'action, par membre : ce sont les trois filtres
-- de l'écran du journal.
CREATE INDEX idx_journal_operations_date ON journal_operations (date_action DESC);
CREATE INDEX idx_journal_operations_membre ON journal_operations (membre_id, date_action DESC);
CREATE INDEX idx_journal_operations_action ON journal_operations (action, date_action DESC);

CREATE TABLE journal_securite (
    id            VARCHAR(36) NOT NULL DEFAULT gen_random_uuid()::text,
    date_action   TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    type_compte   VARCHAR(10) NOT NULL,
    compte_id     VARCHAR(36) NOT NULL,
    action        VARCHAR(60) NOT NULL,
    adresse_ip    VARCHAR(45),
    appareil      VARCHAR(200),
    CONSTRAINT pk_journal_securite PRIMARY KEY (id),
    CONSTRAINT chk_journal_securite_type CHECK (type_compte IN ('MEMBRE', 'POSTE'))
);

CREATE INDEX idx_journal_securite_compte ON journal_securite (type_compte, compte_id, date_action DESC);

-- --- Ajout seulement --------------------------------------------------------
CREATE OR REPLACE FUNCTION refuser_modification_journal() RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'Le journal % est en ajout seulement : % refuse.', TG_TABLE_NAME, TG_OP
        USING ERRCODE = 'check_violation';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_journal_operations_ajout_seulement
    BEFORE UPDATE OR DELETE ON journal_operations
    FOR EACH ROW EXECUTE FUNCTION refuser_modification_journal();

CREATE TRIGGER trg_journal_securite_ajout_seulement
    BEFORE UPDATE OR DELETE ON journal_securite
    FOR EACH ROW EXECUTE FUNCTION refuser_modification_journal();
