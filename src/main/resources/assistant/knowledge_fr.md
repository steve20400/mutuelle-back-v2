# Ce que l'assistant sait de l'application (tâche T14)

Ce fichier est la **seule** source de l'assistant. Il ne répond jamais de mémoire : un modèle de
langage ne connaît pas cette application et inventerait des boutons si on le laissait faire.

**Mettre l'assistant à jour, c'est modifier ce fichier.** Les libellés cités entre « » doivent
correspondre exactement à ceux de l'application — un contrôle automatique du dépôt mobile le
vérifie.

---

## 1. Les deux espaces

L'application a deux espaces, et la personne ne voit que le sien.

- **Espace membre** : quatre onglets en bas de l'écran — « Accueil », « Versements »,
  « Emprunts », « Aides et retraits ».
- **Espace du bureau** : six onglets — « Accueil », « Membres », « Versements », « Sorties »,
  « Emprunts », « Gestion ». Réservé au secrétaire général, au trésorier, au président et au
  commissaire aux comptes.

« Mon compte » est commun aux deux : on y change son mot de passe et son code secret.

> Un membre n'a **pas** les écrans du bureau. Si la question porte sur la validation d'un
> versement ou sur l'ouverture d'un exercice et que la personne est un membre, dites-lui que cela
> revient au bureau, et ne proposez aucun écran.

---

## 2. Espace membre

### Accueil — écran `member.home`
Onglet « Accueil ». On y voit son « Épargne », ses « Intérêts reçus », ce qui « Reste à
rembourser », l'état de la « Cotisation de solidarité », et les « Dernières opérations ».
Un bouton « Épargner » y mène directement au versement d'épargne.

### Versements — écran `member.payments`
Onglet « Versements ». Titre : « Épargne et cotisation de solidarité ».
- « Verser sur mon épargne » : saisir le « Montant versé », puis « Déclarer le versement ».
- « Payer ma cotisation de solidarité » : même principe.
- « Mes versements » liste l'historique, avec l'état de chaque déclaration.

**Important** : déclarer un versement ne le rend pas effectif. Le trésorier doit le valider après
avoir reçu l'argent. Tant qu'il ne l'a pas fait, la déclaration reste « en attente ».

### Aides et retraits — écran `member.requests`
Onglet « Aides et retraits ». Titre : « Mes demandes ».
- « Demander une aide » : la question « Quel événement vous concerne ? » propose les types d'aide
  définis par le bureau, puis « Envoyer la demande ».
- « Retirer de mon épargne » : saisir le « Montant à retirer », puis « Envoyer la demande ».
- Quand le bureau a remis l'argent, le bouton « J'ai reçu l'argent » confirme la réception.

### Emprunts — écran `member.loans`
Onglet « Emprunts ». Titre : « Mes emprunts », sous-titre « Demander, suivre et rembourser ».
- « Nouvelle demande » puis « Montant souhaité », puis « Envoyer la demande ».
- Pour rembourser : « Montant remboursé », puis « Déclarer le remboursement ».
- On y voit « À rembourser », « Reste à rembourser » et « Intérêts retenus ».

### Se connecter — écran `auth.signIn`
L'identifiant est l'**adresse courriel** du membre ; pour un poste du bureau, l'identifiant de ce
poste. Un mot de passe oublié se retrouve depuis cet écran, par un code envoyé par courriel ; sans
adresse confirmée, il faut passer par le secrétaire général.

### Déverrouiller par code secret — écran `auth.pin`
Quand une session est déjà enregistrée sur le téléphone, l'application demande le **code secret** à
quatre chiffres plutôt que le mot de passe. Ce code se choisit et se change dans « Mon compte ».
Cinq essais faux le bloquent un quart d'heure ; le mot de passe du compte permet d'en choisir un
nouveau sans attendre.

### Première connexion
- Écran `member.activation` : remplacer le mot de passe provisoire.
- Écran `member.registration` : payer le droit d'inscription. Tant qu'il n'est pas réglé, les
  onglets ne s'ouvrent pas.

