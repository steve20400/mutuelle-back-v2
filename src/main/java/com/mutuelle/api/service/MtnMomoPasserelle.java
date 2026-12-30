package com.mutuelle.api.service;

import com.mutuelle.api.config.MobileMoneyProperties;
import com.mutuelle.api.entity.Operateur;
import com.mutuelle.api.entity.PaiementOperateur;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.json.JsonParser;
import org.springframework.boot.json.JsonParserFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

/**
 * Paiement par MTN MoMo, interface « Collections » (tâche T16).
 *
 * <p>Trois appels, dans cet ordre : un jeton, la demande de paiement, puis l'interrogation de son
 * résultat. Le client HTTP du JDK suffit, comme pour les courriels et l'assistant.</p>
 *
 * <p><b>Le point à ne pas manquer</b> : {@code requesttopay} répond <b>202 Accepted</b>. Cela veut
 * dire que la demande est reçue, <i>pas</i> que le membre a tapé son code. Le résultat ne
 * s'obtient que par l'interrogation. Confondre les deux est l'erreur qui coûte le plus cher dans
 * tout ce logiciel.</p>
 */
public class MtnMomoPasserelle implements PasserellePaiement {

    private static final Logger log = LoggerFactory.getLogger(MtnMomoPasserelle.class);

    private final MobileMoneyProperties.Mtn reglages;
    private final Duration timeout;
    private final HttpClient http;
    private final JsonParser json = JsonParserFactory.getJsonParser();

    /** Jeton courant, gardé jusqu'à son expiration : il vaut une heure, inutile d'en demander un par appel. */
    private String jeton;
    private Instant jetonExpire = Instant.EPOCH;

