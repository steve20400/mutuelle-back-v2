package com.mutuelle.api.service;

import com.mutuelle.api.config.MobileMoneyProperties;
import com.mutuelle.api.entity.Operateur;
import com.mutuelle.api.entity.PaiementOperateur;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.json.JsonParser;
import org.springframework.boot.json.JsonParserFactory;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

/**
 * Paiement par Orange Money, interface « Web Payment » (tâche T16).
 *
 * <p>Le déroulement diffère de MTN : Orange ne fait pas sonner le téléphone, il rend une
 * <b>adresse de page</b> que le membre ouvre pour payer. L'application doit donc l'ouvrir dans le
 * navigateur, et c'est le seul endroit où les deux opérateurs se traitent différemment côté
 * écran.</p>
 *
 * <p>Le reste est identique : la réponse immédiate ne dit pas que le paiement a eu lieu, et le
 * résultat s'obtient en réinterrogeant.</p>
 */
public class OrangeMoneyPasserelle implements PasserellePaiement {

    private static final Logger log = LoggerFactory.getLogger(OrangeMoneyPasserelle.class);

    private final MobileMoneyProperties.Orange reglages;
    private final Duration timeout;
    private final HttpClient http;
    private final JsonParser json = JsonParserFactory.getJsonParser();

    private String jeton;
    private Instant jetonExpire = Instant.EPOCH;

    /**
     * Jeton de paiement rendu par Orange, retenu le temps de l'interroger.
     *
     * <p>Orange n'interroge pas par notre référence mais par <i>son</i> jeton de paiement. On le
     * garde donc dans la dernière réponse du paiement, d'où il est relu.</p>
     */
    private static final String CLE_JETON_PAIEMENT = "pay_token";

