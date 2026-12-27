package com.mutuelle.api.service;

import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.entity.PasswordAccount;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Ce qu'un mot de passe doit valoir pour être accepté (tâche T10).
 *
 * <p>Le logiciel reçu n'exigeait rien : {@code a} était un mot de passe valable. Les règles
 * tenues ici sont celles qui arrêtent les mots de passe réellement devinés, et pas celles qui
 * fatiguent sans protéger — on ne réclame ni majuscule ni caractère spécial, qui poussent à
 * écrire {@code Motdepasse1!} et à le noter sur un papier. Ce qui compte : la longueur, et ne
 * pas figurer parmi les mots de passe que tout le monde essaie en premier.</p>
 *
 * <p><b>La liste des mots de passe courants</b> compte dix mille entrées
 * ({@code security/mots-de-passe-courants.txt}, liste publique SecLists). Avec le minimum de
 * huit caractères, deux mille d'entre elles restent atteignables — les autres sont déjà
 * refusées par la longueur. Remplacer le fichier par une liste plus longue ne demande aucune
 * modification du code.</p>
 *
 * <p><b>La limite de 72 octets</b> n'est pas une préférence : c'est celle de BCrypt, qui ignore
 * silencieusement tout ce qui dépasse. Sans elle, deux phrases de passe longues partageant
 * leurs 72 premiers octets ouvriraient le même compte, et personne ne comprendrait pourquoi.
 * Les accents comptant deux octets en UTF-8, la limite est mesurée en octets, non en
 * caractères.</p>
 *
 * <p>Ces règles s'appliquent partout où un mot de passe est écrit : les quatre parcours de la
 * tâche T10, mais aussi l'activation du compte et la modification d'un poste. Une règle qu'une
 * seule route applique se contourne par les autres.</p>
 */
@Component
public class PasswordPolicy {

    private static final Logger log = LoggerFactory.getLogger(PasswordPolicy.class);

    /** Longueur minimale, en caractères. */
    public static final int LONGUEUR_MINIMALE = 8;

    /** Longueur maximale, en octets UTF-8 : au-delà, BCrypt tronque sans prévenir. */
    public static final int LONGUEUR_MAXIMALE = 72;

    /** Fragment du nom ou de l'adresse à partir duquel on refuse qu'il apparaisse. */
    private static final int FRAGMENT_MINIMAL = 3;

    private static final String FICHIER = "security/mots-de-passe-courants.txt";

    private Set<String> courants = Set.of();

    @PostConstruct
    void chargerLaListe() {
        Set<String> lus = new HashSet<>();
        try (BufferedReader lecteur = new BufferedReader(new InputStreamReader(
                new ClassPathResource(FICHIER).getInputStream(), StandardCharsets.UTF_8))) {
            String ligne;
            while ((ligne = lecteur.readLine()) != null) {
                String mot = ligne.trim().toLowerCase(Locale.ROOT);
                if (!mot.isEmpty()) {
                    lus.add(mot);
                }
            }
        } catch (IOException e) {
            // Démarrage refusé plutôt que silence : une liste absente ferait accepter
            // « password » sans que personne ne s'en aperçoive avant l'incident.
            throw new IllegalStateException("Liste des mots de passe courants illisible : " + FICHIER, e);
        }
        courants = Set.copyOf(lus);
        log.info("[MOT DE PASSE] {} mots de passe courants refuses, dont {} atteignables avec le minimum de {} caracteres",
                courants.size(),
                courants.stream().filter(mot -> mot.length() >= LONGUEUR_MINIMALE).count(),
                LONGUEUR_MINIMALE);
    }

    /**
     * Refuse un mot de passe qui ne tient pas les règles.
     *
     * @param compte le compte concerné, pour refuser un mot de passe qui contient son nom ou
     *               son adresse ; {@code null} accepté quand le compte n'est pas encore connu
     * @throws BusinessException un des codes {@code PASSWORD_*} (400)
     */
    public void verifier(String motDePasse, PasswordAccount compte) {
        if (motDePasse == null || motDePasse.isBlank()) {
            throw new BusinessException(ErrorCode.PASSWORD_EMPTY);
        }
        if (motDePasse.length() < LONGUEUR_MINIMALE) {
            throw new BusinessException(ErrorCode.PASSWORD_TOO_SHORT, "min", LONGUEUR_MINIMALE);
        }
        if (motDePasse.getBytes(StandardCharsets.UTF_8).length > LONGUEUR_MAXIMALE) {
            throw new BusinessException(ErrorCode.PASSWORD_TOO_LONG, "max", LONGUEUR_MAXIMALE);
        }
        if (courants.contains(motDePasse.toLowerCase(Locale.ROOT))) {
            throw new BusinessException(ErrorCode.PASSWORD_TOO_COMMON);
        }
        if (compte != null && contientUnFragmentDuCompte(motDePasse, compte)) {
            throw new BusinessException(ErrorCode.PASSWORD_CONTAINS_NAME);
        }
    }

    /**
     * Le nom, le prénom ou le début de l'adresse apparaissent-ils dans le mot de passe ?
     * Ce sont les premières choses que tente quelqu'un qui connaît la personne, et dans une
     * mutuelle d'école, tout le monde se connaît.
     */
    private static boolean contientUnFragmentDuCompte(String motDePasse, PasswordAccount compte) {
        String candidat = sansAccents(motDePasse);
        Membre titulaire = compte.getTitulaire();
        String[] fragments = {
                titulaire == null ? null : titulaire.getNom(),
                titulaire == null ? null : titulaire.getPrenom(),
                partieLocale(compte.getLoginName())
        };
        for (String fragment : fragments) {
            if (fragment == null) {
                continue;
            }
            // Les noms composés se décomposent : « MANFO STEVE AUREL » donne trois fragments,
            // chacun suffisant à rendre un mot de passe devinable.
            for (String mot : sansAccents(fragment).split("[^a-z0-9]+")) {
                if (mot.length() >= FRAGMENT_MINIMAL && candidat.contains(mot)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Ce qui précède l'arobase : c'est la partie que la personne a choisie. */
    private static String partieLocale(String login) {
        if (login == null) {
            return null;
        }
        int arobase = login.indexOf('@');
        return arobase > 0 ? login.substring(0, arobase) : login;
    }

    /** Minuscules sans accents : « Manfó » et « manfo » se valent pour qui devine. */
    private static String sansAccents(String texte) {
        return Normalizer.normalize(texte, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }
}
