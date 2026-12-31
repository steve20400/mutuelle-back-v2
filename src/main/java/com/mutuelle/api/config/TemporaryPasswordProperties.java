package com.mutuelle.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Comment est choisi le mot de passe provisoire d'un compte qui vient d'être créé (tâche T10).
 *
 * @param random <b>Faux par défaut, et ce n'est pas un oubli.</b> L'application installée affiche
 *               au secrétaire général un mot de passe provisoire <i>écrit en dur dans son propre
 *               code</i> : passer au tirage au sort sans l'attendre rendrait tout nouveau compte
 *               inaccessible, le secrétaire général transmettant un mot de passe qui n'est plus
 *               celui du compte.
 *               <p>La réponse de création porte désormais le mot de passe dans tous les cas. Dès
 *               que l'application le lira de là — au lieu de sa constante — ce réglage passera à
 *               vrai, et chaque compte aura le sien. Même façon de procéder qu'aux tâches T5 et
 *               T11 : on livre, puis on allume.</p>
 */
@ConfigurationProperties(prefix = "security.temporary-password")
public record TemporaryPasswordProperties(boolean random) {
}
