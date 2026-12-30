# Routes de l'API Mutuelle

Fichier généré par `scripts/list-routes.py` à partir du code : ne pas modifier à la main.
Adresses de base : `src/main/java/com/mutuelle/api/config/Routes.java`.
Documentation interactive (paramètres, corps, réponses) : `/swagger-ui.html`.

**106 routes.**

## Activite

| Méthode | Route |
|---|---|
| GET | `/api/auth/activite` |

## Assistant

| Méthode | Route |
|---|---|
| GET | `/api/assistant/accueil` |
| POST | `/api/assistant/messages` |

## Auth

| Méthode | Route |
|---|---|
| POST | `/api/auth/login-administration` |
| POST | `/api/auth/login-membre` |
| POST | `/api/auth/refresh` |

## Captcha

| Méthode | Route |
|---|---|
| GET | `/captcha` |

## EmailVerification

| Méthode | Route |
|---|---|
| POST | `/api/auth/email/send-code` |
| POST | `/api/auth/email/verify` |

## Exercice

| Méthode | Route |
|---|---|
| GET | `/api/exercices` |
| POST | `/api/exercices/cloturer` |
| GET | `/api/exercices/en-cours` |
| POST | `/api/exercices/ouvrir` |
| POST | `/api/exercices/ouvrir-force` |

## Hello

| Méthode | Route |
|---|---|
| GET | `/api/hello` |

## Inscription

| Méthode | Route |
|---|---|
| GET | `/inscription/{jeton}` |
| POST | `/inscription/{jeton}` |

## Invitation

| Méthode | Route |
|---|---|
| GET | `/api/membres/invitations` |
| POST | `/api/membres/invitations` |
| POST | `/api/membres/invitations/{id}/refuser` |
| POST | `/api/membres/invitations/{id}/valider` |

## Journal

| Méthode | Route |
|---|---|
| GET | `/api/journal` |
| GET | `/api/journal/actions` |

## Membre

| Méthode | Route |
|---|---|
| GET | `/api/membres` |
| POST | `/api/membres` |
| GET | `/api/membres/{id}` |
| PUT | `/api/membres/{id}` |
| POST | `/api/membres/{id}/debloquer` |
| POST | `/api/membres/{id}/langue` |
| POST | `/api/membres/{id}/modifier-mot-de-passe` |
| GET | `/api/membres/{id}/reactivation` |
| POST | `/api/membres/{id}/reinitialiser-mot-de-passe` |

## Notification

| Méthode | Route |
|---|---|
| GET | `/api/notifications` |
| POST | `/api/notifications/devices` |
| DELETE | `/api/notifications/devices/{jeton}` |
| GET | `/api/notifications/preferences` |
| PUT | `/api/notifications/preferences` |
| POST | `/api/notifications/{id}/read` |

## Otp

| Méthode | Route |
|---|---|
| POST | `/api/auth/otp/send-code` |

## Paiement

| Méthode | Route |
|---|---|
| POST | `/api/paiements` |
| GET | `/api/paiements/operation/{typeOperation}/{operationId}` |
| POST | `/api/paiements/rappel/mtn/{jeton}` |
| POST | `/api/paiements/rappel/orange/{jeton}` |
| GET | `/api/paiements/{reference}` |

## ParametresAide

| Méthode | Route |
|---|---|
| GET | `/api/aides-parametres` |
| POST | `/api/aides-parametres` |
| DELETE | `/api/aides-parametres/{id}` |
| PUT | `/api/aides-parametres/{id}` |

## Parametres

| Méthode | Route |
|---|---|
| GET | `/api/parametres` |
| PUT | `/api/parametres` |
| GET | `/api/parametres/limites` |
| GET | `/api/parametres/montant-inscription` |
| GET | `/api/parametres/montant-solidarite` |

## PasMoi

| Méthode | Route |
|---|---|
| GET | `/{jeton}` |
| POST | `/{jeton}` |

## Password

| Méthode | Route |
|---|---|
| POST | `/api/auth/password/change-confirm` |
| POST | `/api/auth/password/change-request` |
| POST | `/api/auth/password/forgot` |
| POST | `/api/auth/password/reset` |

## Pin

| Méthode | Route |
|---|---|
| POST | `/api/auth/pin` |
| POST | `/api/auth/pin/change` |
| POST | `/api/auth/pin/reset` |
| GET | `/api/auth/pin/status` |
| POST | `/api/auth/pin/verify` |

## Poste

| Méthode | Route |
|---|---|
| GET | `/api/postes` |
| GET | `/api/postes/occupant/{intitule}` |
| GET | `/api/postes/{id}` |
| PUT | `/api/postes/{id}` |

## Pret

| Méthode | Route |
|---|---|
| GET | `/api/prets` |
| POST | `/api/prets/verifier-echeances` |
| POST | `/api/prets/{id}/appliquer-penalite` |
| GET | `/api/prets/{id}/remboursements` |

## Remboursement

| Méthode | Route |
|---|---|
| POST | `/api/remboursements` |
| GET | `/api/remboursements/en-attente` |
| POST | `/api/remboursements/{id}/refuser` |
| POST | `/api/remboursements/{id}/valider` |

## Simulation

| Méthode | Route |
|---|---|
| DELETE | `/api/simulation/horloge` |
| GET | `/api/simulation/horloge` |
| POST | `/api/simulation/horloge` |

## Sortie

| Méthode | Route |
|---|---|
| GET | `/api/membres/{membreId}/eligible-aide` |
| GET | `/api/membres/{membreId}/eligible-pret` |
| GET | `/api/membres/{membreId}/prets` |
| GET | `/api/membres/{membreId}/solde-total` |
| GET | `/api/membres/{membreId}/sorties` |
| GET | `/api/sorties` |
| POST | `/api/sorties/demande-aide` |
| POST | `/api/sorties/demande-pret` |
| POST | `/api/sorties/demande-retrait` |
| GET | `/api/sorties/en-attente-sg` |
| GET | `/api/sorties/en-attente-tr` |
| POST | `/api/sorties/{id}/accepter-sg` |
| POST | `/api/sorties/{id}/accepter-tr` |
| POST | `/api/sorties/{id}/annuler` |
| POST | `/api/sorties/{id}/confirmer-membre` |
| POST | `/api/sorties/{id}/refuser-sg` |
| POST | `/api/sorties/{id}/refuser-tr` |

## Sse

| Méthode | Route |
|---|---|
| GET | `/api/events/stream` |

## Versement

| Méthode | Route |
|---|---|
| GET | `/api/versements` |
| GET | `/api/versements/en-attente` |
| POST | `/api/versements/epargne` |
| POST | `/api/versements/inscription` |
| GET | `/api/versements/membre/{membreId}` |
| POST | `/api/versements/solidarite` |
| POST | `/api/versements/{id}/accepter` |
| POST | `/api/versements/{id}/annuler` |
| POST | `/api/versements/{id}/refuser` |
