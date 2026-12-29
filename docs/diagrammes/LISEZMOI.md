# Diagrammes (tâche T15)

## Ce qu'il y a ici

| Dossier | |
|---|---|
| `puml/` | les sources, seule chose à modifier |
| `svg/`, `png/` | les images, régénérées par PlantUML |
| `drawio/` | les mêmes diagrammes, ouvrables et retouchables dans draw.io |

## Les diagrammes

**Séquences techniques** — les trois parcours demandés par le document des tâches :

| | |
|---|---|
| `sequence-technique-connexion` | se connecter, avec contrôle anti-robot et code secret |
| `sequence-technique-operation-sensible` | demander un retrait : code secret **et** code reçu par courriel |
| `sequence-technique-notification` | valider un versement et prévenir le membre sur son téléphone |

Lignes de vie : **acteur → écran → serveur d'application → système externe vu comme un tout**.
Les traitements internes du serveur sont des messages du serveur vers lui-même.
**Pas de base de données** : à ce niveau de vue, elle fait partie du serveur d'application.

**Classes techniques** — une par séquence, en **transformation stricte** de celle-ci :

- chaque ligne de vie devient une classe ; **l'utilisateur reste un acteur** ;
- chaque message **reçu** (y compris vers soi-même) devient une opération de la classe qui le reçoit ;
- chaque message entre deux lignes de vie devient une flèche émetteur → récepteur portant le nom
  du message ;
- les **retours** (pointillés) ne deviennent pas des opérations.

Rien n'est ajouté : ni classe technique inventée, ni interface, ni entité, ni énumération.

**États-transitions** — quatre, qui suivent le code de près :

| | |
|---|---|
| `etats-versement` | en attente → accepté, refusé **ou annulé** (tâche T15) |
| `etats-sortie` | les deux niveaux de validation, et l'annulation |
| `etats-pret` | en cours → remboursé, avec le retard et la pénalité |
| `etats-compte` | créé → activé → inscrit, verrouillé et bloqué |

## Régénérer

```bash
java -jar plantuml.jar -tsvg -o ../svg puml/*.puml
java -jar plantuml.jar -tpng -o ../png puml/*.puml
python3 vers_drawio.py
```

`vers_drawio.py` vient du projet de pompage éolien, avec trois adaptations notées dans son
en-tête. Il lit les images SVG pour en reprendre les positions : **régénérer les SVG avant**.
Les états-transitions ne sont pas convertis en draw.io — le convertisseur ne sait pas les
traduire, et ils restent donc en PlantUML seulement.
