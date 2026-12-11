# Kit portable de l'API Mutuelle

Ce dossier contient tout ce qu'il faut pour faire tourner l'API Mutuelle, sa base de
données MySQL et l'outil de consultation Adminer sur n'importe quel ordinateur, **sans
Internet, sans cloner le dépôt et sans rien compiler**. Les données chargées sont des
données de test **fictives**.

## Seul prérequis

Docker :

- Windows ou macOS : Docker Desktop, lancé (icône de la baleine active) ;
- Linux : Docker Engine et le module `docker compose`.

## Lancer

| Système | Action |
|---|---|
| Windows | double-cliquer sur `installer.bat` |
| Linux, macOS | dans un terminal ouvert dans ce dossier : `./installer.sh` |

Le script charge les images fournies dans `images/`, choisit des ports libres, démarre
les trois services, attend que l'API réponde, puis affiche les adresses à utiliser.
Si un port est déjà pris sur la machine (8080 par exemple), le suivant de la liste est
utilisé automatiquement ; les listes se règlent dans `.env` (`API_PORTS`, `DB_PORTS`,
`ADMINER_PORTS`).

## Comptes de test

Mot de passe commun : `Test2026!`

| Rôle | Identifiant |
|---|---|
| Secrétaire général | `secretaire.general@mutuelle.test` |
| Trésorier | `tresorier@mutuelle.test` |
| Président | `president@mutuelle.test` |
| Commissaire aux comptes | `commissaire@mutuelle.test` |
| Membre à jour | `ernest.mballa@mutuelle.test` |
| Membre avec un prêt en cours | `alain.tchoupo@mutuelle.test` |
| Membre en retard de solidarité | `brigitte.nana@mutuelle.test` |
| Membre inactif | `herve.kamga@mutuelle.test` |
| Nouveau membre (mot de passe provisoire `MonMot2Passe!`) | `laure.djoumessi@mutuelle.test` |

## Application mobile

Si le dossier `mobile/` est présent, il contient l'APK Android et l'installateur Windows.
Ces versions sont reliées au serveur en ligne. Pour relier l'application à ce kit, utiliser
le dépôt mobile en mode développement : son fichier `.env` reçoit l'adresse affichée à la
fin de l'installation (`EXPO_PUBLIC_API_URLS=http://ADRESSE_DU_PC:PORT`).

## Arrêter, recommencer

| Action | Windows | Linux, macOS |
|---|---|---|
| Arrêter (données conservées) | `installer.bat -Arreter` | `./installer.sh --arreter` |
| Repartir des données de test neuves | `installer.bat -Reinitialiser` | `./installer.sh --reinitialiser` |
