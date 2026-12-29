package com.mutuelle.api.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Les jetons qui autorisent une page ouverte depuis un courriel (tâches T11 et T18).
 *
 * <p>Deux pages fonctionnent ainsi : « Ce n'est pas moi » et le formulaire d'inscription. Ni
 * l'une ni l'autre ne peut demander de se connecter — la première s'ouvre dans un navigateur où
 * le titulaire ne l'est pas, la seconde s'adresse à quelqu'un qui n'a pas encore de compte. C'est
 * donc <b>le jeton du lien qui autorise</b>, et il doit être du même calibre qu'un mot de
 * passe : 256 bits tirés au sort.</p>
 *
 * <p><b>L'empreinte est un SHA-256, et non un BCrypt</b>, contrairement aux codes à six chiffres.
 * BCrypt est lent exprès, pour protéger un secret devinable — un million de possibilités pour six
 * chiffres. Un jeton de 256 bits n'est pas devinable ; le hachage n'a plus qu'à être déterministe,
 * pour que la ligne se retrouve par son empreinte, ce que le sel aléatoire de BCrypt interdit.</p>
 */
public final class JetonDeLien {

    private static final SecureRandom ALEA = new SecureRandom();

    private JetonDeLien() {
    }

    /** 256 bits tirés au sort, en base 64 sans caractère à échapper dans une adresse. */
    public static String nouveau() {
        byte[] octets = new byte[32];
        ALEA.nextBytes(octets);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
    }

    /** L'empreinte sous laquelle le jeton est conservé. */
    public static String empreinte(String jeton) {
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(sha256.digest(jeton.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 est exigé de toute machine virtuelle Java : cette branche n'arrive pas.
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }
}
