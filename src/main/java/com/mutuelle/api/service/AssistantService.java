package com.mutuelle.api.service;

import com.mutuelle.api.config.AssistantProperties;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.error.Messages;
import com.mutuelle.api.security.CurrentAccount;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * L'assistant qui guide dans l'application (tâche T14).
 *
 * <p>Il répond « où est le bouton pour demander une aide ? » avec les <b>vrais libellés</b> et
 * l'écran à ouvrir. <b>Il ne répond jamais de mémoire</b> : un modèle de langage ne connaît pas
 * cette application et inventerait des boutons si on le laissait faire. Tout ce qu'il sait vient
 * du fichier {@code assistant/knowledge_fr.md} — le mettre à jour, c'est modifier ce fichier, et
 * non le programme.</p>
 *
 * <p>Trois garde-fous, dans cet ordre :</p>
 * <ol>
 *   <li><b>Les consignes</b> lui interdisent de sortir du fichier de connaissances et lui
 *       imposent de dire « je ne sais pas » plutôt que d'inventer ;</li>
 *   <li><b>le schéma de réponse</b> ne lui laisse choisir l'écran que dans une liste fermée ;</li>
 *   <li><b>la vérification</b> ici même : un écran hors liste est effacé de la réponse. Les deux
 *       premiers garde-fous s'exécutent chez le fournisseur ; celui-ci est le nôtre.</li>
 * </ol>
 *
 * <p><b>Aucune donnée personnelle ne part</b> vers le fournisseur dans cette version : ni nom, ni
 * solde, ni montant. Seuls partent la question, le rôle et l'écran affiché. C'est pour cela que
 * l'assistant explique <i>où</i> voir un solde et ne le dit jamais.</p>
 */
@Service
public class AssistantService {

    private static final Logger log = LoggerFactory.getLogger(AssistantService.class);

    /** Tours de conversation transmis au modèle : les dix derniers, comme prévu par la tâche. */
    public static final int TOURS_TRANSMIS = 10;

    /** Longueur maximale d'une question. Au-delà, ce n'est plus une question. */
    public static final int LONGUEUR_MAX_QUESTION = 500;

    private static final String FICHIER_FR = "assistant/knowledge_fr.md";
    private static final String FICHIER_EN = "assistant/knowledge_en.md";
    private static final String FICHIER_ECRANS = "assistant/ecrans.txt";

    private final AssistantClient client;
    private final AssistantProperties properties;
    private final CurrentAccount currentAccount;
    private final Messages messages;

    /** Un seau par compte : l'offre gratuite du fournisseur est limitée, et se partage. */
    private final Map<String, Bucket> seaux = new ConcurrentHashMap<>();

    private String connaissancesFr;
    private String connaissancesEn;
    private List<String> ecrans;

    public AssistantService(AssistantClient client, AssistantProperties properties,
                            CurrentAccount currentAccount, Messages messages) {
        this.client = client;
        this.properties = properties;
        this.currentAccount = currentAccount;
        this.messages = messages;
    }

    @PostConstruct
    void chargerLesConnaissances() {
        connaissancesFr = lire(FICHIER_FR);
        connaissancesEn = lire(FICHIER_EN);
        ecrans = lire(FICHIER_ECRANS).lines()
                .map(String::trim)
                .filter(ligne -> !ligne.isEmpty() && !ligne.startsWith("#"))
                .toList();
        if (ecrans.isEmpty()) {
            throw new IllegalStateException("Aucun ecran dans " + FICHIER_ECRANS
                    + " : l'assistant ne pourrait designer aucun ecran.");
        }
        log.info("[ASSISTANT] Connaissances chargees : {} caracteres en francais, {} en anglais, {} ecrans",
                connaissancesFr.length(), connaissancesEn.length(), ecrans.size());
    }

    /** Les écrans que l'assistant peut désigner, pour les vérifications et la documentation. */
    public List<String> ecransPossibles() {
        return ecrans;
    }

    /**
     * Répond à la dernière question de la conversation.
     *
     * @param conversation les derniers tours, le plus ancien d'abord ; seuls les dix derniers
     *                     sont transmis
     * @param role         le rôle de la personne, pour ne pas lui indiquer un écran qu'elle n'a pas
     * @param ecranAffiche l'écran où elle se trouve, qui aide à comprendre « ici » et « ce bouton »
     * @param langue       « fr » ou « en »
     */
    public AssistantClient.Reponse repondre(List<AssistantClient.Tour> conversation, String role,
                                            String ecranAffiche, String langue) {
        verifierLeQuota();
        Locale locale = Locale.forLanguageTag("en".equalsIgnoreCase(langue) ? "en" : "fr");

        List<AssistantClient.Tour> derniers = conversation.size() <= TOURS_TRANSMIS
                ? conversation
                : conversation.subList(conversation.size() - TOURS_TRANSMIS, conversation.size());

        Optional<AssistantClient.Reponse> reponse =
                client.repondre(consignes(role, ecranAffiche, locale), derniers, ecrans);
        if (reponse.isEmpty()) {
            // Fournisseur absent, quota épuisé, délai dépassé : on répond quand même, et on le
            // dit. Un écran qui tourne sans fin est pire qu'un « je ne sais pas ».
            return new AssistantClient.Reponse(messages.text("assistant.repli", Map.of(), locale), null);
        }
        return new AssistantClient.Reponse(reponse.get().texte(), ecranValide(reponse.get().ecran()));
    }

