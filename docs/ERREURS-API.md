# Erreurs de l'API — forme unique et catalogue des codes

> Mise en place par la **tâche T0**. Ce document remplace, pour tout ce qui touche aux
> erreurs, les exemples de réponse de `scenario_backend.md`, écrits avant T0.

## La forme

Toute réponse d'erreur de l'API, prévue ou non, est un `ProblemDetail` (RFC 9457),
renvoyé avec le type `application/problem+json` :

```json
{
  "type": "about:blank",
  "status": 400,
  "detail": "Le montant dépasse 500 000 FCFA.",
  "code": "AMOUNT_TOO_HIGH",
  "params": { "max": 500000 },
  "message": "Le montant dépasse 500 000 FCFA.",
  "path": "/api/sorties/demande-pret"
}
```

| Propriété | À quoi elle sert |
|---|---|
| `code` | **Ce que le client doit lire.** Stable, jamais renommé une fois publié : c'est la clé des fichiers de messages du mobile (tâche T1). |
| `params` | Les valeurs à insérer dans le texte du client (`max`, `available`, `status`…). |
| `message` | Le texte français déjà composé, affichable tel quel si le client n'a pas de traduction. |
| `detail` | Le même texte, à l'emplacement prévu par la RFC. |
| `status` | Le code HTTP, identique à celui de la réponse. |
| `path` | La route appelée, utile en journalisation. |
| `errors` | **Seulement** avec `VALIDATION_FAILED` : un objet `champ → raison`. |

Ce qui a disparu : les réponses en texte brut, les objets `{"success": false, "message": …}`
et les pages d'erreur HTML de Spring. Un client ne doit plus analyser un message pour
savoir ce qui s'est passé : il lit `code`.

### Exemple avec `VALIDATION_FAILED`

```json
{
  "status": 400, "code": "VALIDATION_FAILED",
  "message": "Certains champs sont incorrects.",
  "errors": { "montant": "Le montant du versement doit être supérieur à 0" }
}
```

## Le catalogue

| `code` | HTTP | Message français |
|---|---|---|
| `FORBIDDEN_NOT_OWNER` | 403 | Cette opération ne concerne pas votre compte. |
| `UNAUTHENTICATED` | 401 | Votre session a expiré. Reconnectez-vous. |
| `INVALID_CREDENTIALS` | 401 | Identifiant ou mot de passe incorrect. |
| `FORBIDDEN_ROLE` | 403 | Votre rôle ne permet pas cette opération. |
| `AMOUNT_TOO_LOW` | 400 | Le montant doit être supérieur à {min} FCFA. |
| `AMOUNT_TOO_HIGH` | 400 | Le montant dépasse {max} FCFA. |
| `AMOUNT_MISMATCH` | 400 | Le montant attendu est exactement {expected} FCFA. |
| `INSUFFICIENT_SAVINGS` | 400 | Votre épargne disponible est de {available} FCFA. |
| `INSUFFICIENT_FUNDS` | 409 | Fonds insuffisants en caisse : {required} FCFA demandés, {available} FCFA disponibles. Réessayez plus tard ou contactez le bureau. |
| `LOAN_NOT_ELIGIBLE` | 400 | Emprunt impossible : {reason} |
| `AID_NOT_ELIGIBLE` | 400 | Demande d'aide impossible : {reason} |
| `OPERATION_ALREADY_PROCESSED` | 409 | Cette opération vient d'être traitée par quelqu'un d'autre. |
| `INVALID_STATUS` | 409 | Opération impossible dans l'état « {status} ». |
| `REGISTRATION_ALREADY_SETTLED` | 409 | L'inscription de ce membre est déjà soldée. |
| `LOAN_ALREADY_REPAID` | 409 | Cet emprunt est déjà remboursé. |
| `LOAN_NOT_DUE` | 409 | Cet emprunt arrive à échéance le {dueDate} : la pénalité ne s'applique pas encore. |
| `CONFIRMATION_NOT_REQUIRED` | 409 | Cette demande n'a pas besoin d'être confirmée. |
| `NO_FISCAL_YEAR` | 409 | Aucun exercice en cours. Opération impossible. |
| `FISCAL_YEAR_ALREADY_OPEN` | 409 | Un exercice est déjà en cours. |
| `FISCAL_YEAR_HAS_ACTIVE_LOANS` | 409 | Des emprunts sont encore non remboursés. |
| `FISCAL_YEAR_CLOSE_HAS_ACTIVE_LOANS` | 409 | Impossible de clôturer l'exercice : des prêts sont en cours. |
| `NO_MEMBERS` | 409 | Aucun membre n'est enregistré dans la mutuelle. |
| `NO_ACTIVE_MEMBERS` | 409 | Aucun membre actif pour répartir les renflouements d'inscription et de solidarité. |
| `SETTINGS_NOT_INITIALIZED` | 409 | Les paramètres généraux n'ont pas encore été enregistrés. |
| `EMAIL_ALREADY_USED` | 409 | L'adresse {email} est déjà utilisée par un autre membre. |
| `AID_TYPE_ALREADY_USED` | 409 | Un type d'aide « {type} » existe déjà. |
| `WRONG_CURRENT_PASSWORD` | 400 | Le mot de passe actuel est incorrect. |
| `PASSWORD_REQUIRED` | 400 | Le mot de passe est obligatoire. |
| `PASSWORD_EMPTY` | 400 | Le nouveau mot de passe ne peut pas être vide. |
| `PIN_INVALID` | 400 | Code secret incorrect. |
| `ACCOUNT_LOCKED` | 423 | Compte verrouillé. Réessayez dans {minutes} minutes. |
| `MEMBER_NOT_FOUND` | 404 | Ce membre n'existe pas. |
| `POSITION_NOT_FOUND` | 404 | Ce poste n'existe pas. |
| `PAYMENT_NOT_FOUND` | 404 | Ce versement n'existe pas. |
| `DISBURSEMENT_NOT_FOUND` | 404 | Cette demande n'existe pas. |
| `LOAN_NOT_FOUND` | 404 | Cet emprunt n'existe pas. |
| `REPAYMENT_NOT_FOUND` | 404 | Ce remboursement n'existe pas. |
| `AID_TYPE_NOT_FOUND` | 404 | Ce type d'aide n'existe pas. |
| `POSITION_VACANT` | 404 | Aucun membre n'occupe ce poste. |
| `VALIDATION_FAILED` | 400 | Certains champs sont incorrects. |
| `MALFORMED_REQUEST` | 400 | La demande est mal formée. |
| `BUSINESS_RULE_VIOLATED` | 400 | Opération impossible. |
| `INTERNAL_ERROR` | 500 | Le serveur a rencontré un problème. Réessayez plus tard. |

## Règles tenues par le serveur

1. **Aucune cause technique ne sort.** Une exception imprévue devient `INTERNAL_ERROR`
   (500) avec un message neutre ; la pile reste dans les journaux du serveur.
2. **Les refus de la chaîne de sécurité ont la même forme.** Un jeton absent ou invalide
   donne `UNAUTHENTICATED` (401), un rôle insuffisant `FORBIDDEN_ROLE` (403) — tous deux
   écrits par `SecurityErrorWriter`, car ces refus n'atteignent jamais un contrôleur.
3. **`OPERATION_ALREADY_PROCESSED` (409) signale une course**, pas une faute de
   l'utilisateur : deux validations simultanées, une seule aboutit. Le client recharge
   la liste plutôt que d'afficher une erreur alarmante.
4. **`FORBIDDEN_NOT_OWNER` (403)** veut dire que la demande concerne un autre compte que
   celui du jeton. Un client correct ne doit jamais le provoquer.
