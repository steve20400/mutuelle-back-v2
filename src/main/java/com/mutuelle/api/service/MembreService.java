package com.mutuelle.api.service;

import com.mutuelle.api.dto.CreateMembreRequest;
import com.mutuelle.api.dto.ReplenishmentShares;
import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.error.BusinessException;
import com.mutuelle.api.error.ErrorCode;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.security.CurrentAccount;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Service
public class MembreService {

    private static final Logger log = LoggerFactory.getLogger(MembreService.class);

    @Autowired
    private MembreRepository membreRepository;

    @Autowired
    private PasswordService passwordService;

    @Autowired
    private ExerciceService exerciceService;

    @Autowired
    private CurrentAccount currentAccount;

    @Autowired
    private LoginAttemptService loginAttemptService;

    public List<Membre> getAllMembres() {
        return membreRepository.findAll();
    }

    public Optional<Membre> getMembreById(String id) {
        return membreRepository.findById(id);
    }

    /**
     * Connexion d'un membre, avec le compteur de tentatives de la tâche T7.
     *
     * <p>Un compte verrouillé l'est <b>avant</b> toute comparaison : le bon mot de passe ne
     * rouvre pas un compte bloqué, sinon la protection serait sans effet. Un identifiant
     * inconnu renvoie simplement « vide », comme avant : on ne révèle pas si le compte
     * existe.</p>
     */
    public Optional<Membre> loginMembre(String email, String password) {
        Optional<Membre> membreOpt = membreRepository.findByCouriel(email);
        if (membreOpt.isEmpty()) {
            return Optional.empty();
        }
        Membre membre = membreOpt.get();
        loginAttemptService.requireNotLocked(membre);
        if (!passwordService.matches(password, membre.getMotDePasse())) {
            BusinessException locked = loginAttemptService.recordFailure(membre);
            if (locked != null) {
                throw locked;
            }
            return Optional.empty();
        }
        loginAttemptService.recordSuccess(membre);
        return Optional.of(membre);
    }

    public Membre updateMembre(String id, Membre updated) {
        Membre existing = membreRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        
        existing.setNom(updated.getNom());
        existing.setPrenom(updated.getPrenom());
        existing.setCouriel(updated.getCouriel());
        existing.setTelephone(updated.getTelephone());
        existing.setPhoto(updated.getPhoto());
        
        if (updated.getMotDePasse() != null && !updated.getMotDePasse().trim().isEmpty()) {
            existing.setMotDePasse(passwordService.encode(updated.getMotDePasse()));
        }
        
        return membreRepository.save(existing);
    }

    public Membre createMembre(Membre membre) {
        if (membre.getMotDePasse() == null || membre.getMotDePasse().trim().isEmpty()) {
            throw new BusinessException(ErrorCode.PASSWORD_REQUIRED);
        }
        membre.setMotDePasse(passwordService.encode(membre.getMotDePasse()));

        if (membre.getDetteInscription() == null) {
            membre.setDetteInscription(java.math.BigDecimal.ZERO);
        }
        if (membre.getDetteSolidarite() == null) {
            membre.setDetteSolidarite(java.math.BigDecimal.ZERO);
        }
        if (membre.getSolidaritePayee() == null) {
            membre.setSolidaritePayee(false);
        }
        if (membre.getInscriptionPayee() == null) {
            membre.setInscriptionPayee(false);
        }

        return membreRepository.save(membre);
    }

    public Membre enregistrerMembre(CreateMembreRequest request) {
        if (membreRepository.findByCouriel(request.getCouriel()).isPresent()) {
            throw new BusinessException(ErrorCode.EMAIL_ALREADY_USED, "email", request.getCouriel());
        }

        boolean isInscriptionPayee = request.getInscriptionPayee() != null ? request.getInscriptionPayee() : false;

        // Un membre créé pendant un exercice ouvert doit les mêmes parts que les membres
        // actifs à l'ouverture ; sans exercice, rien n'est dû avant la prochaine ouverture.
        // Les statuts découlent des dettes : un statut « non payé » avec 0 FCFA à payer
        // bloquait le membre devant un paiement impossible.
        BigDecimal registrationDebt = BigDecimal.ZERO;
        BigDecimal solidarityDebt = BigDecimal.ZERO;
        Optional<ReplenishmentShares> shares = exerciceService.sharesForNewMember();
        if (shares.isPresent()) {
            registrationDebt = isInscriptionPayee ? BigDecimal.ZERO : shares.get().registration();
            solidarityDebt = shares.get().solidarity();
        }

        Membre membre = Membre.builder()
                .nom(request.getNom())
                .prenom(request.getPrenom())
                .couriel(request.getCouriel())
                .telephone(request.getTelephone())
                .photo(request.getPhoto())
                .compteVerifie(false)
                .inscriptionPayee(registrationDebt.signum() == 0)
                .solidaritePayee(solidarityDebt.signum() == 0)
                .detteInscription(registrationDebt)
                .detteSolidarite(solidarityDebt)
                .build();

        String clearPassword = "MonMot2Passe!";
        membre.setMotDePasse(passwordService.encode(clearPassword));

        Membre saved = membreRepository.save(membre);

        log.info("[SG - Enregistrement Membre] Identifiants générés pour {} : mot de passe = {}", request.getCouriel(), clearPassword);

        return saved;
    }

    /**
     * Enregistre la langue dans laquelle écrire à ce membre hors demande (tâche T2).
     * Un membre ne choisit que pour lui-même ; le bureau peut le faire pour un membre.
     */
    public Membre changerLangue(String id, String langue) {
        currentAccount.requireSelfOrBoard(id);
        Membre existing = membreRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        existing.setLanguePreferee(langue);
        return membreRepository.save(existing);
    }

    public Membre modifierMotDePasse(String id, String nouveauMotDePasse) {
        return modifierMotDePasse(id, nouveauMotDePasse, null);
    }

    public Membre modifierMotDePasse(String id, String nouveauMotDePasse, String ancienMotDePasse) {
        Membre existing = membreRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));

        if (nouveauMotDePasse == null || nouveauMotDePasse.trim().isEmpty()) {
            throw new BusinessException(ErrorCode.PASSWORD_EMPTY);
        }

        // Compte déjà activé : l'ancien mot de passe est obligatoire
        if (Boolean.TRUE.equals(existing.getCompteVerifie())) {
            if (ancienMotDePasse == null || ancienMotDePasse.isBlank()
                    || !passwordService.matches(ancienMotDePasse, existing.getMotDePasse())) {
                throw new BusinessException(ErrorCode.WRONG_CURRENT_PASSWORD);
            }
        }

        existing.setMotDePasse(passwordService.encode(nouveauMotDePasse));
        existing.setCompteVerifie(true);
        return membreRepository.save(existing);
    }
}
