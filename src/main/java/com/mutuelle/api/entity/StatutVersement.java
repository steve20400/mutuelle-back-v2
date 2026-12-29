package com.mutuelle.api.entity;

/**
 * États d'un versement.
 *
 * <p>{@code annule} vient de la tâche T15 : un membre peut défaire sa propre déclaration tant
 * qu'elle attend d'être validée. Distinct de {@code refuse}, qui est une décision du trésorier —
 * la différence compte pour le membre comme pour le journal.</p>
 */
public enum StatutVersement {
    en_attente,
    accepte,
    refuse,
    annule
}
