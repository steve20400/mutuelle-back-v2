package com.mutuelle.api.service;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.AndroidNotification;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.mutuelle.api.config.PushProperties;
import com.mutuelle.api.entity.JetonAppareil;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Envoie les notifications aux téléphones par Firebase Cloud Messaging (tâche T8).
 *
 * <p><b>Inerte tant qu'aucune clé n'est fournie.</b> Sans clé, le serveur ne saurait pas à
 * qui s'adresser : les envois sont alors simplement consignés dans les journaux, et tout le
 * reste — enregistrement des téléphones, centre de notifications, préférences — fonctionne.
 * L'application peut ainsi être écrite et essayée avant que le projet Firebase n'existe.</p>
 *
 * <p>Un jeton que Firebase déclare inconnu est supprimé : un téléphone réinstallé en change,
 * et conserver l'ancien ferait échouer chaque envoi pour rien.</p>
 */
@Service
public class PushSender {

    private static final Logger log = LoggerFactory.getLogger(PushSender.class);

    private final PushProperties properties;
    private boolean ready;

    public PushSender(PushProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    void start() {
        if (!properties.configured()) {
            log.warn("[NOTIFICATIONS] Aucune cle Firebase : les envois seront seulement journalises. "
                    + "Renseigner PUSH_CREDENTIALS_JSON pour les activer.");
            return;
        }
        try {
            if (FirebaseApp.getApps().isEmpty()) {
                GoogleCredentials credentials = GoogleCredentials.fromStream(new ByteArrayInputStream(
                        properties.credentialsJson().getBytes(StandardCharsets.UTF_8)));
                FirebaseApp.initializeApp(FirebaseOptions.builder().setCredentials(credentials).build());
            }
            ready = true;
            log.info("[NOTIFICATIONS] Firebase pret");
        } catch (Exception e) {
            // Une clé illisible ne doit pas empêcher l'application de démarrer : tout le
            // reste fonctionne sans elle, et un serveur qui refuse de se lancer un soir de
            // démonstration coûterait plus cher que des notifications manquantes.
            log.error("[NOTIFICATIONS] Cle Firebase illisible : les envois restent journalises", e);
        }
    }

    public boolean actif() {
        return ready;
    }

    /**
     * Envoie à tous les téléphones d'un compte.
     *
     * @param onInvalidToken appelé pour chaque jeton que Firebase déclare inconnu, afin que
     *                       l'appelant le retire de sa base.
     */
    public void send(List<JetonAppareil> appareils, String titre, String corps, String canal,
                     Map<String, String> donnees, Consumer<String> onInvalidToken) {
        if (appareils.isEmpty()) {
            return;
        }
        if (!ready) {
            log.info("[NOTIFICATIONS] (non envoye, Firebase absent) {} : {} — {} appareil(s)",
                    titre, corps, appareils.size());
            return;
        }
        for (JetonAppareil appareil : appareils) {
            Message message = Message.builder()
                    .setToken(appareil.getJeton())
                    .putAllData(donnees)
                    .setAndroidConfig(AndroidConfig.builder()
                            .setPriority(AndroidConfig.Priority.HIGH)
                            .setNotification(AndroidNotification.builder()
                                    .setTitle(titre)
                                    .setBody(corps)
                                    // Le son est porté par le canal : en changer revient à
                                    // changer de canal, c'est une règle d'Android.
                                    .setChannelId(canal)
                                    .build())
                            .build())
                    .build();
            try {
                FirebaseMessaging.getInstance().send(message);
            } catch (FirebaseMessagingException e) {
                if (e.getMessagingErrorCode() == MessagingErrorCode.UNREGISTERED
                        || e.getMessagingErrorCode() == MessagingErrorCode.INVALID_ARGUMENT) {
                    log.info("[NOTIFICATIONS] Jeton inconnu de Firebase, retire");
                    onInvalidToken.accept(appareil.getJeton());
                } else {
                    log.warn("[NOTIFICATIONS] Envoi echoue ({})", e.getMessagingErrorCode());
                }
            } catch (Exception e) {
                log.warn("[NOTIFICATIONS] Envoi echoue : {}", e.getMessage());
            }
        }
    }
}
