# Erreurs de l'API — forme unique et catalogue des codes

> **Document produit par `scripts/list-error-codes.py` : ne pas le modifier à la main.**
> Les codes viennent de `ErrorCode.java`, les textes de `src/main/resources/i18n/messages.properties`.
> Mise en place par les tâches **T0** (la forme) et **T1** (les textes). Pour tout ce qui touche
> aux erreurs, ce document remplace les exemples de réponse de `scenario_backend.md`, écrits avant.

## La forme

Toute réponse d'erreur de l'API, prévue ou non, est un `ProblemDetail` (RFC 9457),
renvoyé avec le type `application/problem+json` :

```json
{
  "type": "about:blank",
  "status": 400,
  "detail": "Le montant ne peut pas dépasser 500 000 FCFA.",
  "code": "AMOUNT_TOO_HIGH",
  "params": { "max": 500000 },
  "message": "Le montant ne peut pas dépasser 500 000 FCFA.",
  "path": "/api/sorties/demande-pret"
}
```

| Propriété | À quoi elle sert |
|---|---|
| `code` | **Ce que le client doit lire.** Stable, jamais renommé une fois publié : c'est la clé des fichiers de messages du mobile. |
| `params` | Les valeurs à insérer dans le texte du client (`max`, `available`, `status`…). |
| `message` | Le texte français déjà composé, affichable tel quel. |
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
  "message": "Certains champs sont incorrects. Corrigez-les puis recommencez.",
  "errors": { "montant": "Le montant du versement doit être supérieur à 0" }
}
```

## Où se changent les textes

Dans `src/main/resources/i18n/messages.properties`, sous la clé `error.<CODE>`, et nulle
part ailleurs : aucune classe Java ne contient plus de texte destiné à un utilisateur. Les
règles d'écriture sont en tête de ce fichier — en deux mots : dire ce qui s'est passé puis
ce que la personne peut faire, et jamais de mot technique. La traduction anglaise se fera
en ajoutant `messages_en.properties` à côté, sans toucher au code.

## Le catalogue

81 codes.

| `code` | HTTP | Message français |
|---|---|---|
| `FORBIDDEN_NOT_OWNER` | 403 | Cette opération ne concerne pas votre compte. |
| `UNAUTHENTICATED` | 401 | Votre connexion a expiré. Connectez-vous à nouveau. |
| `SESSION_REVOKED` | 401 | Votre mot de passe a changé. Connectez-vous de nouveau. |
| `INVALID_CREDENTIALS` | 401 | Identifiant ou mot de passe incorrect. |
| `FORBIDDEN_ROLE` | 403 | Votre rôle ne permet pas cette opération. |
| `AMOUNT_TOO_LOW` | 400 | Le montant doit être d'au moins {min} FCFA. |
| `AMOUNT_TOO_HIGH` | 400 | Le montant ne peut pas dépasser {max} FCFA. |
| `AMOUNT_MISMATCH` | 400 | Le montant attendu est exactement {expected} FCFA. |
| `INSUFFICIENT_SAVINGS` | 400 | Votre épargne disponible est de {available} FCFA. |
| `INSUFFICIENT_FUNDS` | 409 | La caisse ne dispose pas de la somme demandée : {required} FCFA demandés, {available} FCFA disponibles. Réessayez plus tard ou voyez avec le bureau. |
| `LOAN_NOT_ELIGIBLE` | 400 | Emprunt impossible : {reason} |
| `AID_NOT_ELIGIBLE` | 400 | Demande d'aide impossible : {reason} |
| `OPERATION_ALREADY_PROCESSED` | 409 | Cette opération vient d'être traitée par quelqu'un d'autre. La liste est à jour. |
| `INVALID_STATUS` | 409 | Cette demande a déjà été traitée. Rechargez la liste pour voir où elle en est. |
| `REGISTRATION_ALREADY_SETTLED` | 409 | L'inscription de ce membre est déjà soldée. |
| `LOAN_ALREADY_REPAID` | 409 | Cet emprunt est déjà remboursé. |
| `LOAN_NOT_DUE` | 409 | Cet emprunt arrive à échéance le {dueDate} : la pénalité ne s'applique pas encore. |
| `CONFIRMATION_NOT_REQUIRED` | 409 | Cette demande n'a pas besoin d'être confirmée. L'argent est versé dès la validation du trésorier. |
| `NO_FISCAL_YEAR` | 409 | Aucun exercice n'est ouvert pour le moment. Le secrétaire général doit en ouvrir un avant toute opération. |
| `FISCAL_YEAR_ALREADY_OPEN` | 409 | Un exercice est déjà en cours. Clôturez-le avant d'en ouvrir un autre. |
| `FISCAL_YEAR_HAS_ACTIVE_LOANS` | 409 | Des emprunts sont encore non remboursés. Vous pouvez ouvrir l'exercice quand même : ils seront reportés. |
| `FISCAL_YEAR_CLOSE_HAS_ACTIVE_LOANS` | 409 | Des emprunts sont encore en cours. L'exercice ne peut pas être clôturé tant qu'ils ne sont pas remboursés. |
| `NO_MEMBERS` | 409 | Aucun membre n'est enregistré dans la mutuelle. Enregistrez les membres avant d'ouvrir un exercice. |
| `NO_ACTIVE_MEMBERS` | 409 | Aucun membre actif : il n'y a personne entre qui répartir les renflouements d'inscription et de solidarité. |
| `SETTINGS_NOT_INITIALIZED` | 409 | Les paramètres de la mutuelle n'ont pas encore été enregistrés. Le secrétaire général doit les renseigner. |
| `EMAIL_ALREADY_USED` | 409 | L'adresse {email} est déjà utilisée par un autre membre. |
| `AID_TYPE_ALREADY_USED` | 409 | Un type d'aide « {type} » existe déjà. |
| `WRONG_CURRENT_PASSWORD` | 400 | Le mot de passe actuel est incorrect. |
| `PASSWORD_REQUIRED` | 400 | Le mot de passe est obligatoire. |
| `PASSWORD_EMPTY` | 400 | Le nouveau mot de passe ne peut pas être vide. |
| `PASSWORD_TOO_SHORT` | 400 | Le mot de passe doit contenir au moins {min} caractères. |
| `PASSWORD_TOO_LONG` | 400 | Le mot de passe ne doit pas dépasser {max} caractères. |
| `PASSWORD_TOO_COMMON` | 400 | Ce mot de passe est l'un des plus utilisés au monde : il serait deviné en quelques secondes. Choisissez-en un autre. |
| `PASSWORD_CONTAINS_NAME` | 400 | Le mot de passe ne doit pas contenir votre nom ni votre adresse : ce sont les premières choses que l'on essaie. |
| `PASSWORD_SAME_AS_OLD` | 400 | Le nouveau mot de passe est identique à l'ancien. |
| `PIN_INVALID` | 400 | Code secret incorrect. Il vous reste {remaining} essai(s) avant le blocage du compte. |
| `PIN_LOCKED` | 423 | Trop d'essais. Le code secret sera de nouveau accepté dans {minutes} minutes. |
| `PIN_REQUIRED` | 401 | Saisissez votre code secret pour confirmer cette opération. |
| `OTP_REQUIRED` | 401 | Cette opération demande une confirmation. Un code vient de vous être envoyé par courriel : saisissez-le pour continuer. |
| `PIN_ALREADY_SET` | 409 | Un code secret existe déjà pour ce compte. Utilisez « Changer le code secret ». |
| `PIN_NOT_SET` | 409 | Aucun code secret n'a encore été choisi pour ce compte. |
| `ACCOUNT_LOCKED` | 423 | Trop de tentatives. Ce compte sera de nouveau accepté dans {minutes} minutes. |
| `ACCOUNT_BLOCKED` | 423 | Votre compte est bloqué à la suite d'une opération que vous avez signalée. Adressez-vous au trésorier ou au président. |
| `TOO_MANY_ATTEMPTS` | 429 | Trop de tentatives en peu de temps. Patientez {seconds} secondes avant de réessayer. |
| `CAPTCHA_REQUIRED` | 400 | Confirmez que vous n'êtes pas un robot pour continuer. |
| `CAPTCHA_INVALID` | 400 | La vérification n'a pas abouti. Recommencez-la. |
| `MEMBER_NOT_FOUND` | 404 | Ce membre n'existe pas. |
| `POSITION_NOT_FOUND` | 404 | Ce poste n'existe pas. |
| `PAYMENT_NOT_FOUND` | 404 | Ce versement n'existe pas. |
| `DISBURSEMENT_NOT_FOUND` | 404 | Cette demande n'existe pas. |
| `LOAN_NOT_FOUND` | 404 | Cet emprunt n'existe pas. |
| `REPAYMENT_NOT_FOUND` | 404 | Ce remboursement n'existe pas. |
| `AID_TYPE_NOT_FOUND` | 404 | Ce type d'aide n'existe pas. |
| `NOTIFICATION_NOT_FOUND` | 404 | Cette notification n'existe pas. |
| `EMAIL_ALREADY_VERIFIED` | 409 | Votre adresse est déjà confirmée. |
| `CODE_NOT_REQUESTED` | 409 | Aucun code en attente. Demandez-en un nouveau. |
| `CODE_EXPIRED` | 409 | Ce code a expiré. Demandez-en un nouveau. |
| `CODE_INVALID` | 400 | Code incorrect. Il vous reste {remaining} essai(s). |
| `CODE_TOO_MANY_ATTEMPTS` | 409 | Trop d'essais sur ce code. Demandez-en un nouveau. |
| `TOO_MANY_CODE_REQUESTS` | 429 | Trop de codes demandés. Utilisez le dernier code reçu, ou patientez {minutes} minutes. |
| `EMAIL_NOT_VERIFIED` | 409 | Votre adresse courriel n'est pas encore confirmée : aucun code ne peut y être envoyé. Adressez-vous au secrétaire général. |
| `TOO_MANY_INVITATIONS` | 400 | Trop d'adresses à la fois : {max} au maximum. Envoyez-les en plusieurs fois. |
| `INVITATION_NOT_USABLE` | 409 | Ce lien d'inscription n'est plus utilisable : il a déjà servi, ou il a plus de sept jours. Demandez-en un nouveau au secrétaire général. |
| `INVITATION_NOT_FOUND` | 404 | Cette invitation n'existe pas. |
| `PAYMENT_METHOD_INCONSISTENT` | 400 | Mobile Money et remise en espèces à la fois : choisissez l'un ou l'autre. |
| `CASH_RECIPIENT_REQUIRED` | 400 | Dites à qui vous remettez l'argent : au trésorier, au secrétaire général, ou à un autre responsable. |
| `AMOUNT_RANGE_INVALID` | 400 | Le maximum ne peut pas être inférieur au minimum : plus aucune demande de ce type ne serait possible. |
| `PAYMENT_NOT_MOBILE_MONEY` | 400 | Cette opération n'est pas réglée par Mobile Money : il n'y a rien à demander à l'opérateur. |
| `PAYMENT_ALREADY_RUNNING` | 409 | Un paiement est déjà en cours pour cette opération. Attendez sa réponse plutôt que d'en lancer un second : vous risqueriez d'être débité deux fois. |
| `OPERATOR_PAYMENT_NOT_FOUND` | 404 | Ce paiement est introuvable. |
| `PAYMENT_REFUSED` | 502 | L'opérateur n'a pas accepté la demande. Vérifiez votre numéro et votre solde, puis recommencez. |
| `PAYMENT_TOO_MANY_REQUESTS` | 429 | Trop de demandes de paiement en peu de temps. Patientez un moment avant de recommencer. |
| `PAYMENT_PHONE_INVALID` | 400 | Numéro de téléphone absent ou mal formé. Indiquez un numéro camerounais à neuf chiffres. |
| `ACCOUNT_DEACTIVATED` | 409 | Votre compte est désactivé : votre dette de solidarité a atteint le plafond. Vous pouvez encore verser pour la réduire, mais plus faire de demande. Écrivez au secrétaire général pour la réactivation. |
| `POSITION_VACANT` | 404 | Aucun membre n'occupe ce poste. |
| `ROUTE_NOT_FOUND` | 404 | Cette page n'existe pas. |
| `VALIDATION_FAILED` | 400 | Certains champs sont incorrects. Corrigez-les puis recommencez. |
| `MALFORMED_REQUEST` | 400 | Cette demande n'a pas pu être lue. Vérifiez les informations saisies, en particulier les montants. |
| `AMOUNT_INVALID_FORMAT` | 400 | Saisissez uniquement le montant, en chiffres : ni calcul, ni lettres, ni centimes. |
| `BUSINESS_RULE_VIOLATED` | 400 | Cette opération n'est pas possible en l'état. |
| `INTERNAL_ERROR` | 500 | Une difficulté est survenue de notre côté. Réessayez dans un instant. |

## Règles tenues par le serveur

1. **Aucune cause technique ne sort.** Une exception imprévue devient `INTERNAL_ERROR`
   (500) avec un message neutre ; la pile reste dans les journaux du serveur. Même chose
   pour une règle métier qui n'aurait pas encore son code : son message de développeur
   reste dans les journaux.
2. **Les refus de la chaîne de sécurité ont la même forme.** Un jeton absent ou invalide
   donne `UNAUTHENTICATED` (401), un rôle insuffisant `FORBIDDEN_ROLE` (403) — tous deux
   écrits par `SecurityErrorWriter`, car ces refus n'atteignent jamais un contrôleur.
3. **`OPERATION_ALREADY_PROCESSED` (409) signale une course**, pas une faute de
   l'utilisateur : deux validations simultanées, une seule aboutit. Le client recharge
   la liste plutôt que d'afficher une erreur alarmante.
4. **`FORBIDDEN_NOT_OWNER` (403)** veut dire que la demande concerne un autre compte que
   celui du jeton. Un client correct ne doit jamais le provoquer.
5. **Aucun état interne n'apparaît dans un texte.** Une valeur comme `en_attente` part
   dans `params`, et c'est le client qui choisit comment la nommer.
6. **Un code sans texte empêche l'application de démarrer** (`Messages`), pour que
   le manque se voie en vérification automatique et non devant un membre.
