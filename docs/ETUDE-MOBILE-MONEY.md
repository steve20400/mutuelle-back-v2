# Étude — paiement par Mobile Money (tâche T16)

> Écrit avant le code, parce que la question n'est pas « comment appeler l'API » mais
> **« qu'est-ce qui se passe quand ça se passe mal »**. Un paiement est la seule opération de ce
> logiciel où un défaut coûte de l'argent réel à quelqu'un.

## 1. Ce qui existe déjà, et qu'il ne faut pas défaire

La tâche T19 a introduit le *choix* du moyen de paiement : pour chaque opération, la personne
annonce Mobile Money ou espèces, et le choix est enregistré (migration V35). **Choisir « Mobile
Money » n'est pas payer** : c'est dire comment on compte payer. Le trésorier valide ensuite à la
main, après avoir constaté l'arrivée de la somme.

T16 remplace ce constat manuel par une confirmation de l'opérateur — **pour les seuls paiements
qui passent réellement par lui**. Les espèces continuent exactement comme aujourd'hui, et un
membre sans compte Mobile Money ne perd rien.

## 2. Les deux opérateurs

La mutuelle est au Cameroun : MTN MoMo et Orange Money couvrent la quasi-totalité des comptes.

| | MTN MoMo (Collections) | Orange Money (Web Payment) |
|---|---|---|
| Jeton | `POST /collection/token/`, à partir d'un utilisateur API et d'une clé d'abonnement | `POST /oauth/v3/token` |
| Demande de paiement | `POST /collection/v1_0/requesttopay` | `POST /orange-money-webpay/cm/v1/webpayment` |
| En-têtes qui comptent | `X-Reference-Id` (UUID, **clé d'idempotence**), `X-Target-Environment`, `Ocp-Apim-Subscription-Key` | jeton porteur |
| Ce que le membre voit | une demande de code sur son téléphone | une page web à ouvrir, puis son code |
| Réponse immédiate | **202 Accepted** | un `pay_token` et une adresse de redirection |
| Résultat réel | rappel, ou `GET /collection/v1_0/requesttopay/{referenceId}` | rappel signé (HMAC SHA-256), ou interrogation |
| Essais sans compte marchand | bac à sable complet | adresse de développement `/orange-money-webpay/dev/v1/...` |

Les deux suivent le même schéma : **on demande, l'opérateur répond plus tard**. Tout le reste de
cette étude en découle.

## 3. Les cinq pièges, et ce qu'on en fait

### 3.1 « 202 Accepted » ne veut pas dire « payé »

C'est la faute classique, et la plus chère : le code lit un 202, écrit « versement reçu », et le
membre n'a jamais tapé son code. Il faut **trois états** et non deux : *demandé*, *abouti*,
*échoué* — plus *expiré*, parce qu'une demande sans réponse n'est pas un échec, c'est une demande
sans réponse.

**Décision : aucune somme n'est créditée sur la foi de la réponse immédiate.** Le versement reste
en attente jusqu'à une confirmation obtenue par interrogation de l'opérateur.

### 3.2 Rejouer une demande fait payer deux fois

Si le serveur n'a pas reçu la réponse et recommence avec une nouvelle référence, l'opérateur voit
deux paiements distincts et le membre est débité deux fois. La référence doit donc être
**dérivée de l'opération** — la même opération rejouée porte la même référence — et non tirée au
hasard à chaque essai.

### 3.3 Le rappel vient d'Internet, pas du membre

L'adresse de rappel est publique : n'importe qui peut y envoyer « paiement abouti ». Deux gardes,
et les deux sont nécessaires :

1. **Authentifier le rappel** — signature HMAC côté Orange, jeton secret dans l'adresse côté MTN ;
2. **ne jamais le croire sur parole** : on réinterroge l'opérateur avant de créditer quoi que ce
   soit. Le rappel ne sert qu'à savoir *qu'il faut regarder maintenant*.

C'est le même principe que le lien « Ce n'est pas moi » de la tâche T11 : un jeton ouvre une porte,
il ne porte jamais la décision.

### 3.4 Notre serveur s'endort

L'offre gratuite de Render arrête le serveur après un quart d'heure sans visite. **Un rappel reçu
pendant le sommeil est perdu** — et c'est arrivé à notre envoi de courriels avant qu'on ne passe
par une interface HTTPS (fiche 3.18 du document des modifications).

Donc, quoi qu'il arrive, il faut une **reprise par interrogation** : les paiements restés
« demandés » sont réinterrogés périodiquement. Le rappel n'est qu'un raccourci qui fait gagner
quelques secondes, jamais le mécanisme principal. Cette reprise est aussi ce qui rattrape un
paiement abouti pendant une coupure de réseau du membre.

### 3.5 Il n'y a pas de compte marchand

Ni MTN ni Orange ne donnent de clés sans compte marchand, lequel suppose une entité enregistrée,
des pièces, et un délai. **La mutuelle n'en a pas** : c'est une association d'anciens de l'école,
pas un commerce.

**Décision : activation par étapes**, comme Brevo (courriels), Firebase (notifications) et
l'assistant. Sans clé, la demande de paiement est consignée dans les journaux, l'opération reste
« en attente de validation du trésorier », et **tout le parcours se déroule quand même**.
L'application mobile s'écrit et s'essaie sans attendre un compte marchand ; le jour où la mutuelle
en ouvre un, il suffit de poser les clés dans Render.

## 4. Ce que cela veut dire pour le trésorier

Le paiement par opérateur ne supprime pas son travail, il le change :

- **aujourd'hui** : il constate l'arrivée de la somme, puis valide dans l'application ;
- **demain, pour un paiement abouti** : la confirmation vient de l'opérateur, il n'a plus à
  constater — mais il garde la main pour refuser, par exemple un versement d'un montant inattendu ;
- **pour les espèces** : rien ne change.

Il faut donc que l'écran du trésorier distingue clairement les deux, sans quoi il validera deux
fois la même somme. C'est le point à soigner dans la fiche de l'application.

## 5. Ce qui sera livré

1. Une table des paiements d'opérateur : référence dérivée de l'opération, opérateur, montant,
   état, horodatages, dernière réponse reçue. Chaque changement d'état est **porté au journal des
   opérations** de la tâche T13, qui est déjà en ajout seulement et que le président et le
   commissaire aux comptes consultent déjà — plutôt qu'une table d'historique de plus, qu'il
   faudrait leur apprendre à lire.
2. Une seule porte, `PasserellePaiement`, et trois mises en œuvre : MTN, Orange, et une inerte
   quand aucune clé n'est fournie.
3. Les routes : lancer un paiement pour une opération, consulter son état, recevoir les deux
   rappels.
4. La reprise des paiements restés « demandés ».
5. La fiche `taches/T16-mobile-money.md` pour l'application.

## 6. Ce que cette tâche ne fera pas

- **Payer un membre** (une aide, un retrait, un prêt) par Mobile Money : c'est l'opération inverse,
  elle exige un solde sur le compte marchand et une autorisation de décaissement. Hors sujet tant
  que le compte marchand n'existe pas.
- **Rapprocher automatiquement** un paiement reçu d'une opération qui n'existe pas dans
  l'application : si quelqu'un envoie de l'argent au numéro de la mutuelle sans passer par
  l'application, aucun programme ne devinera à quoi il le destinait.
