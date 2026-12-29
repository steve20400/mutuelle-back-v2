package com.mutuelle.api.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Optional;

/**
 * L'assistant quand aucun fournisseur n'est configuré (tâche T14).
 *
 * <p>Ne répond rien, et c'est voulu : l'appelant sert alors son message de repli, avec ses trois
 * questions suggérées. Toute l'application — y compris l'écran de discussion — peut ainsi être
 * écrite et essayée <b>sans clé</b>, comme pour les courriels (tâche T9) et les notifications
 * (tâche T8). C'est ce qui permet de ne pas bloquer le groupe sur un compte à créer.</p>
 */
public class AbsentAssistantClient implements AssistantClient {

    private static final Logger log = LoggerFactory.getLogger(AbsentAssistantClient.class);

    @Override
    public Optional<Reponse> repondre(String consignes, List<Tour> conversation, List<String> ecransPossibles) {
        log.debug("[ASSISTANT] Aucun fournisseur configure : message de repli");
        return Optional.empty();
    }
}
