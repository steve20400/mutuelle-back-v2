#!/usr/bin/env python3
"""Produit docs/ERREURS-API.md à partir du code et du fichier de messages.

Les codes et leurs statuts HTTP viennent de ErrorCode.java, les textes de
i18n/messages.properties. Les deux listes ne peuvent donc pas diverger du
document : la vérification automatique relance ce script et refuse la
livraison si le résultat diffère de ce qui est versionné.

    python3 scripts/list-error-codes.py           # réécrit le document
    python3 scripts/list-error-codes.py --check   # vérifie seulement
"""
import pathlib
import re
import sys
import unicodedata

ROOT = pathlib.Path(__file__).resolve().parent.parent
ENUM = ROOT / "src/main/java/com/mutuelle/api/error/ErrorCode.java"
MESSAGES = ROOT / "src/main/resources/i18n/messages.properties"
MESSAGES_EN = ROOT / "src/main/resources/i18n/messages_en.properties"
DOC = ROOT / "docs/ERREURS-API.md"

HTTP = {
    "BAD_REQUEST": 400, "UNAUTHORIZED": 401, "FORBIDDEN": 403, "NOT_FOUND": 404,
    "CONFLICT": 409, "LOCKED": 423, "TOO_MANY_REQUESTS": 429, "INTERNAL_SERVER_ERROR": 500,
    "BAD_GATEWAY": 502,
}

# Mots que l'utilisateur n'a pas à lire : ils décrivent comment le logiciel est fait,
# pas ce qui vient de lui arriver (règle 2 de la tâche T1). Comparés sans accents.
FORBIDDEN_WORDS = [
    "serveur", "server", "api", "http", "https", "backend", "back-end", "frontend",
    "requete", "request body", "jeton", "token", "base de donnees", "database", "sql",
    "json", "exception", "null", "hebergement", "hebergeur", "hosting", "endpoint",
    "timeout", "cache", "log", "error code", "code d'erreur",
]


def without_accents(text):
    return "".join(
        c for c in unicodedata.normalize("NFD", text.lower()) if unicodedata.category(c) != "Mn"
    )


def check_vocabulary(texts):
    """Refuse un mot technique dans un texte montré à un membre."""
    found = []
    for name, message in texts.items():
        plain = without_accents(message)
        for word in FORBIDDEN_WORDS:
            if re.search(r"\b" + re.escape(word) + r"\b", plain):
                found.append(f"  {name} : « {word} » -> {message}")
    if found:
        sys.exit(
            "Mots techniques dans des textes vus par les utilisateurs (tache T1) :\n"
            + "\n".join(found)
        )


def read_codes():
    source = ENUM.read_text(encoding="utf-8")
    return re.findall(r"^    ([A-Z_]+)\(HttpStatus\.([A-Z_]+)\)", source, re.M)


def read_messages(path=None):
    """Toutes les cles du catalogue, prefixe compris."""
    texts = {}
    for line in (path or MESSAGES).read_text(encoding="utf-8").splitlines():
        if "=" in line and not line.lstrip().startswith("#"):
            key, value = line.split("=", 1)
            key = key.strip()
            if key:
                texts[key] = value
    return texts


def check_translations(french, english):
    """Les deux langues doivent dire la meme chose, et la dire differemment (tache T2)."""
    problems = []

    for key in french:
        if key not in english:
            problems.append(f"  {key} : absente de messages_en.properties")
    for key in english:
        if key not in french:
            problems.append(f"  {key} : absente de messages.properties")

    for key, text in french.items():
        if key in english and english[key].strip() == text.strip():
            # Identique dans les deux langues : la ligne n'a sans doute jamais ete traduite.
            problems.append(f"  {key} : identique en francais et en anglais -> {text}")

    # Les reperes {nom} doivent etre les memes, sinon une valeur disparait dans une langue.
    for key, text in french.items():
        if key not in english:
            continue
        if sorted(re.findall(r"\{(\w+)\}", text)) != sorted(re.findall(r"\{(\w+)\}", english[key])):
            problems.append(f"  {key} : les reperes ne correspondent pas entre les deux langues")

    if problems:
        sys.exit("Traductions incompletes (tache T2) :\n" + "\n".join(problems))


