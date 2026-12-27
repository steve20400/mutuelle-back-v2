package com.mutuelle.api.entity;

import java.time.LocalDateTime;

/**
 * Compte dont la connexion peut être verrouillée après des mots de passe faux (tâche T7).
 *
 * <p>Le pendant de {@link PinHolder}, mais pour la connexion elle-même. Un membre et un
 * poste du bureau se connectent séparément : chacun a son propre compteur, et bloquer
 * l'un ne bloque pas l'autre.</p>
 *
 * <p>Les accesseurs sont ceux que Lombok engendre déjà à partir des champs des deux
 * entités : il n'y a rien à écrire de plus de leur côté.</p>
 */
public interface LockableAccount {

    /** Identifiant du compte, pour les journaux. */
    String getId();

    /** Nom sous lequel ce compte se connecte, pour les journaux et l'alerte à venir. */
    String getLoginName();

    /** Mots de passe faux consécutifs ; remis à zéro dès qu'une connexion réussit. */
    Integer getFailedLoginAttempts();

    void setFailedLoginAttempts(Integer failedLoginAttempts);

    /** Instant jusqu'auquel le compte refuse toute connexion, ou null. */
    LocalDateTime getLoginLockedUntil();

    void setLoginLockedUntil(LocalDateTime loginLockedUntil);
}
