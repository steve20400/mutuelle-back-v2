package com.mutuelle.api.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Niveau de sécurité exigé par cette opération (tâche T11).
 *
 * <p>Posée sur la méthode du contrôleur, ou sur le contrôleur entier pour en fixer le défaut.
 * {@link SecurityLevelInterceptor} la lit avant d'appeler la méthode et refuse la demande si
 * la preuve manque — avant la lecture du corps, et donc bien avant l'enregistrement.</p>
 *
 * <p>Une opération sans annotation est traitée comme {@link SecurityLevel#CONSULTATION} :
 * l'absence d'annotation n'ouvre rien que la session n'ouvrait déjà, et le contrôle par rôle
 * de {@code SecurityConfig} s'applique de toute façon.</p>
 *
 * @see SecurityLevel
 */
@Documented
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresSecurityLevel {

    SecurityLevel value();
}