    public MtnMomoPasserelle(MobileMoneyProperties.Mtn reglages, Duration timeout) {
        this.reglages = reglages;
        this.timeout = timeout;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    @Override
    public Operateur operateur() {
        return Operateur.MTN_MOMO;
    }

    @Override
    public Reponse demander(PaiementOperateur paiement, String adresseDeRappel) {
        String porteur = jeton();
        if (porteur == null) {
            return Reponse.injoignable("jeton MTN indisponible");
        }
        String corps = "{"
                + "\"amount\":\"" + paiement.getMontant().toPlainString() + "\","
                + "\"currency\":\"" + devise() + "\","
                + "\"externalId\":\"" + echapper(paiement.getOperationId()) + "\","
                + "\"payer\":{\"partyIdType\":\"MSISDN\",\"partyId\":\"" + echapper(paiement.getNumero()) + "\"},"
                + "\"payerMessage\":\"Mutuelle ENSPY\","
                + "\"payeeNote\":\"Mutuelle ENSPY\"}";

        HttpRequest.Builder requete = HttpRequest.newBuilder(URI.create(reglages.base() + "/collection/v1_0/requesttopay"))
                .header("Authorization", "Bearer " + porteur)
                // La reference est la cle d'idempotence : derivee de l'operation, jamais tiree au
                // hasard. Deux appels pour la meme operation ne font donc qu'un seul paiement.
                .header("X-Reference-Id", paiement.getReference())
                .header("X-Target-Environment", reglages.environnement())
                .header("Ocp-Apim-Subscription-Key", reglages.subscriptionKey())
                .header("Content-Type", "application/json")
                .timeout(timeout)
                .POST(HttpRequest.BodyPublishers.ofString(corps, StandardCharsets.UTF_8));
        if (adresseDeRappel != null && !adresseDeRappel.isBlank()) {
            requete.header("X-Callback-Url", adresseDeRappel);
        }

        try {
            HttpResponse<String> reponse = http.send(requete.build(), HttpResponse.BodyHandlers.ofString());
            if (reponse.statusCode() / 100 == 2) {
                // 202 : la demande est RECUE. Surtout pas « abouti ».
                log.info("[PAIEMENT - MTN] Demande acceptee, reference {} — en attente du code du membre",
                        paiement.getReference());
                return Reponse.enAttente("demande acceptee (" + reponse.statusCode() + ")");
            }
            log.warn("[PAIEMENT - MTN] Demande refusee ({}) : {}", reponse.statusCode(),
                    tronquer(reponse.body()));
            return Reponse.echouee("refus de l'operateur (" + reponse.statusCode() + ") : "
                    + tronquer(reponse.body()));
        } catch (Exception e) {
            log.warn("[PAIEMENT - MTN] Operateur injoignable : {}", e.getMessage());
            return Reponse.injoignable("operateur injoignable : " + e.getMessage());
        }
    }

    @Override
    public Reponse interroger(PaiementOperateur paiement) {
        String porteur = jeton();
        if (porteur == null) {
            return Reponse.injoignable("jeton MTN indisponible");
        }
        HttpRequest requete = HttpRequest.newBuilder(
                        URI.create(reglages.base() + "/collection/v1_0/requesttopay/" + paiement.getReference()))
                .header("Authorization", "Bearer " + porteur)
                .header("X-Target-Environment", reglages.environnement())
                .header("Ocp-Apim-Subscription-Key", reglages.subscriptionKey())
                .timeout(timeout)
                .GET()
                .build();
        try {
            HttpResponse<String> reponse = http.send(requete, HttpResponse.BodyHandlers.ofString());
            if (reponse.statusCode() / 100 != 2) {
                return Reponse.injoignable("interrogation refusee (" + reponse.statusCode() + ")");
            }
            Map<String, Object> contenu = json.parseMap(reponse.body());
            String statut = String.valueOf(contenu.get("status"));
            return switch (statut) {
                case "SUCCESSFUL" -> Reponse.abouti(tronquer(reponse.body()));
                case "FAILED" -> Reponse.echouee(tronquer(reponse.body()));
                // PENDING, ou tout statut qu'on ne connaît pas : on ne tranche pas.
                default -> Reponse.enAttente(tronquer(reponse.body()));
            };
        } catch (Exception e) {
            return Reponse.injoignable("operateur injoignable : " + e.getMessage());
        }
    }

    /**
     * Jeton porteur, demandé une fois par heure.
     *
     * <p>L'identification se fait par l'utilisateur API et sa clé, en authentification simple ;
     * la clé d'abonnement voyage en en-tête. Les deux sont nécessaires.</p>
     */
    private synchronized String jeton() {
        if (jeton != null && Instant.now().isBefore(jetonExpire)) {
            return jeton;
        }
        String identifiants = Base64.getEncoder().encodeToString(
                (reglages.apiUser() + ':' + reglages.apiKey()).getBytes(StandardCharsets.UTF_8));
        HttpRequest requete = HttpRequest.newBuilder(URI.create(reglages.base() + "/collection/token/"))
                .header("Authorization", "Basic " + identifiants)
                .header("Ocp-Apim-Subscription-Key", reglages.subscriptionKey())
                .timeout(timeout)
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        try {
            HttpResponse<String> reponse = http.send(requete, HttpResponse.BodyHandlers.ofString());
            if (reponse.statusCode() / 100 != 2) {
                log.warn("[PAIEMENT - MTN] Jeton refuse ({}) : {}", reponse.statusCode(),
                        tronquer(reponse.body()));
                return null;
            }
            Map<String, Object> contenu = json.parseMap(reponse.body());
            jeton = String.valueOf(contenu.get("access_token"));
            long secondes = contenu.get("expires_in") instanceof Number n ? n.longValue() : 3600L;
            // Une minute de marge : un jeton qui expire pendant l'appel ferait echouer un paiement
            // pour rien.
            jetonExpire = Instant.now().plusSeconds(Math.max(60, secondes) - 60);
            return jeton;
        } catch (Exception e) {
            log.warn("[PAIEMENT - MTN] Jeton indisponible : {}", e.getMessage());
            return null;
        }
    }

    /** XAF au Cameroun ; le bac à sable n'accepte que EUR. */
    private String devise() {
        return "sandbox".equalsIgnoreCase(reglages.environnement()) ? "EUR" : "XAF";
    }

    private static String echapper(String valeur) {
        return valeur == null ? "" : valeur.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String tronquer(String corps) {
        if (corps == null) {
            return "";
        }
        return corps.length() <= 500 ? corps : corps.substring(0, 500);
    }
}
