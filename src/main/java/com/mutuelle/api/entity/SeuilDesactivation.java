package com.mutuelle.api.entity;

import java.math.BigDecimal;

/**
 * Le seuil de désactivation en vigueur, lisible depuis un rappel JPA (tâche T20).
 *
 * <p><b>Pourquoi cette classe existe.</b> {@code Membre.mettreAJourEtat()} s'exécute comme rappel
 * {@code @PrePersist} / {@code @PreUpdate} : Hibernate l'appelle, pas Spring, et une entité ne
 * reçoit donc aucun service par injection. Interroger la base depuis un rappel serait pire — la
 * requête partirait au milieu d'un vidage de session.</p>
 *
 * <p>La valeur est donc tenue ici, et rafraîchie par {@code ParametresGenerauxService} : au
 * démarrage, à chaque lecture des paramètres, et à chaque modification. Comme les paramètres sont
 * lus à presque toutes les opérations d'argent, la valeur suit. Une modification faite
 * <i>directement en base</i>, sans passer par l'application, ne serait reprise qu'à la lecture
 * suivante des paramètres — c'est le seul écart possible, et il se referme de lui-même.</p>
 */
public final class SeuilDesactivation {

    /** Celle qui s'appliquait avant que le seuil ne rejoigne les paramètres. */
    public static final BigDecimal DEFAUT = new BigDecimal("250000.00");

    private static volatile BigDecimal valeur = DEFAUT;

    private SeuilDesactivation() {
    }

    /** Le seuil en vigueur. Jamais nul : à défaut, la valeur d'origine. */
    public static BigDecimal valeur() {
        BigDecimal courant = valeur;
        return courant == null ? DEFAUT : courant;
    }

    /** Appelé par {@code ParametresGenerauxService}. Une valeur absente ou nulle est ignorée. */
    public static void definir(BigDecimal nouveau) {
        if (nouveau != null && nouveau.signum() > 0) {
            valeur = nouveau;
        }
    }
}
