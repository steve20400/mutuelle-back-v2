package com.mutuelle.api.entity;

/**
 * Compte qui possède un mot de passe : un membre, ou un poste du bureau (tâche T10).
 *
 * <p>Troisième interface de la même famille que {@link PinHolder} et {@link LockableAccount} :
 * les quatre parcours du mot de passe — changement, oubli, réinitialisation par le secrétaire
 * général, fermeture des sessions — sont identiques pour un membre et pour un poste, et n'ont
 * aucune raison d'être écrits deux fois.</p>
 *
 * <p>{@link #getVersionJeton()} est le cœur de la tâche. Le numéro est recopié dans chaque
 * jeton délivré ; l'incrémenter rend caducs d'un coup tous les jetons déjà en circulation.
 * Sans lui, changer son mot de passe ne fermait aucune session : la personne qui connaissait
 * l'ancien restait connectée sur son téléphone, et le changement ne protégeait de rien.</p>
 *
 * <p>L'interface prolonge {@link LockableAccount} : identifiant et nom de connexion y sont déjà
 * déclarés, et un mot de passe retrouvé lève le verrou posé par les tentatives ratées — les deux
 * notions se rencontrent de toute façon sur les mêmes comptes.</p>
 *
 * <p>Les accesseurs sont ceux que Lombok engendre déjà à partir des champs des deux entités ;
 * seuls {@link #getTypeCompte()} et {@link #getTitulaire()} sont écrits à la main.</p>
 */
public interface PasswordAccount extends LockableAccount {

    /** Empreinte du mot de passe. Jamais le mot de passe lui-même. */
    String getMotDePasse();

    void setMotDePasse(String motDePasse);

    /** Numéro de génération des jetons ; l'incrémenter ferme toutes les sessions ouvertes. */
    Integer getVersionJeton();

    void setVersionJeton(Integer versionJeton);

    /** Vrai tant qu'un mot de passe provisoire n'a pas été remplacé par son titulaire. */
    Boolean getDoitChangerMotDePasse();

    void setDoitChangerMotDePasse(Boolean doitChangerMotDePasse);

    /** Membre ou poste : de quelle table relire la version du jeton, sous quel type ranger un code. */
    TypeCompte getTypeCompte();

    /**
     * Le membre à qui écrire : lui-même pour un compte membre, celui qui occupe le poste pour
     * un compte du bureau. C'est de lui que viennent l'adresse, la langue et le prénom.
     */
    Membre getTitulaire();
}
