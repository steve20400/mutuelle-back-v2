package com.mutuelle.api.entity;

import java.time.LocalDateTime;

/**
 * Compte capable de porter un code secret (tâche T4).
 *
 * <p>Un membre et un poste du bureau se connectent séparément et ont chacun le leur. Les
 * deux entités exposent les mêmes accesseurs — Lombok les engendre à partir des champs —
 * ce qui permet au service du code secret de les traiter sans se soucier duquel il
 * s'agit.</p>
 */
public interface PinHolder {

    /** Identifiant du compte, tel qu'il figure dans le sujet du jeton. */
    String getId();

    /** Empreinte BCrypt du code, ou null tant qu'aucun code n'a été choisi. */
    String getPinHash();

    void setPinHash(String pinHash);

    /** Essais ratés consécutifs ; remis à zéro dès qu'un code correct est saisi. */
    Integer getPinFailedAttempts();

    void setPinFailedAttempts(Integer pinFailedAttempts);

    /** Instant jusqu'auquel le compte refuse toute vérification, ou null. */
    LocalDateTime getPinLockedUntil();

    void setPinLockedUntil(LocalDateTime pinLockedUntil);
}
