package com.mutuelle.api.controller;

import com.mutuelle.api.entity.RecuOperation;
import com.mutuelle.api.error.Messages;
import com.mutuelle.api.service.OperationReceiptService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Page « Ce n'est pas moi », ouverte depuis le reçu d'une opération (tâche T11).
 *
 * <p>Hors de {@code /api} et sans authentification : elle s'ouvre dans le navigateur, depuis un
 * courriel, et son titulaire n'est pas forcément connecté là. <b>C'est le jeton du lien qui
 * autorise</b> — 256 bits tirés au sort, valable vingt-quatre heures, à usage unique.</p>
 *
 * <p><b>Pourquoi deux étapes.</b> L'affichage ne change rien ; seule la confirmation agit. Un
 * lien qui agirait au premier appel serait déclenché par les logiciels de messagerie eux-mêmes :
 * beaucoup visitent les adresses des courriels pour en préparer l'aperçu ou en vérifier
 * l'innocuité. L'opération serait annulée sans que personne n'ait cliqué.</p>
 */
@Controller
public class PasMoiController {

    private final OperationReceiptService recus;
    private final Messages messages;

    public PasMoiController(OperationReceiptService recus, Messages messages) {
        this.recus = recus;
        this.messages = messages;
    }

    /** Affiche l'opération et demande confirmation. Ne change rien. */
    @GetMapping(OperationReceiptService.CHEMIN + "/{jeton}")
    public String afficher(@PathVariable String jeton, Model model) {
        Optional<RecuOperation> recu = recus.consulter(jeton);
        if (recu.isEmpty()) {
            return page(model, OperationReceiptService.Resultat.LIEN_INCONNU, Locale.FRENCH, null, jeton);
        }
        return page(model, OperationReceiptService.Resultat.A_CONFIRMER, langueDe(recu.get()),
                recu.get(), jeton);
    }

    /** Agit : annule l'opération si elle est en attente, bloque le compte sinon. */
    @PostMapping(OperationReceiptService.CHEMIN + "/{jeton}")
    public String contester(@PathVariable String jeton, Model model) {
        // Le reçu est relu avant d'agir : après, le lien est consommé et ne se relit plus.
        Locale langue = recus.consulter(jeton).map(PasMoiController::langueDe).orElse(Locale.FRENCH);
        OperationReceiptService.Resultat resultat = recus.contester(jeton);
        return page(model, resultat, langue, null, jeton);
    }

    /**
     * Tous les textes sont composés ici, comme pour les courriels : le modèle ne fait que la
     * mise en page. Les messages de Thymeleaf passent par {@code MessageFormat}, qui donne un
     * sens spécial à l'apostrophe — elle est partout en français et ferait disparaître les
     * valeurs insérées.
     */
    private String page(Model model, OperationReceiptService.Resultat resultat, Locale langue,
                        RecuOperation recu, String jeton) {
        String cle = "page.pasMoi." + resultat.name();
        Map<String, Object> valeurs = recu == null
                ? Map.of()
                : Map.of("operation", libelleDe(recu, langue),
                        "montant", recu.getMontant());

        model.addAttribute("langue", langue.getLanguage());
        model.addAttribute("titre", messages.text(cle + ".titre", valeurs, langue));
        model.addAttribute("texte", messages.text(cle + ".texte", valeurs, langue));
        model.addAttribute("pied", messages.text("mail.pied", valeurs, langue));
        model.addAttribute("aConfirmer", resultat == OperationReceiptService.Resultat.A_CONFIRMER);
        if (resultat == OperationReceiptService.Resultat.A_CONFIRMER) {
            model.addAttribute("detail", messages.text("page.pasMoi.detail", valeurs, langue));
            model.addAttribute("bouton", messages.text("page.pasMoi.bouton", valeurs, langue));
            model.addAttribute("action", OperationReceiptService.CHEMIN + "/" + jeton);
        }
        return "web/pas-moi";
    }

    /** Nom de l'opération dans la langue du membre, à partir du nom court enregistré. */
    private String libelleDe(RecuOperation recu, Locale langue) {
        String libelle = recu.getLibelle();
        return libelle == null || libelle.isBlank()
                ? messages.text("operation.inconnue", Map.of(), langue)
                : messages.text("operation." + libelle, Map.of(), langue);
    }

    private static Locale langueDe(RecuOperation recu) {
        String langue = recu.getMembre() == null ? null : recu.getMembre().getLanguePreferee();
        return Locale.forLanguageTag(langue == null || langue.isBlank() ? "fr" : langue);
    }
}
