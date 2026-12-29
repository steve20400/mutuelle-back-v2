package com.mutuelle.api.controller;

import com.mutuelle.api.config.Routes;
import com.mutuelle.api.entity.InvitationInscription;
import com.mutuelle.api.error.Messages;
import com.mutuelle.api.service.InvitationService;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Le formulaire d'inscription, ouvert depuis le lien reçu par courriel (tâche T18).
 *
 * <p>Une page web, et non un écran de l'application : <b>la personne invitée n'a pas encore
 * l'application</b>, et c'est justement ce qu'on lui propose de rejoindre. C'est le jeton du lien
 * qui autorise — 256 bits tirés au sort, valable sept jours.</p>
 *
 * <p>L'adresse n'est pas modifiable : c'est celle qui a reçu le lien. La laisser modifiable
 * permettrait d'inscrire quelqu'un d'autre avec une invitation reçue par erreur.</p>
 */
@Controller
public class InscriptionController {

    private final InvitationService invitations;
    private final Messages messages;

    public InscriptionController(InvitationService invitations, Messages messages) {
        this.invitations = invitations;
        this.messages = messages;
    }

    /** Affiche le formulaire, pré-rempli de l'adresse invitée. */
    @GetMapping(Routes.INSCRIPTION + "/{jeton}")
    public String formulaire(@PathVariable String jeton, Model model) {
        Locale langue = InvitationService.langueDe(LocaleContextHolder.getLocale());
        Optional<InvitationInscription> invitation = invitations.aRemplir(jeton);
        if (invitation.isEmpty()) {
            return page(model, "LIEN_INCONNU", langue, null, jeton);
        }
        return page(model, "FORMULAIRE", langue, invitation.get(), jeton);
    }

    /** Enregistre la fiche remplie. */
    @PostMapping(Routes.INSCRIPTION + "/{jeton}")
    public String envoyer(@PathVariable String jeton,
                          @RequestParam(required = false) String nom,
                          @RequestParam(required = false) String prenom,
                          @RequestParam(required = false) String telephone,
                          Model model) {
        Locale langue = InvitationService.langueDe(LocaleContextHolder.getLocale());
        Optional<InvitationInscription> invitation = invitations.aRemplir(jeton);
        if (invitation.isEmpty()) {
            return page(model, "LIEN_INCONNU", langue, null, jeton);
        }
        if (nom == null || nom.isBlank() || telephone == null || telephone.isBlank()) {
            // Le navigateur l'empêche déjà (champs requis), mais une page web se contourne :
            // on réaffiche le formulaire plutôt que d'enregistrer une fiche incomplète.
            return page(model, "FORMULAIRE", langue, invitation.get(), jeton);
        }
        invitations.remplir(jeton, nom, prenom, telephone);
        return page(model, "MERCI", langue, null, jeton);
    }

    /**
     * Tous les textes sont composés ici, comme pour les courriels et la page « Ce n'est pas moi » :
     * le modèle ne fait que la mise en page. Les messages de Thymeleaf passent par
     * {@code MessageFormat}, qui donne un sens spécial à l'apostrophe — elle est partout en
     * français et ferait disparaître les valeurs insérées.
     */
    private String page(Model model, String etat, Locale langue,
                        InvitationInscription invitation, String jeton) {
        boolean formulaire = "FORMULAIRE".equals(etat);
        model.addAttribute("langue", langue.getLanguage());
        model.addAttribute("formulaire", formulaire);

        if (formulaire) {
            model.addAttribute("titre", messages.text("page.inscription.titre", Map.of(), langue));
            model.addAttribute("texte", messages.text("page.inscription.texte", Map.of(), langue));
            model.addAttribute("libelleCourriel", messages.text("page.inscription.courriel", Map.of(), langue));
            model.addAttribute("libelleNom", messages.text("page.inscription.nom", Map.of(), langue));
            model.addAttribute("libellePrenom", messages.text("page.inscription.prenom", Map.of(), langue));
            model.addAttribute("libelleTelephone", messages.text("page.inscription.telephone", Map.of(), langue));
            model.addAttribute("bouton", messages.text("page.inscription.bouton", Map.of(), langue));
            model.addAttribute("courriel", invitation.getCourriel());
            model.addAttribute("nom", invitation.getNom());
            model.addAttribute("prenom", invitation.getPrenom());
            model.addAttribute("telephone", invitation.getTelephone());
            model.addAttribute("action", Routes.INSCRIPTION + "/" + jeton);
        } else {
            model.addAttribute("titre", messages.text("page.inscription." + etat + ".titre", Map.of(), langue));
            model.addAttribute("texte", messages.text("page.inscription." + etat + ".texte", Map.of(), langue));
        }
        model.addAttribute("pied", messages.text("mail.pied", Map.of(), langue));
        return "web/inscription";
    }
}
