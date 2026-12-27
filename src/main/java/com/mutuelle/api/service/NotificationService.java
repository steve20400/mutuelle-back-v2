package com.mutuelle.api.service;

import com.mutuelle.api.entity.JetonAppareil;
import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.entity.Notification;
import com.mutuelle.api.entity.Poste;
import com.mutuelle.api.entity.PreferenceNotification;
import com.mutuelle.api.entity.TypeCompte;
import com.mutuelle.api.entity.TypeNotification;
import com.mutuelle.api.error.Messages;
import com.mutuelle.api.repository.JetonAppareilRepository;
import com.mutuelle.api.repository.NotificationRepository;
import com.mutuelle.api.repository.PreferenceNotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Point d'entrée unique des notifications (tâche T8).
 *
 * <p>Le logiciel reçu écrivait ses notifications dans les journaux du serveur, sous la forme
 * « [NOTIFICATION - TRESORIER] Nouveau versement… ». Personne ne les lisait : un trésorier
 * devait ouvrir l'application et deviner qu'une demande l'attendait. Tout passe désormais
 * par {@link #notify}, qui enregistre la notification puis l'envoie.</p>
 *
 * <p><b>Un poste du bureau n'a pas de boîte à lui</b> : {@code tresorier@mutuelle.cm} n'est
 * pas une vraie adresse. Le destinataire est donc le poste pour le centre de notifications,
 * mais les téléphones visés sont les siens <i>et</i> ceux du membre qui l'occupe — c'est
 * cette personne qui porte le téléphone.</p>
 *
 * <p>Le texte est composé dans la langue du compte, et non dans celle de la demande en
 * cours : la notification part souvent d'une action faite par quelqu'un d'autre. Le
 * trésorier qui valide un versement déclenche une notification pour le membre, qui doit la
 * recevoir dans sa propre langue.</p>
 */
@Service
@Transactional
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notifications;
    private final JetonAppareilRepository appareils;
    private final PreferenceNotificationRepository preferences;
    private final PushSender push;
    private final Messages messages;

    public NotificationService(NotificationRepository notifications, JetonAppareilRepository appareils,
                               PreferenceNotificationRepository preferences, PushSender push,
                               Messages messages) {
        this.notifications = notifications;
        this.appareils = appareils;
        this.preferences = preferences;
        this.push = push;
        this.messages = messages;
    }

    /** Un compte dont on veut atteindre les téléphones. */
    private record Appareils(TypeCompte typeCompte, String compteId) {
    }

    /** Notification à un membre. */
    public void notifyMembre(Membre membre, TypeNotification type, Map<String, Object> params) {
        if (membre == null) {
            return;
        }
        notify(TypeCompte.MEMBRE, membre.getId(), langueDe(membre),
                List.of(new Appareils(TypeCompte.MEMBRE, membre.getId())), type, params);
    }

    /**
     * Notification à un poste du bureau. Les téléphones visés sont ceux du poste <i>et</i>
     * ceux du membre qui l'occupe : c'est lui qui a l'appareil en main, et il ne se connecte
     * pas forcément sur le compte du poste au moment où la demande arrive.
     */
    public void notifyPoste(Poste poste, TypeNotification type, Map<String, Object> params) {
        if (poste == null) {
            return;
        }
        Membre titulaire = poste.getMembre();
        List<Appareils> cibles = titulaire == null
                ? List.of(new Appareils(TypeCompte.POSTE, poste.getId()))
                : List.of(new Appareils(TypeCompte.POSTE, poste.getId()),
                          new Appareils(TypeCompte.MEMBRE, titulaire.getId()));
        notify(TypeCompte.POSTE, poste.getId(), titulaire != null ? langueDe(titulaire) : "fr",
                cibles, type, params);
    }

    private void notify(TypeCompte typeCompte, String compteId, String langue,
                        List<Appareils> cibles, TypeNotification type, Map<String, Object> params) {
        Map<String, Object> valeurs = params == null ? Map.of() : new LinkedHashMap<>(params);

        Notification enregistree = notifications.save(Notification.builder()
                .typeCompte(typeCompte)
                .compteId(compteId)
                .type(type)
                .parametres(valeurs)
                .route(type.route())
                .build());

        PreferenceNotification preference = preferences
                .findByTypeCompteAndCompteIdAndType(typeCompte, compteId, type)
                .orElse(null);
        boolean envoyerPush = preference == null || Boolean.TRUE.equals(preference.getPush());
        String canal = preference == null ? "mutuelle-default" : preference.getSon();

        if (!envoyerPush) {
            log.info("[NOTIFICATIONS] {} enregistree pour {} {}, envoi refuse par la preference",
                    type, typeCompte.code(), compteId);
            return;
        }

        Locale locale = Locale.forLanguageTag(langue == null ? "fr" : langue);
        String titre = messages.text(type.titleKey(), valeurs, locale);
        String corps = messages.text(type.bodyKey(), valeurs, locale);

        List<JetonAppareil> tous = cibles.stream()
                .flatMap(cible -> appareils
                        .findByTypeCompteAndCompteId(cible.typeCompte(), cible.compteId()).stream())
                .distinct()
                .toList();

        push.send(tous, titre, corps, canal,
                Map.of("type", type.name(), "route", type.route(), "notificationId", enregistree.getId()),
                appareils::deleteByJeton);
    }

    /** Langue retenue pour le compte, celle de la colonne ajoutée à la tâche T2. */
    private static String langueDe(Membre membre) {
        return membre.getLanguePreferee() == null ? "fr" : membre.getLanguePreferee();
    }
}