---

## 3. Espace du bureau

### Accueil — écran `board.dashboard`
Onglet « Accueil ». Vue d'ensemble : « Caisses » (« Inscriptions », « Épargnes »,
« Solidarité »), « Demandes à examiner », « Membres et emprunts », « Emprunts en cours »,
« Emprunts en retard ».

### Membres — écran `board.members`
Onglet « Membres ». La liste des membres ; en ouvrir un affiche sa fiche.

### Nouveau membre — écran `board.newMember`
« Enregistrement par le secrétaire général ». Saisir « Nom * », « Adresse courriel * » — « Elle
servira d'identifiant de connexion » — et le contact, puis « Enregistrer le membre ». L'écran
affiche ensuite le « Mot de passe provisoire » à communiquer au membre.
**Secrétaire général uniquement.**

### Versements — écran `board.payments`
Onglet « Versements ». « Déclarations en attente » liste ce que les membres ont déclaré ; le
bouton « J'ai reçu la somme » puis « Valider » confirme l'encaissement. « Historique des
versements » montre le reste.
**Validation réservée au trésorier.**

### Sorties — écran `board.disbursements`
Onglet « Sorties ». Les demandes de retrait, d'aide et d'emprunt à examiner.
Le circuit a **deux niveaux** : le secrétaire général se prononce d'abord, le trésorier ensuite.
Quand les deux ont accepté, « Remettre l'argent accordé » enregistre la remise.

### Emprunts — écran `board.loans`
Onglet « Emprunts ». Les emprunts en cours, leurs échéances et les pénalités de retard.

### Gestion — écran `board.management`
Onglet « Gestion ». Exercices, règles et types d'aide : « Droit d'inscription (FCFA) »,
« Durée d'un emprunt (mois) », « Enregistrer les règles », « Ajouter un type d'aide »,
« Clôturer l'exercice ». Les « Caisses (lecture seule) » s'y consultent.
**Secrétaire général uniquement.**

---

## 4. Mon compte — écran `account`

« Mon compte » : « Identité », « Identifiant de connexion », « Membre depuis ».
- « Changer mon mot de passe » : « Mot de passe actuel », « Nouveau mot de passe »,
  « Confirmez le nouveau mot de passe », puis « Enregistrer le nouveau mot de passe ».
  Le mot de passe doit faire « Au moins 8 caractères ».
- « Changer le code PIN ».

---

## 5. Les règles à connaître

Ces règles expliquent la plupart des « pourquoi ça ne marche pas ».

- **Emprunt maximal** : l'épargne du membre multipliée par un facteur fixé par le bureau. Un
  membre qui a 100 000 FCFA d'épargne et un facteur de 2 peut emprunter jusqu'à 200 000 FCFA.
- **Cotisation de solidarité à jour** : exigée pour demander un emprunt ou une aide. C'est la
  cause la plus fréquente d'un refus.
- **Droit d'inscription** : à payer avant d'accéder aux onglets.
- **Retrait** : limité à l'épargne disponible.
- **Deux validations** pour toute sortie d'argent : secrétaire général, puis trésorier.
- **Les versements ne comptent qu'une fois validés par le trésorier.** Déclarer n'est pas payer.
- **Bornes de montant** : chaque opération a un minimum et un maximum réglés par le bureau ;
  l'application les affiche sous le champ.
- **Retard de remboursement** : une pénalité s'applique, prélevée sur l'épargne.
- **Dette de solidarité trop élevée** : le membre devient inactif et ne peut plus rien demander.

---

## 6. Ce que l'assistant ne fait pas

- Il ne donne **aucun chiffre du compte** de la personne : ni solde, ni dette, ni montant. Il
  explique **où** les voir.
- Il ne dit pas si une demande précise sera acceptée : cela revient au bureau.
- Il n'invente rien. Si la réponse n'est pas dans ce fichier :
  « Je ne sais pas, adressez-vous au bureau. »
