package com.mutuelle.api.security;

/**
 * Ce qu'une opération exige de la personne qui l'envoie (tâche T11).
 *
 * <p>Réponse à la question posée en évaluation : « à quoi sert le courriel si l'argent est
 * déjà parti ? ». Une vérification ne vaut que <b>avant</b> que l'argent bouge. Le niveau est
 * donc déclaré sur la méthode du contrôleur, par {@link RequiresSecurityLevel}, et exigé
 * avant que la demande n'atteigne le code métier.</p>
 *
 * <p>Pourquoi sur la méthode plutôt que dans une liste d'adresses : une liste tenue à part
 * s'écarte du code à la première route ajoutée, et personne ne s'en aperçoit — c'est une
 * protection qui disparaît en silence. Déclaré à côté de l'opération, le niveau se voit en
 * lisant le contrôleur.</p>
 */
public enum SecurityLevel {

    /** Consulter son compte, ses listes. Une session ouverte suffit. */
    CONSULTATION(1),

    /**
     * Demandes d'épargne, de solidarité, d'inscription, de remboursement, et validations
     * courantes du bureau. Exige la preuve du code secret ({@code X-Pin-Token}, tâche T5) :
     * un téléphone déverrouillé posé sur une table ne doit pas suffire.
     */
    OPERATION(2),

    /**
     * Retrait, demande de prêt, demande d'aide, validation d'une sortie par le trésorier,
     * changement d'adresse ou de téléphone, et toute opération au-dessus du seuil réglé en
     * assemblée. Exige <b>en plus</b> un code reçu par courriel ({@code X-Otp-Code}) : le
     * code secret est dans la tête de la personne, le courriel dans une autre boîte. Il faut
     * les deux, et avant l'enregistrement.
     */
    SENSITIVE_OPERATION(3);

    private final int rank;

    SecurityLevel(int rank) {
        this.rank = rank;
    }

    public int rank() {
        return rank;
    }

    /** Vrai si ce niveau est au moins aussi exigeant que l'autre. */
    public boolean atLeast(SecurityLevel other) {
        return rank >= other.rank;
    }
}
