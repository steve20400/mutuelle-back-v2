package com.mutuelle.api.service;

import com.mutuelle.api.entity.ActionSecurite;
import com.mutuelle.api.entity.IntitulePoste;
import com.mutuelle.api.entity.TypeCompte;
import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.entity.Poste;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.repository.PosteRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class PosteService {

    @Autowired
    private PosteRepository posteRepository;

    @Autowired
    private MembreRepository membreRepository;

    @Autowired
    private PasswordService passwordService;

    @Autowired
    private LoginAttemptService loginAttemptService;

    @Autowired
    private PasswordChangeService passwordChangeService;

    @Autowired
    private AuditService journal;

    @Autowired
    private PasswordPolicy passwordPolicy;

    public List<Poste> getAllPostes() {
        return posteRepository.findAll();
    }

    public Optional<Poste> getPosteById(String id) {
        return posteRepository.findById(id);
    }

    /**
     * Connexion d'un poste du bureau, avec le compteur de tentatives de la tâche T7.
     * Le compteur est propre au poste : le verrouiller ne verrouille pas le membre qui
     * l'occupe, ni l'inverse.
     */
    public Optional<Poste> loginAdministration(String login, String password) {
        Optional<Poste> posteOpt = posteRepository.findByLogin(login);
        if (posteOpt.isEmpty()) {
            return Optional.empty();
        }
        Poste poste = posteOpt.get();
        loginAttemptService.requireNotLocked(poste);
        if (!passwordService.matches(password, poste.getMotDePasse())) {
            BusinessException locked = loginAttemptService.recordFailure(poste);
            if (locked != null) {
                throw locked;
            }
            return Optional.empty();
        }
        loginAttemptService.recordSuccess(poste);
        journal.recordSecurity(TypeCompte.POSTE, poste.getId(), ActionSecurite.CONNEXION);
        return Optional.of(poste);
    }

    public Optional<Membre> getMembreOccupantPoste(IntitulePoste intitule) {
        return posteRepository.findByIntitule(intitule)
                .map(Poste::getMembre);
    }

    public Poste updatePoste(String id, Poste updated) {
        Poste existing = posteRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.POSITION_NOT_FOUND));

        // Les comptes du bureau sont partagés : sans cette vérification, n'importe qui
        // pouvait changer leur mot de passe ou leur identifiant et en bloquer l'accès.
        boolean passwordChanged = updated.getMotDePasse() != null && !updated.getMotDePasse().trim().isEmpty();
        boolean loginChanged = updated.getLogin() != null && !updated.getLogin().equalsIgnoreCase(existing.getLogin());
        if (passwordChanged || loginChanged) {
            String currentPassword = updated.getAncienMotDePasse();
            if (currentPassword == null || currentPassword.isBlank() || !passwordService.matches(currentPassword, existing.getMotDePasse())) {
                throw new BusinessException(ErrorCode.WRONG_CURRENT_PASSWORD);
            }
        }

        existing.setIntitule(updated.getIntitule());
        existing.setDescription(updated.getDescription());
        existing.setLogin(updated.getLogin());
        
        if (updated.getMotDePasse() != null && !updated.getMotDePasse().trim().isEmpty()) {
            // Même chemin que les routes du mot de passe (tâche T10) : règles vérifiées,
            // sessions fermées sur les autres téléphones, titulaire du poste averti.
            // L'enregistrement reste celui de cette méthode, et il n'y en a qu'un.
            passwordChangeService.preparerNouveauMotDePasse(existing, updated.getMotDePasse());
        }
        
        if (updated.getMembre() != null && updated.getMembre().getId() != null) {
            Membre membre = membreRepository.findById(updated.getMembre().getId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
            existing.setMembre(membre);
        }
        
        return posteRepository.save(existing);
    }

    public Poste createPoste(Poste poste) {
        if (poste.getMotDePasse() == null || poste.getMotDePasse().trim().isEmpty()) {
            throw new BusinessException(ErrorCode.PASSWORD_REQUIRED);
        }
        // Règles du mot de passe à la création aussi (tâche T10) : le nom du titulaire
        // n'est pas encore relu en base, seules la longueur et la banalité sont vérifiées.
        passwordPolicy.verifier(poste.getMotDePasse(), null);
        poste.setMotDePasse(passwordService.encode(poste.getMotDePasse()));
        if (poste.getMembre() != null && poste.getMembre().getId() != null) {
            Membre membre = membreRepository.findById(poste.getMembre().getId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
            poste.setMembre(membre);
        }
        return posteRepository.save(poste);
    }
}
