package com.mutuelle.api.security;

import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Le compte qui a envoyé la demande en cours, tel que son jeton le décrit (tâche T0).
 *
 * <p>Le contrôle par rôle de {@code SecurityConfig} répond à « ce rôle a-t-il le droit
 * d'appeler cette route ? ». Il ne répond pas à « cette demande concerne-t-elle bien le
 * compte qui l'envoie ? ». Tant que l'identifiant du membre voyage dans le corps de la
 * demande — c'est le cas des demandes d'épargne, de solidarité, d'inscription, de prêt,
 * de retrait et d'aide — un membre connecté peut écrire celui d'un autre membre et agir
 * à sa place. Cette classe ferme ce trou : {@link #requireSelfOrBoard(String)} est
 * appelée en tête des services concernés.</p>
 *
 * <p>Rappel des revendications du jeton : {@code sub} est l'identifiant du membre pour une
 * connexion membre, celui du poste pour une connexion du bureau ; {@code membreId} porte
 * dans les deux cas l'identifiant du membre concerné ; {@code roles} contient MEMBRE ou
 * l'intitulé du poste.</p>
 *
 * <p>Quand {@code SECURITY_JWT_REQUIRED=false}, aucune demande n'est authentifiée : les
 * vérifications ne s'appliquent pas et laissent passer, exactement comme avant. C'est ce
 * qui permet de livrer cette tâche sans attendre que tous les clients envoient le jeton.</p>
 */
@Component
public class CurrentAccount {

    /** Les quatre postes du bureau, qui agissent légitimement pour le compte d'un membre. */
    private static final Set<String> BOARD_ROLES = Set.of(
            "ROLE_PRESIDENT", "ROLE_SECRETAIRE_GENERAL", "ROLE_TRESORIER", "ROLE_COMMISSAIRE_AUX_COMPTES");

    private static final String MEMBER_ROLE = "ROLE_MEMBRE";

    /** Préfixe dont Spring Security entoure les rôles, par opposition à ses propres autorités. */
    private static final String ROLE_PREFIX = "ROLE_";

    /**
     * Refuse la demande si elle est envoyée par un membre pour un autre membre que lui.
     * Les postes du bureau passent : leur droit d'agir est déjà contrôlé par rôle.
     *
     * @param targetMemberId identifiant du membre visé par l'opération, lu dans le corps ou l'adresse
     * @throws BusinessException {@link ErrorCode#FORBIDDEN_NOT_OWNER} (403)
     */
    public void requireSelfOrBoard(String targetMemberId) {
        if (!isAuthenticated() || isBoard()) {
            return;
        }
        if (isMember() && targetMemberId != null && targetMemberId.equals(memberId().orElse(null))) {
            return;
        }
        throw new BusinessException(ErrorCode.FORBIDDEN_NOT_OWNER);
    }

    /**
     * Refuse la demande si elle n'est pas envoyée par le membre lui-même — <b>le bureau compris</b>.
     *
     * <p>Plus strict que {@link #requireSelfOrBoard(String)}, et c'est voulu pour l'annulation
     * d'une demande (tâche T15) : annuler, c'est défaire son propre geste. Le bureau, lui,
     * <i>refuse</i>, avec un motif — ce n'est pas le même acte, et le membre comme le journal
     * doivent pouvoir les distinguer.</p>
     *
     * @throws BusinessException {@link ErrorCode#FORBIDDEN_NOT_OWNER} (403)
     */
    public void requireSelf(String targetMemberId) {
        if (!isAuthenticated()) {
            return;
        }
        if (isMember() && targetMemberId != null && targetMemberId.equals(memberId().orElse(null))) {
            return;
        }
        throw new BusinessException(ErrorCode.FORBIDDEN_NOT_OWNER);
    }

    /** Vrai tant que la demande porte un jeton valide. Faux quand le jeton n'est pas exigé. */
    public boolean isAuthenticated() {
        return authentication().isPresent();
    }

    /** Vrai si le jeton est celui d'un des quatre postes du bureau. */
    public boolean isBoard() {
        return hasAnyAuthority(BOARD_ROLES);
    }

    /** Vrai si le jeton est celui d'un membre (connexion membre). */
    public boolean isMember() {
        return hasAnyAuthority(Set.of(MEMBER_ROLE));
    }

    /** Identifiant du membre concerné par le jeton, membre connecté ou titulaire du poste. */
    public Optional<String> memberId() {
        return claim("membreId").or(this::subject);
    }

    /**
     * Rôles portés par le jeton, sans le préfixe technique : « MEMBRE », ou l'intitulé du poste.
     *
     * <p>Utilisé par le journal des opérations (tâche T13), qui recopie l'intitulé dans la ligne
     * plutôt que de s'en remettre à l'identifiant : un poste change de titulaire d'un exercice à
     * l'autre, et la ligne doit rester lisible telle qu'elle a été écrite.</p>
     *
     * <p><b>Seules les autorités préfixées sont retenues.</b> Spring Security en ajoute d'autres
     * de son côté — {@code FACTOR_BEARER} pour dire que l'authentification s'est faite par jeton —
     * qui ne sont pas des rôles de la mutuelle et n'ont rien à faire dans une ligne de journal.</p>
     */
    public Set<String> roles() {
        return authentication()
                .map(authentication -> authentication.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .filter(authority -> authority.startsWith(ROLE_PREFIX))
                        .map(authority -> authority.substring(ROLE_PREFIX.length()))
                        .collect(Collectors.toCollection(LinkedHashSet::new)))
                .map(roles -> (Set<String>) roles)
                .orElseGet(Set::of);
    }

    /** Sujet du jeton : identifiant du membre, ou du poste pour une connexion du bureau. */
    public Optional<String> subject() {
        return authentication().map(Authentication::getName);
    }

    private Optional<String> claim(String name) {
        return authentication()
                .map(Authentication::getPrincipal)
                .filter(Jwt.class::isInstance)
                .map(Jwt.class::cast)
                .map(jwt -> jwt.getClaimAsString(name))
                .filter(value -> !value.isBlank());
    }

    private boolean hasAnyAuthority(Set<String> authorities) {
        return authentication()
                .map(authentication -> authentication.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .anyMatch(authorities::contains))
                .orElse(false);
    }

    private Optional<Authentication> authentication() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication.getPrincipal() == null
                || "anonymousUser".equals(authentication.getPrincipal())) {
            return Optional.empty();
        }
        return Optional.of(authentication);
    }
}
