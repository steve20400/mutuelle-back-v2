package com.mutuelle.api.service;

import com.mutuelle.api.entity.PasswordAccount;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.repository.PosteRepository;
import com.mutuelle.api.security.CurrentAccount;
import org.springframework.stereotype.Component;

/**
 * Relit en base le compte que le jeton de la demande en cours désigne.
 *
 * <p>{@link CurrentAccount} lit le jeton — qui, quel rôle, quel membre — mais ne touche pas à
 * la base. Plusieurs services ont besoin de l'entité elle-même, membre ou poste du bureau,
 * pour écrire dessus ou pour savoir à quelle adresse écrire. La règle « membre si le rôle est
 * MEMBRE, poste sinon » est donc écrite ici une fois.</p>
 */
@Component
public class AccountLookup {

    private final MembreRepository membres;
    private final PosteRepository postes;
    private final CurrentAccount currentAccount;

    public AccountLookup(MembreRepository membres, PosteRepository postes, CurrentAccount currentAccount) {
        this.membres = membres;
        this.postes = postes;
        this.currentAccount = currentAccount;
    }

    /**
     * @throws BusinessException {@link ErrorCode#UNAUTHENTICATED} (401) si la demande ne porte
     *         aucun jeton, {@link ErrorCode#MEMBER_NOT_FOUND} ou
     *         {@link ErrorCode#POSITION_NOT_FOUND} (404) si le compte a disparu depuis
     */
    public PasswordAccount courant() {
        String sujet = currentAccount.subject()
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));
        if (currentAccount.isMember()) {
            return membres.findById(sujet).orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        }
        return postes.findById(sujet).orElseThrow(() -> new BusinessException(ErrorCode.POSITION_NOT_FOUND));
    }
}
