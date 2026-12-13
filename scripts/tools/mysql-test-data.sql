-- Données de test fictives au format MySQL (version 1.3.0) : utilisées seulement par la CI
-- pour vérifier la copie MySQL vers PostgreSQL (scripts/tools/copy_mysql_to_postgresql.py).
-- =============================================================================
-- Données de test FICTIVES de la Mutuelle (environnement de développement et CI)
-- =============================================================================
--
-- Chargées par Flyway uniquement quand FLYWAY_LOCATIONS contient
-- classpath:db/test-data (Docker Compose, scripts d'installation, CI).
-- La production ne les charge jamais : son FLYWAY_LOCATIONS se limite au schéma.
--
-- Toutes les personnes ci-dessous sont inventées. Les adresses utilisent le domaine
-- réservé « .test » (RFC 2606), qui ne peut appartenir à personne.
--
-- Comptes de connexion (mot de passe commun : Test2026!) :
--   Bureau  secretaire.general@mutuelle.test  tresorier@mutuelle.test
--           president@mutuelle.test           commissaire@mutuelle.test
--   Membres prenom.nom@mutuelle.test (voir la table ci-dessous)
--   laure.djoumessi@mutuelle.test garde le mot de passe provisoire MonMot2Passe!
--   pour tester le changement imposé à la première connexion.
--
-- Migration « répétable » (préfixe R__) : Flyway l'exécute après le schéma, puis
-- à nouveau seulement si ce fichier change. Les identifiants sont fixes et chaque
-- insertion ignore une ligne déjà présente : une seconde exécution ne duplique rien.
-- Pour repartir de zéro : docker compose down -v (supprime le volume de la base).
--
-- Les montants sont cohérents entre eux, comme si l'application les avait produits :
--   caisse des inscriptions = 7 × 20 000            = 140 000
--   caisse des solidarités  = 6 × 45 000            = 270 000
--   caisse des épargnes     = 1 500 000 épargnés − (200 000 prêtés − 6 000 d'intérêts)
--                             + 50 000 remboursés   = 1 356 000
--   intérêts du prêt (3 %)  = 6 000, répartis entre les épargnants au prorata
-- =============================================================================

-- Mots de passe hachés avec BCrypt (coût 10), comme le fait PasswordService
SET @test_password = '$2b$10$xH5QXBeP42Qnqgewlon2ves8DuhbKc5qIDHRJ00WvLPf27.EEpL3i';       -- Test2026!
SET @temporary_password = '$2b$10$oCFmVd0CHJH9OZKJcVuswOTtLnk9ixPG6NplH5ztMe3sAlsZBRlYy'; -- MonMot2Passe!

-- -----------------------------------------------------------------------------
-- 1. Membres : chaque profil couvre un cas de l'application
-- -----------------------------------------------------------------------------
INSERT INTO membres (id, nom, prenom, couriel, telephone, mot_de_passe, compte_verifie,
                     inscription_payee, solidarite_payee, dette_inscription, dette_solidarite,
                     epargne, interet, dette, etat, date_creation)
VALUES
-- Membres du bureau, à jour
('10000000-0000-4000-8000-000000000001', 'Mballa',    'Ernest',   'ernest.mballa@mutuelle.test',     '690000001', @test_password,       1, 1, 1,     0.00,      0.00, 300000.00, 1285.71,      0.00, 'a jour',     DATE_SUB(NOW(), INTERVAL 14 MONTH)),
('10000000-0000-4000-8000-000000000002', 'Ngo Bassa', 'Claire',   'claire.ngobassa@mutuelle.test',   '690000002', @test_password,       1, 1, 1,     0.00,      0.00, 450000.00, 1928.57,      0.00, 'a jour',     DATE_SUB(NOW(), INTERVAL 14 MONTH)),
('10000000-0000-4000-8000-000000000003', 'Fotso',     'Jean',     'jean.fotso@mutuelle.test',        '690000003', @test_password,       1, 1, 1,     0.00,      0.00, 250000.00, 1071.43,      0.00, 'a jour',     DATE_SUB(NOW(), INTERVAL 13 MONTH)),
('10000000-0000-4000-8000-000000000004', 'Ekotto',    'Marie',    'marie.ekotto@mutuelle.test',      '690000004', @test_password,       1, 1, 1,     0.00,      0.00, 200000.00,  857.14,      0.00, 'a jour',     DATE_SUB(NOW(), INTERVAL 13 MONTH)),
-- Emprunteur : prêt de 200 000 en cours, 50 000 déjà remboursés
('10000000-0000-4000-8000-000000000005', 'Tchoupo',   'Alain',    'alain.tchoupo@mutuelle.test',     '690000005', @test_password,       1, 1, 1,     0.00,      0.00, 100000.00,    0.00, 150000.00, 'a jour',     DATE_SUB(NOW(), INTERVAL 12 MONTH)),
-- Solidarité non versée : « non a jour », une épargne en attente de validation
('10000000-0000-4000-8000-000000000006', 'Nana',      'Brigitte', 'brigitte.nana@mutuelle.test',     '690000006', @test_password,       1, 1, 0,     0.00,  45000.00,  50000.00,  214.29,      0.00, 'non a jour', DATE_SUB(NOW(), INTERVAL 10 MONTH)),
-- Rien versé pour l'exercice : inscription en attente, épargne refusée
('10000000-0000-4000-8000-000000000007', 'Essomba',   'Didier',   'didier.essomba@mutuelle.test',    '690000007', @test_password,       1, 0, 0, 20000.00,  45000.00,      0.00,    0.00,      0.00, 'non a jour', DATE_SUB(NOW(), INTERVAL 9 MONTH)),
-- À jour, demande d'aide maladie en attente
('10000000-0000-4000-8000-000000000008', 'Abega',     'Sandrine', 'sandrine.abega@mutuelle.test',    '690000008', @test_password,       1, 1, 1,     0.00,      0.00, 150000.00,  642.86,      0.00, 'a jour',     DATE_SUB(NOW(), INTERVAL 8 MONTH)),
-- Dette de solidarité ≥ 250 000 : membre inactif
('10000000-0000-4000-8000-000000000009', 'Kamga',     'Hervé',    'herve.kamga@mutuelle.test',       '690000009', @test_password,       1, 0, 0, 20000.00, 250000.00,      0.00,    0.00,      0.00, 'Inactif',    DATE_SUB(NOW(), INTERVAL 20 MONTH)),
-- Nouveau membre : compte non vérifié, mot de passe provisoire
('10000000-0000-4000-8000-000000000010', 'Djoumessi', 'Laure',    'laure.djoumessi@mutuelle.test',   '690000010', @temporary_password, 0, 0, 0, 20000.00,  45000.00,      0.00,    0.00,      0.00, 'non a jour', DATE_SUB(NOW(), INTERVAL 3 DAY))
ON DUPLICATE KEY UPDATE id = id;

-- -----------------------------------------------------------------------------
-- 2. Postes du bureau (comptes d'administration)
-- -----------------------------------------------------------------------------
INSERT INTO postes (id, intitule, description, login, mot_de_passe, membre_id)
VALUES
('20000000-0000-4000-8000-000000000001', 'SECRETAIRE_GENERAL',      'Gestion des membres et premier visa des sorties', 'secretaire.general@mutuelle.test', @test_password, '10000000-0000-4000-8000-000000000001'),
('20000000-0000-4000-8000-000000000002', 'TRESORIER',               'Validation des versements et des sorties',        'tresorier@mutuelle.test',          @test_password, '10000000-0000-4000-8000-000000000002'),
('20000000-0000-4000-8000-000000000003', 'PRESIDENT',               'Supervision de la mutuelle',                       'president@mutuelle.test',          @test_password, '10000000-0000-4000-8000-000000000003'),
('20000000-0000-4000-8000-000000000004', 'COMMISSAIRE_AUX_COMPTES', 'Contrôle des comptes',                             'commissaire@mutuelle.test',        @test_password, '10000000-0000-4000-8000-000000000004')
ON DUPLICATE KEY UPDATE id = id;

-- -----------------------------------------------------------------------------
-- 3. Exercice en cours, avec les parts de renflouement mémorisées à l'ouverture
-- -----------------------------------------------------------------------------
INSERT INTO exercices (id, date_ouverture, statut, part_inscription, part_solidarite)
VALUES ('30000000-0000-4000-8000-000000000001', DATE_SUB(NOW(), INTERVAL 4 MONTH), 'en cours', 20000.00, 45000.00)
ON DUPLICATE KEY UPDATE id = id;

SET @fiscal_year = '30000000-0000-4000-8000-000000000001';

-- -----------------------------------------------------------------------------
-- 4. Versements (historique des membres et file d'attente du trésorier)
-- -----------------------------------------------------------------------------
INSERT INTO versements (id, montant, date_versement, membre_id, exercice_id, raison, statut, description)
VALUES
-- Parts d'inscription de l'exercice
('40000000-0000-4000-8000-000000000001',  20000.00, DATE_SUB(NOW(), INTERVAL 118 DAY), '10000000-0000-4000-8000-000000000001', @fiscal_year, 'inscription', 'accepte', NULL),
('40000000-0000-4000-8000-000000000002',  20000.00, DATE_SUB(NOW(), INTERVAL 118 DAY), '10000000-0000-4000-8000-000000000002', @fiscal_year, 'inscription', 'accepte', NULL),
('40000000-0000-4000-8000-000000000003',  20000.00, DATE_SUB(NOW(), INTERVAL 117 DAY), '10000000-0000-4000-8000-000000000003', @fiscal_year, 'inscription', 'accepte', NULL),
('40000000-0000-4000-8000-000000000004',  20000.00, DATE_SUB(NOW(), INTERVAL 116 DAY), '10000000-0000-4000-8000-000000000004', @fiscal_year, 'inscription', 'accepte', NULL),
('40000000-0000-4000-8000-000000000005',  20000.00, DATE_SUB(NOW(), INTERVAL 115 DAY), '10000000-0000-4000-8000-000000000005', @fiscal_year, 'inscription', 'accepte', NULL),
('40000000-0000-4000-8000-000000000006',  20000.00, DATE_SUB(NOW(), INTERVAL 110 DAY), '10000000-0000-4000-8000-000000000006', @fiscal_year, 'inscription', 'accepte', NULL),
('40000000-0000-4000-8000-000000000007',  20000.00, DATE_SUB(NOW(), INTERVAL 105 DAY), '10000000-0000-4000-8000-000000000008', @fiscal_year, 'inscription', 'accepte', NULL),
-- Parts de solidarité de l'exercice
('40000000-0000-4000-8000-000000000011',  45000.00, DATE_SUB(NOW(), INTERVAL 112 DAY), '10000000-0000-4000-8000-000000000001', @fiscal_year, 'solidarite', 'accepte', NULL),
('40000000-0000-4000-8000-000000000012',  45000.00, DATE_SUB(NOW(), INTERVAL 112 DAY), '10000000-0000-4000-8000-000000000002', @fiscal_year, 'solidarite', 'accepte', NULL),
('40000000-0000-4000-8000-000000000013',  45000.00, DATE_SUB(NOW(), INTERVAL 111 DAY), '10000000-0000-4000-8000-000000000003', @fiscal_year, 'solidarite', 'accepte', NULL),
('40000000-0000-4000-8000-000000000014',  45000.00, DATE_SUB(NOW(), INTERVAL 110 DAY), '10000000-0000-4000-8000-000000000004', @fiscal_year, 'solidarite', 'accepte', NULL),
('40000000-0000-4000-8000-000000000015',  45000.00, DATE_SUB(NOW(), INTERVAL 108 DAY), '10000000-0000-4000-8000-000000000005', @fiscal_year, 'solidarite', 'accepte', NULL),
('40000000-0000-4000-8000-000000000016',  45000.00, DATE_SUB(NOW(), INTERVAL 100 DAY), '10000000-0000-4000-8000-000000000008', @fiscal_year, 'solidarite', 'accepte', NULL),
-- Épargnes validées (leur somme par membre égale l'épargne du membre)
('40000000-0000-4000-8000-000000000021', 200000.00, DATE_SUB(NOW(), INTERVAL 100 DAY), '10000000-0000-4000-8000-000000000001', @fiscal_year, 'epargne', 'accepte', 'Épargne du premier trimestre'),
('40000000-0000-4000-8000-000000000022', 100000.00, DATE_SUB(NOW(), INTERVAL 70 DAY),  '10000000-0000-4000-8000-000000000001', @fiscal_year, 'epargne', 'accepte', NULL),
('40000000-0000-4000-8000-000000000023', 250000.00, DATE_SUB(NOW(), INTERVAL 99 DAY),  '10000000-0000-4000-8000-000000000002', @fiscal_year, 'epargne', 'accepte', NULL),
('40000000-0000-4000-8000-000000000024', 200000.00, DATE_SUB(NOW(), INTERVAL 69 DAY),  '10000000-0000-4000-8000-000000000002', @fiscal_year, 'epargne', 'accepte', NULL),
('40000000-0000-4000-8000-000000000025', 250000.00, DATE_SUB(NOW(), INTERVAL 95 DAY),  '10000000-0000-4000-8000-000000000003', @fiscal_year, 'epargne', 'accepte', NULL),
('40000000-0000-4000-8000-000000000026', 200000.00, DATE_SUB(NOW(), INTERVAL 90 DAY),  '10000000-0000-4000-8000-000000000004', @fiscal_year, 'epargne', 'accepte', NULL),
('40000000-0000-4000-8000-000000000027', 100000.00, DATE_SUB(NOW(), INTERVAL 88 DAY),  '10000000-0000-4000-8000-000000000005', @fiscal_year, 'epargne', 'accepte', NULL),
('40000000-0000-4000-8000-000000000028',  50000.00, DATE_SUB(NOW(), INTERVAL 80 DAY),  '10000000-0000-4000-8000-000000000006', @fiscal_year, 'epargne', 'accepte', NULL),
('40000000-0000-4000-8000-000000000029', 150000.00, DATE_SUB(NOW(), INTERVAL 75 DAY),  '10000000-0000-4000-8000-000000000008', @fiscal_year, 'epargne', 'accepte', NULL),
-- File d'attente du trésorier
('40000000-0000-4000-8000-000000000031',  10000.00, DATE_SUB(NOW(), INTERVAL 2 DAY),   '10000000-0000-4000-8000-000000000006', @fiscal_year, 'epargne', 'en_attente', 'Dépôt Mobile Money'),
('40000000-0000-4000-8000-000000000032',  20000.00, DATE_SUB(NOW(), INTERVAL 1 DAY),   '10000000-0000-4000-8000-000000000007', @fiscal_year, 'inscription', 'en_attente', NULL),
-- Demande refusée, visible dans l'historique du membre
('40000000-0000-4000-8000-000000000041',   5000.00, DATE_SUB(NOW(), INTERVAL 30 DAY),  '10000000-0000-4000-8000-000000000007', @fiscal_year, 'epargne', 'refuse', 'Référence de paiement introuvable')
ON DUPLICATE KEY UPDATE id = id;

-- -----------------------------------------------------------------------------
-- 5. Sorties : un prêt accordé, une aide et un retrait en cours de validation
-- -----------------------------------------------------------------------------
INSERT INTO sorties (id, montant, date_sortie, membre_id, exercice_id, raison, statut)
VALUES
('50000000-0000-4000-8000-000000000001', 200000.00, DATE_SUB(NOW(), INTERVAL 60 DAY), '10000000-0000-4000-8000-000000000005', @fiscal_year, 'pret',         'accepte_par_sg_accepte_par_tr'),
('50000000-0000-4000-8000-000000000002', 100000.00, DATE_SUB(NOW(), INTERVAL 3 DAY),  '10000000-0000-4000-8000-000000000008', @fiscal_year, 'aide_maladie', 'en_attente_secretaire_general'),
('50000000-0000-4000-8000-000000000003',  20000.00, DATE_SUB(NOW(), INTERVAL 1 DAY),  '10000000-0000-4000-8000-000000000003', @fiscal_year, 'retrait',      'en_attente_tresorier')
ON DUPLICATE KEY UPDATE id = id;

-- -----------------------------------------------------------------------------
-- 6. Prêt en cours et ses remboursements
-- -----------------------------------------------------------------------------
-- Parts des créanciers : épargne de chacun / épargne totale des autres membres (1 400 000)
INSERT INTO prets (id, montant, date_pret, membre_id, exercice_id, raison, montant_a_rembourser,
                   date_echeance, statut, liste_creatiers)
VALUES ('60000000-0000-4000-8000-000000000001', 200000.00, DATE_SUB(NOW(), INTERVAL 60 DAY),
        '10000000-0000-4000-8000-000000000005', @fiscal_year, 'Emprunt', 200000.00,
        DATE_ADD(DATE_SUB(NOW(), INTERVAL 60 DAY), INTERVAL 3 MONTH), 'non rembourse',
        JSON_OBJECT('10000000-0000-4000-8000-000000000001', 0.214285714285714,
                    '10000000-0000-4000-8000-000000000002', 0.321428571428571,
                    '10000000-0000-4000-8000-000000000003', 0.178571428571429,
                    '10000000-0000-4000-8000-000000000004', 0.142857142857143,
                    '10000000-0000-4000-8000-000000000006', 0.035714285714286,
                    '10000000-0000-4000-8000-000000000008', 0.107142857142857))
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO remboursements (id, date_remboursement, pret_id, exercice_id, montant, statut)
VALUES
('70000000-0000-4000-8000-000000000001', DATE_SUB(NOW(), INTERVAL 30 DAY), '60000000-0000-4000-8000-000000000001', @fiscal_year, 50000.00, 'valide_tr'),
('70000000-0000-4000-8000-000000000002', DATE_SUB(NOW(), INTERVAL 2 DAY),  '60000000-0000-4000-8000-000000000001', @fiscal_year, 25000.00, 'en_attente_tr')
ON DUPLICATE KEY UPDATE id = id;

-- -----------------------------------------------------------------------------
-- 7. Soldes des caisses (la ligne unique de parametres_generaux vient de V1)
-- -----------------------------------------------------------------------------
UPDATE parametres_generaux
SET caisse_inscriptions = 140000.00,
    caisse_solidarites  = 270000.00,
    caisse_epargnes     = 1356000.00
WHERE singleton_guard = 1;
