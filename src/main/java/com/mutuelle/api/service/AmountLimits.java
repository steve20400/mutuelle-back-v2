package com.mutuelle.api.service;

import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;

import java.math.BigDecimal;

/**
 * Comparaison d'un montant aux bornes réglées par la mutuelle (tâche T6).
 *
 * <p>Deux lignes, mais au même endroit pour tous les services : le code renvoyé et le nom
 * du paramètre doivent être les mêmes partout, sans quoi l'application ne saurait pas quoi
 * afficher. {@code min} s'entend toujours comme « au moins », {@code max} comme « au plus ».</p>
 */
public final class AmountLimits {

    private AmountLimits() {
    }

    /**
     * Refuse les centimes : le franc CFA n'en a pas.
     *
     * <p>C'est une règle métier, et non une question de format : le contrôle porte sur la
     * valeur, pas sur l'écriture. « 50000.00 » passe, « 1500.50 » non — sans quoi un client
     * qui recopie un montant renvoyé par l'API, toujours écrit avec deux décimales, serait
     * refusé à tort. C'est l'erreur que cette méthode répare.</p>
     */
    public static void requireWholeFrancs(BigDecimal amount) {
        if (amount != null && amount.stripTrailingZeros().scale() > 0) {
            throw new BusinessException(ErrorCode.AMOUNT_INVALID_FORMAT);
        }
    }

    /** Refuse un montant inférieur au minimum réglé, en annonçant ce minimum. */
    public static void requireAtLeast(BigDecimal amount, BigDecimal minimum) {
        if (minimum != null && amount != null && amount.compareTo(minimum) < 0) {
            throw new BusinessException(ErrorCode.AMOUNT_TOO_LOW, "min", minimum);
        }
    }

    /** Refuse un montant supérieur au maximum réglé, en annonçant ce maximum. */
    public static void requireAtMost(BigDecimal amount, BigDecimal maximum) {
        if (maximum != null && amount != null && amount.compareTo(maximum) > 0) {
            throw new BusinessException(ErrorCode.AMOUNT_TOO_HIGH, "max", maximum);
        }
    }
}
