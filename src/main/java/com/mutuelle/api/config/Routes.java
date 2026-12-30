package com.mutuelle.api.config;

/**
 * Table des routes de l'API : chaque adresse de base n'est écrite qu'ici.
 *
 * <p>Les contrôleurs s'y rattachent par {@code @RequestMapping(Routes.MEMBRES)}, puis
 * déclarent leurs sous-chemins ({@code /{id}}, {@code /en-attente}…). La sécurité, le
 * CORS, la documentation Swagger et les notifications temps réel utilisent les mêmes
 * constantes : renommer une route se fait en un seul endroit.</p>
 *
 * <p>La liste détaillée de toutes les routes, méthode par méthode, est publiée par Swagger
 * ({@code /swagger-ui.html}) et récapitulée dans docs/ROUTES-API.md.</p>
 */
public final class Routes {

    private Routes() {
    }

    /** Préfixe commun à toutes les routes de l'API. */
    public static final String API = "/api";

    // -------------------------------------------------------------------------
    // 1. Santé et documentation
    // -------------------------------------------------------------------------
    /** Sonde de santé, utilisée par l'application mobile pour réveiller le serveur. */
    public static final String HELLO = API + "/hello";
    public static final String SWAGGER_UI = "/swagger-ui/**";
    public static final String SWAGGER_PAGE = "/swagger-ui.html";
    public static final String OPENAPI = "/v3/api-docs/**";

    // -------------------------------------------------------------------------
    // 2. Authentification
    // -------------------------------------------------------------------------
    public static final String AUTH = API + "/auth";

    // -------------------------------------------------------------------------
    // 3. Membres
    // -------------------------------------------------------------------------
    public static final String MEMBERS = API + "/membres";

    // -------------------------------------------------------------------------
    // 4. Entrées d'argent : versements
    // -------------------------------------------------------------------------
    public static final String PAYMENTS = API + "/versements";

    // -------------------------------------------------------------------------
    // 5. Sorties d'argent : demandes, prêts, remboursements
    // -------------------------------------------------------------------------
    public static final String DISBURSEMENTS = API + "/sorties";
    public static final String LOANS = API + "/prets";
    public static final String REPAYMENTS = API + "/remboursements";

    // -------------------------------------------------------------------------
    // 6. Administration de la mutuelle
    // -------------------------------------------------------------------------
    public static final String FISCAL_YEARS = API + "/exercices";
    public static final String SETTINGS = API + "/parametres";
    public static final String AID_SETTINGS = API + "/aides-parametres";
    public static final String POSITIONS = API + "/postes";

    /**
     * Journal des opérations (tâche T13), lu par le président et le commissaire aux comptes.
     *
     * <p>En français comme les autres adresses qui désignent une notion de la mutuelle — le
     * document des tâches l'écrivait {@code /api/audit-log}, mais {@code /api/membres},
     * {@code /api/versements} et {@code /api/exercices} sont en français, et le journal est une
     * notion du même ordre, que le président consulte.</p>
     */
    public static final String JOURNAL = API + "/journal";

    /** Assistant qui guide dans l'application (tâche T14). */
    public static final String ASSISTANT = API + "/assistant";

    // -------------------------------------------------------------------------
    // 7. Temps réel et outils de démonstration
    // -------------------------------------------------------------------------
    /** Flux d'événements (SSE) qui prévient les écrans ouverts d'un changement de données. */
    public static final String EVENTS = API + "/events";

    /** Centre de notifications, téléphones enregistrés et préférences (tâche T8). */
    public static final String NOTIFICATIONS = API + "/notifications";
    /** Horloge simulée, pour tester les échéances sans attendre. */
    public static final String SIMULATION = API + "/simulation";

    /**
     * Page du contrôle anti-robot (tâche T7). Hors de {@code /api} : c'est une page web,
     * ouverte dans une vue par l'application, et non un appel de l'API.
     */
    public static final String CAPTCHA = "/captcha";

    /**
     * Page « Ce n'est pas moi », ouverte depuis le reçu d'une opération (tâche T11). Hors de
     * {@code /api} et sans jeton : elle s'ouvre dans un navigateur, depuis un courriel, où son
     * titulaire n'est pas forcément connecté. C'est le jeton du lien qui autorise.
     */
    public static final String NOT_ME = "/pas-moi";

    /**
     * Formulaire d'inscription, ouvert depuis le lien envoyé par le secrétaire général (T18).
     * Hors de {@code /api} et sans jeton de connexion, pour une raison simple : la personne
     * invitée n'a pas encore de compte, c'est précisément ce qu'on lui propose.
     */
    public static final String INSCRIPTION = "/inscription";

    /** Paiements conduits par un opérateur de téléphonie (tâche T16). */
    public static final String OPERATOR_PAYMENTS = API + "/paiements";

    /**
     * Rappels des opérateurs, sous {@link #OPERATOR_PAYMENTS}.
     *
     * <p>Sans jeton de connexion : c'est l'opérateur qui appelle, pas le membre. Le jeton de
     * l'adresse montre que l'appel vient bien de lui — et rien de plus : la décision se prend en
     * réinterrogeant l'opérateur, jamais sur la foi de ce que le rappel annonce.</p>
     */
    public static final String OPERATOR_CALLBACKS = OPERATOR_PAYMENTS + "/rappel/**";
}
