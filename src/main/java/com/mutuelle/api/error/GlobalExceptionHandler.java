package com.mutuelle.api.error;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Donne une forme unique à toutes les réponses d'erreur de l'API (tâche T0).
 *
 * <p>Avant cette tâche, une erreur pouvait arriver au client sous trois formes : du texte
 * brut, un objet {@code {success:false, message}} ou la page d'erreur de Spring. Le mobile
 * ne pouvait donc pas réagir autrement qu'en affichant un texte, et seulement quand il y
 * en avait un. Désormais toute erreur, prévue ou non, sort en {@code ProblemDetail}
 * (RFC 9457) avec trois propriétés ajoutées :</p>
 *
 * <pre>
 * { "type": "about:blank", "status": 400, "code": "AMOUNT_TOO_HIGH",
 *   "params": { "max": 500000 }, "message": "Le montant dépasse 500 000 FCFA." }
 * </pre>
 *
 * <p>{@code code} est stable et sert aux clients à choisir leur texte ; {@code params}
 * porte les valeurs à y insérer ; {@code message} est le texte français déjà composé,
 * utilisable tel quel. {@code detail} reprend ce même texte, pour les outils qui lisent
 * la RFC. Les erreurs de validation ajoutent {@code errors}, champ par champ.</p>
 *
 * <p>Règle : aucune exception ne doit révéler l'intérieur du serveur. Les causes
 * techniques sont écrites dans les journaux, jamais dans la réponse.</p>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final Messages messages;

    public GlobalExceptionHandler(Messages messages) {
        this.messages = messages;
    }

    /** Règle métier identifiée : le cas normal. */
    @ExceptionHandler(BusinessException.class)
    public ProblemDetail handleBusiness(BusinessException exception, HttpServletRequest request) {
        return problem(exception.code(), null, exception.params(), request);
    }

    /**
     * Deux validations simultanées de la même opération. La première a modifié la ligne,
     * la seconde travaillait sur une version devenue périmée : elle est refusée plutôt
     * que d'écraser la première (perte de mise à jour).
     */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ProblemDetail handleConcurrentUpdate(OptimisticLockingFailureException exception,
                                                HttpServletRequest request) {
        log.info("Validation concurrente refusée sur {} : {}", request.getRequestURI(), exception.getMessage());
        return problem(ErrorCode.OPERATION_ALREADY_PROCESSED, null, Map.of(), request);
    }

    /** Champs du corps invalides : le détail est donné champ par champ. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleInvalidBody(MethodArgumentNotValidException exception,
                                           HttpServletRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors()
                .forEach(error -> errors.putIfAbsent(error.getField(), error.getDefaultMessage()));
        exception.getBindingResult().getGlobalErrors()
                .forEach(error -> errors.putIfAbsent(error.getObjectName(), error.getDefaultMessage()));
        ProblemDetail problem = problem(ErrorCode.VALIDATION_FAILED, null, Map.of(), request);
        problem.setProperty("errors", errors);
        return problem;
    }

    /**
     * Corps illisible. Le cas le plus fréquent est un montant arrivé en texte : le mobile
     * envoyait {@code "2000*5"} et recevait jusqu'ici une page d'erreur de Spring. On le
     * distingue du reste (tâche T6) pour que l'application puisse pointer le champ du
     * montant au lieu d'afficher un message général.
     */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class})
    public ProblemDetail handleUnreadable(Exception exception, HttpServletRequest request) {
        log.debug("Demande mal formée sur {} : {}", request.getRequestURI(), exception.getMessage());
        return problem(amountOrMalformed(exception), null, Map.of(), request);
    }

    /**
     * Reconnaît un montant illisible parmi les corps illisibles.
     *
     * <p>La cause précise vient de la bibliothèque JSON, dont le nom de paquet a changé
     * avec Spring Boot 4 : on s'appuie donc sur le nom simple de la classe et sur le type
     * visé, et non sur un import. Si la reconnaissance échoue, on retombe sur
     * {@code MALFORMED_REQUEST}, qui reste juste — la dégradation est sans danger.</p>
     */
    private static ErrorCode amountOrMalformed(Exception exception) {
        Throwable cause = exception;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        boolean badFormat = cause.getClass().getSimpleName().startsWith("InvalidFormat");
        String detail = String.valueOf(cause.getMessage());
        boolean aboutANumber = detail.contains("BigDecimal") || detail.contains("java.lang.Number");
        return badFormat && aboutANumber ? ErrorCode.AMOUNT_INVALID_FORMAT : ErrorCode.MALFORMED_REQUEST;
    }

    /** Rôle insuffisant pour la route (contrôle de SecurityConfig). */
    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException exception, HttpServletRequest request) {
        return problem(ErrorCode.FORBIDDEN_ROLE, null, Map.of(), request);
    }

    /** Adresse inconnue : renvoyée dans la même forme que le reste, et non en page HTML. */
    @ExceptionHandler(NoResourceFoundException.class)
    public ProblemDetail handleUnknownRoute(NoResourceFoundException exception, HttpServletRequest request) {
        return problem(ErrorCode.ROUTE_NOT_FOUND, null, Map.of(), request);
    }

    /** Contrainte de base de données : unicité, clé étrangère. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrity(DataIntegrityViolationException exception,
                                             HttpServletRequest request) {
        log.warn("Contrainte de base violée sur {}", request.getRequestURI(), exception);
        return problem(ErrorCode.INVALID_STATUS, null, Map.of(), request);
    }

    /**
     * Filet pour les règles métier qui n'auraient pas encore leur propre code. Le message
     * d'origine n'est pas renvoyé au client : écrit pour un développeur, il peut contenir
     * des mots techniques, ce que la tâche T1 interdit à l'écran. Il part dans les journaux,
     * où l'avertissement signale le cas à convertir.
     */
    @ExceptionHandler({IllegalArgumentException.class, IllegalStateException.class})
    public ProblemDetail handleLegacyRule(RuntimeException exception, HttpServletRequest request) {
        log.warn("Règle métier sans code dédié sur {} : {}", request.getRequestURI(), exception.getMessage());
        return problem(ErrorCode.BUSINESS_RULE_VIOLATED, null, Map.of(), request);
    }

    /** Tout le reste : le client reçoit un message neutre, la cause reste dans les journaux. */
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception exception, HttpServletRequest request) {
        log.error("Erreur inattendue sur {}", request.getRequestURI(), exception);
        return problem(ErrorCode.INTERNAL_ERROR, null, Map.of(), request);
    }

    private ProblemDetail problem(ErrorCode code, String message, Map<String, Object> params,
                                  HttpServletRequest request) {
        String text = message != null ? message : messages.error(code, params);
        ProblemDetail problem = ProblemDetail.forStatus(code.status());
        problem.setDetail(text);
        problem.setProperty("code", code.name());
        problem.setProperty("params", params);
        problem.setProperty("message", text);
        problem.setProperty("path", request.getRequestURI());
        return problem;
    }
}