def build():
    codes = read_codes()
    catalogue = read_messages()
    errors = {k[len("error."):]: v for k, v in catalogue.items() if k.startswith("error.")}

    missing = [name for name, _ in codes if name not in errors]
    if missing:
        sys.exit("Textes absents de i18n/messages.properties : " + ", ".join(missing))
    unused = [name for name in errors if name not in {n for n, _ in codes}]
    if unused:
        sys.exit("Textes sans code correspondant dans ErrorCode.java : " + ", ".join(unused))

    # Le vocabulaire est verifie sur TOUT le catalogue, dans les deux langues : les
    # confirmations et les explications d'eligibilite sont lues par des membres, elles aussi.
    check_vocabulary(catalogue)
    if MESSAGES_EN.exists():
        english = read_messages(MESSAGES_EN)
        check_vocabulary(english)
        check_translations(catalogue, english)
    texts = errors

    rows = "\n".join(f"| `{name}` | {HTTP[status]} | {texts[name]} |" for name, status in codes)
    return TEMPLATE.format(count=len(codes), rows=rows)


TEMPLATE = """# Erreurs de l'API — forme unique et catalogue des codes

> **Document produit par `scripts/list-error-codes.py` : ne pas le modifier à la main.**
> Les codes viennent de `ErrorCode.java`, les textes de `src/main/resources/i18n/messages.properties`.
> Mise en place par les tâches **T0** (la forme) et **T1** (les textes). Pour tout ce qui touche
> aux erreurs, ce document remplace les exemples de réponse de `scenario_backend.md`, écrits avant.

## La forme

Toute réponse d'erreur de l'API, prévue ou non, est un `ProblemDetail` (RFC 9457),
renvoyé avec le type `application/problem+json` :

```json
{{
  "type": "about:blank",
  "status": 400,
  "detail": "Le montant ne peut pas dépasser 500 000 FCFA.",
  "code": "AMOUNT_TOO_HIGH",
  "params": {{ "max": 500000 }},
  "message": "Le montant ne peut pas dépasser 500 000 FCFA.",
  "path": "/api/sorties/demande-pret"
}}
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

Ce qui a disparu : les réponses en texte brut, les objets `{{"success": false, "message": …}}`
et les pages d'erreur HTML de Spring. Un client ne doit plus analyser un message pour
savoir ce qui s'est passé : il lit `code`.

### Exemple avec `VALIDATION_FAILED`

```json
{{
  "status": 400, "code": "VALIDATION_FAILED",
  "message": "Certains champs sont incorrects. Corrigez-les puis recommencez.",
  "errors": {{ "montant": "Le montant du versement doit être supérieur à 0" }}
}}
```

## Où se changent les textes

Dans `src/main/resources/i18n/messages.properties`, sous la clé `error.<CODE>`, et nulle
part ailleurs : aucune classe Java ne contient plus de texte destiné à un utilisateur. Les
règles d'écriture sont en tête de ce fichier — en deux mots : dire ce qui s'est passé puis
ce que la personne peut faire, et jamais de mot technique. La traduction anglaise se fera
en ajoutant `messages_en.properties` à côté, sans toucher au code.

## Le catalogue

{count} codes.

| `code` | HTTP | Message français |
|---|---|---|
{rows}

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
"""


def main():
    content = build()
    if "--check" in sys.argv:
        if not DOC.exists() or DOC.read_text(encoding="utf-8") != content:
            sys.exit("docs/ERREURS-API.md n'est plus à jour : relancez scripts/list-error-codes.py")
        print("docs/ERREURS-API.md est à jour")
        return
    DOC.write_text(content, encoding="utf-8")
    print(f"docs/ERREURS-API.md écrit ({len(read_codes())} codes)")


if __name__ == "__main__":
    main()
