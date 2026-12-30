package com.mutuelle.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Réglages du paiement par Mobile Money (tâche T16).
 *
 * <p><b>Aucune clé n'est fournie aujourd'hui</b>, et ce n'est pas un oubli : ni MTN ni Orange ne
 * délivrent de clés sans compte marchand, lequel suppose une entité enregistrée, des pièces et un
 * délai. La mutuelle n'en a pas. Sans clé, la demande de paiement est écrite dans les journaux et
 * l'opération suit le chemin d'aujourd'hui — le trésorier valide à la main, après avoir constaté
 * l'arrivée de la somme. <b>Tout le parcours se déroule quand même</b>, et l'application mobile
 * s'écrit sans attendre un compte marchand.</p>
 *
 * @param mtn             réglages MTN MoMo.
 * @param orange          réglages Orange Money.
 * @param delaiExpiration au-delà, un paiement sans réponse est déclaré expiré — distinct d'un
 *                        refus : l'argent n'a peut-être jamais quitté le compte du membre, mais
 *                        nous n'en savons rien.
 * @param timeout         attente maximale d'une réponse de l'opérateur. Au-delà, l'état ne bouge
 *                        pas : un opérateur injoignable n'est pas un paiement refusé.
 * @param maxDemandesParHeure demandes tolérées par heure et par membre. Chaque demande fait sonner
 *                        son téléphone : une boucle dans l'application le rendrait inutilisable.
 */
@ConfigurationProperties(prefix = "paiement")
public record MobileMoneyProperties(Mtn mtn, Orange orange, Duration delaiExpiration,
                                    Duration timeout, int maxDemandesParHeure) {

    /**
     * MTN MoMo, interface « Collections ».
     *
     * @param subscriptionKey clé d'abonnement du portail développeur.
     * @param apiUser         identifiant de l'utilisateur API, créé une fois pour toutes.
     * @param apiKey          clé de cet utilisateur.
     * @param environnement   {@code sandbox} pour les essais, {@code mtncameroon} en service réel.
     * @param base            racine de l'interface ; elle diffère entre bac à sable et production.
     */
    public record Mtn(String subscriptionKey, String apiUser, String apiKey,
                      String environnement, String base) {

        public boolean configured() {
            return remplie(subscriptionKey) && remplie(apiUser) && remplie(apiKey);
        }
    }

    /**
     * Orange Money, interface « Web Payment ».
     *
     * @param clientId     identifiant du client, portail développeur Orange.
     * @param clientSecret son secret.
     * @param merchantKey  clé du compte marchand.
     * @param base         racine de l'interface.
     * @param secretRappel secret partagé qui authentifie la signature du rappel.
     */
    public record Orange(String clientId, String clientSecret, String merchantKey,
                         String base, String secretRappel) {

        public boolean configured() {
            return remplie(clientId) && remplie(clientSecret) && remplie(merchantKey);
        }
    }

    /** Au moins un opérateur est utilisable. */
    public boolean configured() {
        return (mtn != null && mtn.configured()) || (orange != null && orange.configured());
    }

    private static boolean remplie(String valeur) {
        return valeur != null && !valeur.isBlank();
    }
}
