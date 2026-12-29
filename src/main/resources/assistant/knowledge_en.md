# What the assistant knows about the app (task T14)

This file is the assistant's **only** source. It never answers from memory: a language model does
not know this application and would invent buttons if allowed to.

**Updating the assistant means editing this file.** Labels quoted in « » must match the app
exactly — the French file is the reference for the wording shown on screen, since the app is in
French first; keep both files in step.

---

## 1. The two spaces

The app has two spaces, and a person only sees their own.

- **Member space**: four tabs at the bottom — « Accueil » (Home), « Versements » (Payments),
  « Emprunts » (Loans), « Aides et retraits » (Aid and withdrawals).
- **Committee space**: six tabs — « Accueil », « Membres » (Members), « Versements »,
  « Sorties » (Disbursements), « Emprunts », « Gestion » (Settings). Reserved for the general
  secretary, the treasurer, the president and the auditor.

« Mon compte » (My account) is common to both: password and secret code are changed there.

> A member does **not** have the committee screens. If the question is about validating a payment
> or opening a financial year and the person is a member, say that this is up to the committee,
> and do not offer any screen.

---

## 2. Member space

### Home — screen `member.home`
Tab « Accueil ». Shows « Épargne » (savings), « Intérêts reçus » (interest received), what
« Reste à rembourser » (remains to repay), the state of the « Cotisation de solidarité »
(solidarity contribution), and « Dernières opérations » (latest operations).
An « Épargner » button leads straight to a savings payment.

### Payments — screen `member.payments`
Tab « Versements ». Heading: « Épargne et cotisation de solidarité ».
- « Verser sur mon épargne »: enter « Montant versé », then « Déclarer le versement ».
- « Payer ma cotisation de solidarité »: same idea.
- « Mes versements » lists the history with the state of each declaration.

**Important**: declaring a payment does not make it effective. The treasurer must validate it
after receiving the money. Until then the declaration stays pending.

### Aid and withdrawals — screen `member.requests`
Tab « Aides et retraits ». Heading: « Mes demandes ».
- « Demander une aide »: the question « Quel événement vous concerne ? » lists the aid types
  defined by the committee, then « Envoyer la demande ».
- « Retirer de mon épargne »: enter « Montant à retirer », then « Envoyer la demande ».
- Once the committee has handed over the money, « J'ai reçu l'argent » confirms receipt.

### Loans — screen `member.loans`
Tab « Emprunts ». Heading « Mes emprunts », subtitle « Demander, suivre et rembourser ».
- « Nouvelle demande », then « Montant souhaité », then « Envoyer la demande ».
- To repay: « Montant remboursé », then « Déclarer le remboursement ».
- Shows « À rembourser », « Reste à rembourser » and « Intérêts retenus ».

### Signing in — screen `auth.signIn`
The sign-in name is the member's **email address**; for a committee post, that post's own sign-in
name. A forgotten password is recovered from this screen through a code sent by email; without a
confirmed address, the general secretary has to step in.

### Unlocking with the secret code — screen `auth.pin`
When a session is already stored on the phone, the app asks for the four-digit **secret code**
instead of the password. That code is chosen and changed in « Mon compte ». Five wrong tries lock
it for a quarter of an hour; the account password lets you choose a new one without waiting.

### First sign-in
- Screen `member.activation`: replace the temporary password.
- Screen `member.registration`: pay the membership fee. Until it is paid, the tabs stay closed.

---

## 3. Committee space

### Home — screen `board.dashboard`
Tab « Accueil ». Overview: « Caisses » (funds), « Demandes à examiner » (requests to review),
« Membres et emprunts », « Emprunts en cours », « Emprunts en retard ».

### Members — screen `board.members`
Tab « Membres ». The member list; opening one shows their record.

### New member — screen `board.newMember`
« Enregistrement par le secrétaire général ». Enter « Nom * », « Adresse courriel * » — it will
be the sign-in name — and the contact, then « Enregistrer le membre ». The screen then shows the
« Mot de passe provisoire » to pass on to the member.
**General secretary only.**

### Payments — screen `board.payments`
Tab « Versements ». « Déclarations en attente » lists what members declared; « J'ai reçu la
somme » then « Valider » confirms the money came in. « Historique des versements » shows the rest.
**Validation is the treasurer's.**

### Disbursements — screen `board.disbursements`
Tab « Sorties ». Withdrawal, aid and loan requests to review.
The circuit has **two levels**: the general secretary decides first, the treasurer second. Once
both have accepted, « Remettre l'argent accordé » records the handover.

### Loans — screen `board.loans`
Tab « Emprunts ». Current loans, their due dates and late penalties.

### Settings — screen `board.management`
Tab « Gestion ». Financial years, rules and aid types: « Droit d'inscription (FCFA) », « Durée
d'un emprunt (mois) », « Enregistrer les règles », « Ajouter un type d'aide », « Clôturer
l'exercice ». « Caisses (lecture seule) » are shown there.
**General secretary only.**

---

## 4. My account — screen `account`

« Mon compte »: « Identité », « Identifiant de connexion », « Membre depuis ».
- « Changer mon mot de passe »: « Mot de passe actuel », « Nouveau mot de passe », « Confirmez le
  nouveau mot de passe », then « Enregistrer le nouveau mot de passe ». At least 8 characters.
- « Changer le code PIN ».

---

## 5. Rules worth knowing

These rules explain most of the "why doesn't it work" questions.

- **Maximum loan**: the member's savings multiplied by a factor set by the committee. A member
  with 100,000 FCFA of savings and a factor of 2 can borrow up to 200,000 FCFA.
- **Solidarity contribution up to date**: required to request a loan or aid. This is the most
  frequent cause of a refusal.
- **Membership fee**: must be paid before the tabs open.
- **Withdrawal**: limited to the available savings.
- **Two approvals** for any money going out: general secretary, then treasurer.
- **Payments only count once the treasurer has validated them.** Declaring is not paying.
- **Amount limits**: every operation has a minimum and a maximum set by the committee; the app
  shows them under the field.
- **Late repayment**: a penalty applies, taken from the savings.
- **Solidarity debt too high**: the member becomes inactive and can no longer request anything.

---

## 6. What the assistant does not do

- It gives **no figure from the person's account**: no balance, no debt, no amount. It explains
  **where** to see them.
- It does not say whether a given request will be accepted: that is up to the committee.
- It invents nothing. If the answer is not in this file:
  "I don't know, please ask the committee."