    public OrangeMoneyPasserelle(MobileMoneyProperties.Orange reglages, Duration timeout) {
        this.reglages = reglages;
        this.timeout = timeout;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    @Override
    public Operateur operateur() {
        return Operateur.ORANGE_MONEY;
    }

    @Override
    public Reponse demander(PaiementOperateur paiement, String adresseDeRappel) {
        String porteur = jeton();
        if (porteur == null) {
            return Reponse.injoignable("jeton Orange indisponible");
        }
        String rappel = adresseDeRappel == null ? "" : adresseDeRappel;
        String corps = "{"
                + "\"merchant_key\":\"" + echapper(reglages.merchantKey()) + "\","
                + "\"currency\":\"XAF\","
                + "\"order_id\":\"" + echapper(paiement.getReference()) + "\","
                + "\"amount\":" + paiement.getMontant().toPlainString() + ","
                + "\"return_url\":\"" + echapper(rappel) + "\","
                + "\"cancel_url\":\"" + echapper(rappel) + "\","
                + "\"notif_url\":\"" + echapper(rappel) + "\","
                + "\"lang\":\"fr\","
                + "\"reference\":\"Mutuelle ENSPY\"}";

        HttpRequest requete = HttpRequest.newBuilder(URI.create(reglages.base() + "/orange-money-webpay/cm/v1/webpayment"))
                .header("Authorization", "Bearer " + porteur)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .timeout(timeout)
                .POST(HttpRequest.BodyPublishers.ofString(corps, StandardCharsets.UTF_8))
                .build();
        try {
            HttpResponse<String> reponse = http.send(requete, HttpResponse.BodyHandlers.ofString());
            if (reponse.statusCode() / 100 == 2) {
                log.info("[PAIEMENT - ORANGE] Demande acceptee, reference {} — page de paiement a ouvrir",
                        paiement.getReference());
                return Reponse.enAttente(tronquer(reponse.body()));
            }
            log.warn("[PAIEMENT - ORANGE] Demande refusee ({}) : {}", reponse.statusCode(),
                    tronquer(reponse.body()));
            return Reponse.echouee("refus de l'operateur (" + reponse.statusCode() + ") : "
                    + tronquer(reponse.body()));
        } catch (Exception e) {
            log.warn("[PAIEMENT - ORANGE] Operateur injoignable : {}", e.getMessage());
            return Reponse.injoignable("operateur injoignable : " + e.getMessage());
        }
    }

    @Override
    public Reponse interroger(PaiementOperateur paiement) {
        String jetonPaiement = jetonDePaiement(paiement.getDerniereReponse());
        if (jetonPaiement == null) {
            // Sans le jeton rendu a la demande, il n'y a rien a interroger : on laisse
            // l'expiration trancher plutot que de supposer un echec.
            return Reponse.injoignable("jeton de paiement Orange inconnu");
        }
        String porteur = jeton();
        if (porteur == null) {
            return Reponse.injoignable("jeton Orange indisponible");
        }
        HttpRequest requete = HttpRequest.newBuilder(
                        URI.create(reglages.base() + "/orange-money-webpay/cm/v1/transactionstatus"))
                .header("Authorization", "Bearer " + porteur)
                .header("Content-Type", "application/json")
                .timeout(timeout)
                .POST(HttpRequest.BodyPublishers.ofString("{"
                        + "\"order_id\":\"" + echapper(paiement.getReference()) + "\","
                        + "\"amount\":" + paiement.getMontant().toPlainString() + ","
                        + "\"pay_token\":\"" + echapper(jetonPaiement) + "\"}", StandardCharsets.UTF_8))
                .build();
        try {
            HttpResponse<String> reponse = http.send(requete, HttpResponse.BodyHandlers.ofString());
            if (reponse.statusCode() / 100 != 2) {
                return Reponse.injoignable("interrogation refusee (" + reponse.statusCode() + ")");
            }
            Map<String, Object> contenu = json.parseMap(reponse.body());
            String statut = String.valueOf(contenu.get("status"));
            return switch (statut) {
                case "SUCCESS", "SUCCESSFUL" -> Reponse.abouti(tronquer(reponse.body()));
                case "FAILED", "EXPIRED" -> Reponse.echouee(tronquer(reponse.body()));
                default -> Reponse.enAttente(tronquer(reponse.body()));
            };
        } catch (Exception e) {
            return Reponse.injoignable("operateur injoignable : " + e.getMessage());
        }
    }

    /** Jeton porteur Orange, en authentification simple sur l'identifiant et le secret du client. */
    private synchronized String jeton() {
        if (jeton != null && Instant.now().isBefore(jetonExpire)) {
            return jeton;
        }
        String identifiants = Base64.getEncoder().encodeToString(
                (reglages.clientId() + ':' + reglages.clientSecret()).getBytes(StandardCharsets.UTF_8));
        HttpRequest requete = HttpRequest.newBuilder(URI.create("https://api.orange.com/oauth/v3/token"))
                .header("Authorization", "Basic " + identifiants)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Accept", "application/json")
                .timeout(timeout)
                .POST(HttpRequest.BodyPublishers.ofString(
                        "grant_type=" + URLEncoder.encode("client_credentials", StandardCharsets.UTF_8),
                        StandardCharsets.UTF_8))
                .build();
        try {
            HttpResponse<String> reponse = http.send(requete, HttpResponse.BodyHandlers.ofString());
            if (reponse.statusCode() / 100 != 2) {
                log.warn("[PAIEMENT - ORANGE] Jeton refuse ({})", reponse.statusCode());
                return null;
            }
            Map<String, Object> contenu = json.parseMap(reponse.body());
            jeton = String.valueOf(contenu.get("access_token"));
            long secondes = contenu.get("expires_in") instanceof Number n ? n.longValue() : 3600L;
            jetonExpire = Instant.now().plusSeconds(Math.max(60, secondes) - 60);
            return jeton;
        } catch (Exception e) {
            log.warn("[PAIEMENT - ORANGE] Jeton indisponible : {}", e.getMessage());
            return null;
        }
    }

    /** Relit le jeton de paiement dans la réponse gardée à la demande. */
    private String jetonDePaiement(String derniereReponse) {
        if (derniereReponse == null || !derniereReponse.contains(CLE_JETON_PAIEMENT)) {
            return null;
        }
        try {
            Object valeur = json.parseMap(derniereReponse).get(CLE_JETON_PAIEMENT);
            return valeur == null ? null : String.valueOf(valeur);
        } catch (Exception illisible) {
            return null;
        }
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