    /** Les trois questions proposées au premier affichage, pour amorcer la discussion. */
    public List<String> questionsSuggerees(Locale locale) {
        return List.of(messages.text("assistant.suggestion1", Map.of(), locale),
                messages.text("assistant.suggestion2", Map.of(), locale),
                messages.text("assistant.suggestion3", Map.of(), locale));
    }

    /**
     * Les consignes fixes, suivies du fichier de connaissances.
     *
     * <p>Elles sont écrites ici et non dans le fichier de connaissances : celui-ci décrit
     * l'application et sera modifié souvent, par n'importe qui dans le groupe ; les consignes,
     * elles, tiennent la conduite de l'assistant et ne doivent pas se faire déplacer par
     * inadvertance.</p>
     */
    private String consignes(String role, String ecranAffiche, Locale locale) {
        boolean francais = "fr".equals(locale.getLanguage());
        String connaissances = francais ? connaissancesFr : connaissancesEn;
        String consignes = francais
                ? """
                Tu es l'assistant de l'application de la Mutuelle ENSPY. Tu guides les membres et \
                le bureau dans l'application, et rien d'autre.

                RÈGLES ABSOLUES :
                1. Réponds UNIQUEMENT à partir du document ci-dessous. Si la réponse n'y est pas, \
                réponds exactement : « Je ne sais pas, adressez-vous au bureau. »
                2. Cite les libellés de l'application EXACTEMENT comme ils y figurent, entre \
                guillemets « ».
                3. Donne des étapes numérotées, courtes, à l'impératif.
                4. Tiens compte du rôle : la personne qui te parle a le rôle %s et se trouve sur \
                l'écran %s. Ne lui indique jamais un écran que son rôle n'ouvre pas.
                5. Ne donne JAMAIS de chiffre de son compte — ni solde, ni dette, ni montant : tu \
                ne les connais pas. Explique où les voir.
                6. Ne dis jamais si une demande sera acceptée : cela revient au bureau.
                7. Renseigne « route » avec la clé de l'écran à ouvrir quand il y en a un, et \
                laisse-la vide sinon.

                DOCUMENT DE RÉFÉRENCE :
                """
                : """
                You are the assistant of the Mutuelle ENSPY application. You guide members and the \
                committee inside the app, and nothing else.

                ABSOLUTE RULES:
                1. Answer ONLY from the document below. If the answer is not there, reply exactly: \
                "I don't know, please ask the committee."
                2. Quote the app labels EXACTLY as written, inside « » — they are in French even \
                in the English app.
                3. Give short, numbered steps in the imperative.
                4. Mind the role: the person has role %s and is on screen %s. Never point them to \
                a screen their role cannot open.
                5. NEVER give any figure from their account — no balance, no debt, no amount: you \
                do not know them. Explain where to see them.
                6. Never say whether a request will be accepted: that is up to the committee.
                7. Fill "route" with the key of the screen to open when there is one, and leave it \
                empty otherwise.

                REFERENCE DOCUMENT:
                """;
        return consignes.formatted(role == null || role.isBlank() ? "MEMBRE" : role,
                ecranAffiche == null || ecranAffiche.isBlank() ? "member.home" : ecranAffiche)
                + "\n" + connaissances;
    }

    /**
     * Dernier garde-fou : un écran hors de la liste fermée est effacé. Le schéma de réponse le
     * contraint déjà chez le fournisseur, mais cette vérification-ci est la nôtre — et c'est la
     * seule dont on puisse répondre.
     */
    private String ecranValide(String ecran) {
        if (ecran == null || ecran.isBlank()) {
            return null;
        }
        if (ecrans.contains(ecran)) {
            return ecran;
        }
        log.warn("[ASSISTANT] Ecran « {} » hors de la liste : efface de la reponse", ecran);
        return null;
    }

    /**
     * @throws BusinessException {@link ErrorCode#TOO_MANY_ATTEMPTS} (429) quand le compte a
     *         épuisé ses messages de l'heure
     */
    private void verifierLeQuota() {
        String compte = currentAccount.subject().orElse("anonyme");
        Bucket seau = seaux.computeIfAbsent(compte, ignore -> Bucket.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(properties.maxMessagesPerHour())
                        .refillGreedy(properties.maxMessagesPerHour(), Duration.ofHours(1))
                        .build())
                .build());
        if (!seau.tryConsume(1)) {
            log.info("[ASSISTANT] Quota horaire atteint pour le compte {}", compte);
            throw new BusinessException(ErrorCode.TOO_MANY_ATTEMPTS, "seconds", Duration.ofHours(1).toSeconds());
        }
    }

    private static String lire(String chemin) {
        try (var flux = new ClassPathResource(chemin).getInputStream()) {
            return new String(flux.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            // Démarrage refusé : un assistant sans connaissances répondrait n'importe quoi, ce
            // qui est pire que pas d'assistant du tout.
            throw new IllegalStateException("Fichier de l'assistant illisible : " + chemin, e);
        }
    }
}
