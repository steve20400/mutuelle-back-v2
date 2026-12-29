#!/usr/bin/env python3
"""Convertit les sources PlantUML (puml/) en fichiers draw.io modifiables (drawio/).

Repris du projet de pompage eolien (ELECTRONIQUE/diagrammes-recevoir-instruction), avec trois
adaptations pour ce depot :
  - les diagrammes de classes se reconnaissent au prefixe « classes- » (et non « DCT ») ;
  - la directive « allowmixing » est ignoree, comme les autres directives ;
  - les diagrammes d'etats-transitions sont laisses de cote : le convertisseur ne sait pas les
    traduire, et ils restent donc en PlantUML seulement.

- Diagrammes de séquence : vraies lignes de vie UML, messages (flèches avec texte), cadres alt/opt,
  notes et séparateurs. Les abscisses des lignes de vie sont reprises du SVG produit par PlantUML.
- Diagramme de classes : vraies classes UML (nom, attributs, méthodes), paquetages conteneurs,
  associations, dépendances et agrégation reliées aux classes. Positions reprises du SVG PlantUML.

Usage : python3 vers_drawio.py   (après avoir régénéré svg/ avec PlantUML)
"""
import html, re, textwrap
from pathlib import Path

ICI = Path(__file__).resolve().parent
PUML, SVG, DIO = ICI / "puml", ICI / "svg", ICI / "drawio"
DIO.mkdir(exist_ok=True)


def esc(t):
    """Texte PlantUML -> valeur draw.io (HTML échappé, \\n -> <br>)."""
    t = t.replace("<<", "«").replace(">>", "»")
    return html.escape(t.replace("\\n", "\n"), quote=True).replace("\n", "&lt;br&gt;")


def enveloppe(t, n):
    """Coupe chaque ligne du texte à n caractères (comme maxMessageSize de PlantUML)."""
    out = []
    for seg in t.split("\\n"):
        out += textwrap.wrap(seg, n, break_long_words=False, break_on_hyphens=False) or [""]
    return out


def fichier_drawio(nom, largeur, hauteur, cellules):
    return (f'<mxfile host="app.diagrams.net" type="device"><diagram name="{nom}" id="{nom}">'
            f'<mxGraphModel dx="1200" dy="800" grid="1" gridSize="10" guides="1" tooltips="1" connect="1" arrows="1" '
            f'fold="1" page="1" pageScale="1" pageWidth="{largeur:.0f}" pageHeight="{hauteur:.0f}" math="0" shadow="0">'
            f'<root><mxCell id="0"/><mxCell id="1" parent="0"/>{"".join(cellules)}</root></mxGraphModel></diagram></mxfile>\n')


# =====================================================================  séquence
def sequence(src, svg):
    lignes = [l.strip() for l in src.read_text(encoding="utf-8").splitlines()]
    taille, maxmsg = 13, 260
    titre, parts, evts, pile = "", [], [], []
    pile.append(evts)
    for l in lignes:
        m = re.match(r"skinparam defaultFontSize (\d+)", l)
        if m:
            taille = int(m.group(1)); continue
        m = re.match(r"skinparam maxMessageSize (\d+)", l)
        if m:
            maxmsg = int(m.group(1)); continue
        if not l or l.startswith(("@", "!", "skinparam", "hide", "'", "allowmixing")):
            continue
        if l.startswith("title "):
            titre = l[6:]; continue
        m = re.match(r'(actor|participant)\s+"([^"]+)"\s+as\s+(\w+)', l)
        if m:
            parts.append((m.group(3), m.group(2), m.group(1) == "actor")); continue
        m = re.match(r"(\w+)\s*(-->|->)\s*(\w+)\s*:\s*(.*)", l)
        if m:
            pile[-1].append(("msg", m.group(1), m.group(3), m.group(4), m.group(2) == "-->")); continue
        m = re.match(r"note over (\w+)\s*,\s*(\w+)\s*:\s*(.*)", l)
        if m:
            pile[-1].append(("note", m.group(1), m.group(2), m.group(3))); continue
        m = re.match(r"(alt|loop|opt)\s+(.*)", l)
        if m:
            cadre = ("frame", m.group(1), [(m.group(2), [])])
            pile[-1].append(cadre); pile.append(cadre[2][0][1]); continue
        m = re.match(r"else\s*(.*)", l)
        if m:
            pile.pop()
            cadre = next(e for e in reversed(pile[-1]) if e[0] == "frame")
            cadre[2].append((m.group(1), [])); pile.append(cadre[2][-1][1]); continue
        if l == "end":
            pile.pop(); continue
        m = re.match(r"==\s*(.*?)\s*==", l)
        if m:
            pile[-1].append(("sep", m.group(1))); continue
        raise ValueError(f"ligne non traitée : {l}")

    # abscisses des lignes de vie : lignes verticales pointillées du SVG, dans l'ordre des participants
    s = svg.read_text(encoding="utf-8")
    # La couleur du trait n'est pas figee : ce depot habille les diagrammes en bleu, et la
    # chercher en dur ne trouvait aucune ligne de vie.
    xs = [float(m.group(2)) for m in re.finditer(
        r'<line style="stroke:(#[0-9A-Fa-f]{6});stroke-width:0.5;stroke-dasharray:5.0,5.0;" x1="([\d.]+)" x2="\2"', s)]
    assert len(xs) == len(parts), (len(xs), len(parts))
    X = {p[0]: x + 20 for p, x in zip(parts, xs)}
    cw = 0.56 * taille                      # largeur moyenne d'un caractère (px)
    ncar = int(maxmsg / cw)                 # caractères par ligne de message
    lh = round(taille * 1.35)               # hauteur d'une ligne de texte

    def largeur(lignes_):
        return max(len(x) for x in lignes_) * cw + 16

    # ---- étendue horizontale de chaque élément (pour dimensionner les cadres)
    def etendue(liste):
        x1, x2 = 1e9, -1e9
        for e in liste:
            if e[0] == "msg":
                _, a, b, t, _ = e
                if a == b:
                    a1, a2 = X[a] - 10, X[a] + 45 + largeur(enveloppe(t, ncar))
                else:
                    a1, a2 = min(X[a], X[b]) - 12, max(X[a], X[b]) + 12
            elif e[0] == "note":
                a1, a2 = note_x(e)
            elif e[0] == "frame":
                a1, a2 = cadre_x(e)
            else:
                continue
            x1, x2 = min(x1, a1), max(x2, a2)
        return x1, x2

    def note_x(e):
        _, a, b, t = e
        w = max(largeur(t.split("\\n")), abs(X[a] - X[b]) + 140)
        c = (X[a] + X[b]) / 2
        return c - w / 2, c + w / 2

    def cadre_x(e):
        _, nature, branches = e
        x1, x2 = 1e9, -1e9
        for cond, contenu in branches:
            a1, a2 = etendue(contenu)
            x1, x2 = min(x1, a1 - 12), max(x2, a2 + 12)
        x2 = max(x2, x1 + 62 + max(len(c) for c, _ in branches) * cw * 1.05)
        return x1, x2

    cel, nid = [], [10]

    def nouvel():
        nid[0] += 1
        return f"c{nid[0]}"

    def vertex(val, style, x, y, w, h):
        cel.append(f'<mxCell id="{nouvel()}" value="{val}" style="{style}" vertex="1" parent="1">'
                   f'<mxGeometry x="{x:.0f}" y="{y:.0f}" width="{w:.0f}" height="{h:.0f}" as="geometry"/></mxCell>')

    def arete(val, style, pts):
        (x1, y1), (x2, y2) = pts[0], pts[-1]
        inter = "".join(f'<mxPoint x="{x:.0f}" y="{y:.0f}"/>' for x, y in pts[1:-1])
        inter = f'<Array as="points">{inter}</Array>' if inter else ""
        cel.append(f'<mxCell id="{nouvel()}" value="{val}" style="{style}" edge="1" parent="1">'
                   f'<mxGeometry relative="1" as="geometry"><mxPoint x="{x1:.0f}" y="{y1:.0f}" as="sourcePoint"/>'
                   f'<mxPoint x="{x2:.0f}" y="{y2:.0f}" as="targetPoint"/>{inter}</mxGeometry></mxCell>')

    T = f"fontSize={taille};html=1;"
    texte = f"text;{T}align=left;verticalAlign=top;spacing=0;whiteSpace=nowrap;"
    y = [0]

    def placer(liste):
        for e in liste:
            if e[0] == "msg":
                _, a, b, t, rep = e
                lg = enveloppe(t, ncar)
                fl = ("dashed=1;endArrow=open;endFill=0;endSize=8;" if rep else "endArrow=block;endFill=1;endSize=8;")
                if a == b:
                    hl = lh * len(lg)
                    vertex(esc("\\n".join(lg)), texte, X[a] + 8, y[0] + 4, largeur(lg), hl)
                    y[0] += hl + 8
                    arete("", f"{T}rounded=0;edgeStyle=none;{fl}", [(X[a], y[0]), (X[a] + 32, y[0]),
                                                                    (X[a] + 32, y[0] + 14), (X[a], y[0] + 14)])
                    y[0] += 14 + 12
                else:
                    hl = lh * len(lg)
                    y[0] += hl + 8
                    arete(esc("\\n".join(lg)), f"{T}verticalAlign=bottom;labelBackgroundColor=none;{fl}",
                          [(X[a], y[0]), (X[b], y[0])])
                    y[0] += 12
            elif e[0] == "note":
                x1, x2 = note_x(e)
                n = e[3].count("\\n") + 1
                y[0] += 8
                vertex(esc(e[3]), f"shape=note;{T}whiteSpace=wrap;size=12;align=left;spacingLeft=6;fillColor=#FFFFFF;",
                       x1, y[0], x2 - x1, lh * n + 12)
                y[0] += lh * n + 12 + 10
            elif e[0] == "sep":
                y[0] += 14
                x1, x2 = min(X.values()) - 60, max(X.values()) + 90
                arete("", "endArrow=none;html=1;strokeWidth=2;", [(x1, y[0] + 13), (x2, y[0] + 13)])
                w = len(e[1]) * cw + 30
                vertex(esc(e[1]), f"rounded=0;{T}fontStyle=1;fillColor=#EEEEEE;", (x1 + x2) / 2 - w / 2, y[0], w, 26)
                y[0] += 40
            elif e[0] == "frame":
                _, nature, branches = e
                x1, x2 = cadre_x(e)
                y[0] += 10
                y0, seps = y[0], []
                for i, (cond, contenu) in enumerate(branches):
                    if i:
                        y[0] += 6
                        seps.append((y[0], cond))
                    y[0] += 24
                    placer(contenu)
                y[0] += 8
                vertex(nature, "shape=umlFrame;whiteSpace=wrap;html=1;width=52;height=22;boundedLbl=1;verticalAlign=top;"
                               f"align=left;spacingLeft=6;fontStyle=1;fillColor=none;fontSize={taille};strokeWidth=1.5;",
                       x1, y0, x2 - x1, y[0] - y0)
                vertex(esc(f"[{branches[0][0]}]"), texte + "fontStyle=1;", x1 + 60, y0 + 3, x2 - x1 - 66, 20)
                for ys, cond in seps:
                    arete("", "endArrow=none;dashed=1;html=1;", [(x1, ys), (x2, ys)])
                    vertex(esc(f"[{cond}]"), texte + "fontStyle=1;", x1 + 6, ys + 3, x2 - x1 - 12, 20)
                y[0] += 8

    HAUT_TETE, H_TETE = 80, 50
    y[0] = HAUT_TETE + H_TETE + 10
    placer(evts)
    hauteur = y[0] + 30
    tetes = []
    for code, nom, acteur in parts:
        if acteur:
            st = ("shape=umlLifeline;participant=umlActor;perimeter=lifelinePerimeter;whiteSpace=nowrap;html=1;container=1;"
                  "collapsible=0;recursiveResize=0;verticalAlign=top;spacingTop=36;outlineConnect=0;portConstraint=eastwest;"
                  f"fontSize={taille};")
            w = 20
        else:
            st = ("shape=umlLifeline;perimeter=lifelinePerimeter;whiteSpace=wrap;html=1;container=1;collapsible=0;"
                  f"recursiveResize=0;outlineConnect=0;portConstraint=eastwest;size={H_TETE};fillColor=#F1F1F1;fontSize={taille};")
            w = max(len(x) for x in nom.split("\\n")) * cw + 24
        tetes.append(f'<mxCell id="l_{code}" value="{esc(nom)}" style="{st}" vertex="1" parent="1">'
                     f'<mxGeometry x="{X[code] - w / 2:.0f}" y="{HAUT_TETE}" width="{w:.0f}" '
                     f'height="{hauteur - HAUT_TETE:.0f}" as="geometry"/></mxCell>')
    larg = max([max(X.values()) + 150] + [float(g) + float(w) for g, w in re.findall(
        r'<mxGeometry x="(-?[\d.]+)" y="[\d.]+" width="([\d.]+)"', "".join(cel))])
    t = (f'<mxCell id="titre" value="{esc(titre)}" style="text;html=1;align=center;verticalAlign=middle;fontStyle=1;'
         f'fontSize=15;" vertex="1" parent="1"><mxGeometry x="0" y="10" width="{larg + 20:.0f}" height="50" as="geometry"/></mxCell>')
    return fichier_drawio(src.stem.split("_")[0], larg + 40, hauteur + 30, [t] + tetes + cel)


# =====================================================================  classes
def classes(src, svg):
    lignes = [l.rstrip() for l in src.read_text(encoding="utf-8").splitlines()]
    taille = 11
    titre, paquets, elems, liens, acteurs = "", {}, {}, [], {}
    pq, courant = None, None
    for brute in lignes:
        l = brute.strip()
        m = re.match(r"skinparam defaultFontSize (\d+)", l)
        if m:
            taille = int(m.group(1)); continue
        if courant is not None:
            if l == "}":
                courant = None
            elif l:
                elems[courant]["membres"].append(l)
            continue
        if not l or l.startswith(("@", "!", "skinparam", "hide", "'", "allowmixing", "left to right", "top to bottom")):
            continue
        if l.startswith("title "):
            titre = l[6:]; continue
        m = re.match(r'actor "([^"]+)" as (\w+)$', l)
        if m:
            acteurs[m.group(2)] = m.group(1); continue
        m = re.match(r'package "([^"]+)" as (\w+) \{', l)
        if m:
            pq = m.group(2); paquets[pq] = m.group(1); continue
        m = re.match(r'(class|enum|interface) (?:"([^"]+)" as )?(\w+)(?: <<(.+?)>>)? \{', l)
        if m:
            courant = m.group(3)
            elems[courant] = dict(genre=m.group(1), nom=m.group(2) or m.group(3),
                                  stereo=m.group(4), paquet=pq, membres=[]); continue
        if l == "}":
            pq = None; continue
        m = re.match(r'(\w+)\s*(?:"([^"]+)"\s*)?(-\[hidden\]\w+-|-->|\.\.>|o--|-\[hidden\]\w+->)\s*(?:"([^"]+)"\s*)?(\w+)\s*(?::\s*(.*))?$', l)
        if m:
            if "hidden" not in m.group(3):
                liens.append(dict(a=m.group(1), ma=m.group(2), type=m.group(3), mb=m.group(4), b=m.group(5), lab=m.group(6)))
            continue
        raise ValueError(f"ligne non traitée : {l}")

    s = svg.read_text(encoding="utf-8")

    def rect(groupe):
        m = re.search(rf'<g id="{groupe}">\s*<rect[^>]*?height="([\d.]+)"[^>]*?width="([\d.]+)" x="([\d.]+)" y="([\d.]+)"', s)
        h, w, x, y = map(float, m.groups())
        return x, y, w, h

    cw, lh = 0.6 * taille, round(taille * 1.4)
    cel = []
    geo_pq = {}
    for code, nom in paquets.items():
        x, y, w, h = rect(f"cluster_{code}")
        geo_pq[code] = (x, y)
        cel.append(f'<mxCell id="p_{code}" value="{esc(nom)}" style="rounded=0;whiteSpace=wrap;html=1;fillColor=none;'
                   f'verticalAlign=top;fontStyle=1;container=1;collapsible=0;strokeWidth=1.5;fontSize={taille};" vertex="1" parent="1">'
                   f'<mxGeometry x="{x:.0f}" y="{y:.0f}" width="{w:.0f}" height="{h:.0f}" as="geometry"/></mxCell>')
    texte = (f"text;strokeColor=none;fillColor=none;align=left;verticalAlign=top;spacingLeft=4;spacingRight=4;overflow=hidden;"
             f"rotatable=0;points=[[0,0.5],[1,0.5]];portConstraint=eastwest;whiteSpace=nowrap;html=1;fontSize={taille - 1};spacingTop=0;")
    trait = ("line;strokeWidth=1;fillColor=none;align=left;verticalAlign=middle;spacingTop=-1;spacingLeft=3;spacingRight=3;"
             "rotatable=0;labelPosition=right;points=[];portConstraint=eastwest;strokeColor=inherit;")
    for nom, e in elems.items():
        x, y, w, h = rect(f"elem_{nom}")
        g = re.search(rf'<g id="elem_{nom}">(.*?)</g>', s, re.S).group(1)
        seps = sorted(float(v) for v in re.findall(r'<line[^>]*y1="([\d.]+)"', g))
        stereo = {"enum": "enumeration", "interface": "interface"}.get(e["genre"], e["stereo"])
        affiche = e.get("nom", nom)
        entete = (f"«{stereo}»<br><b>{affiche}</b>" if stereo else f"<b>{affiche}</b>")
        membres = e["membres"]
        champ = lambda m: m.startswith("{field}")
        est_meth = lambda m: re.match(r"^[+\-#~]?\s*\w+\(", m) is not None
        attrs = [m.replace("{field} ", "") for m in membres if champ(m) or not est_meth(m)]
        meths = [m for m in membres if not champ(m) and est_meth(m)]
        compart = [attrs, meths] if len(seps) >= 2 else [c for c in (attrs, meths) if c]
        if stereo:
            w = max(w, (len(stereo) + 2) * 0.58 * taille + 12)
        w = max(w, (len(affiche) + 2) * 0.58 * taille + 12)
        dec = 8 if stereo else 0                            # place pour la 2e ligne d'en-tête (stéréotype)
        bornes = [y] + [v + dec for v in seps] + [y + h + dec]
        h += dec
        start = bornes[1] - y
        px, py = geo_pq[e["paquet"]] if e["paquet"] else (0, 0)
        parent = f"p_{e['paquet']}" if e["paquet"] else "1"
        cel.append(f'<mxCell id="k_{nom}" value="{html.escape(entete, quote=True)}" style="swimlane;fontStyle=0;align=center;'
                   f'verticalAlign=top;childLayout=stackLayout;horizontal=1;startSize={start:.0f};horizontalStack=0;resizeParent=1;'
                   f'resizeParentMax=0;resizeLast=0;collapsible=1;marginBottom=0;whiteSpace=wrap;html=1;fillColor=#F1F1F1;'
                   f'fontSize={taille};" vertex="1" parent="{parent}"><mxGeometry x="{x - px:.0f}" y="{y - py:.0f}" '
                   f'width="{w:.0f}" height="{h:.0f}" as="geometry"/></mxCell>')
        for i, c in enumerate(compart):
            y1, y2 = bornes[1 + i] - y, bornes[2 + i] - y
            if i:
                cel.append(f'<mxCell id="k_{nom}_t{i}" value="" style="{trait}" vertex="1" parent="k_{nom}">'
                           f'<mxGeometry y="{y1:.0f}" width="{w:.0f}" height="1" as="geometry"/></mxCell>')
            cel.append(f'<mxCell id="k_{nom}_c{i}" value="{esc(chr(10).join(c))}" style="{texte}" vertex="1" parent="k_{nom}">'
                       f'<mxGeometry y="{y1:.0f}" width="{w:.0f}" height="{y2 - y1:.0f}" as="geometry"/></mxCell>')

    for code, nom in acteurs.items():
        g = re.search(rf'<g id="elem_{code}">(.*?)</g>', s, re.S).group(1)
        e_ = re.search(r'<ellipse cx="([\d.]+)" cy="([\d.]+)"[^>]*rx="([\d.]+)"', g)
        cx, cy, r = map(float, e_.groups())
        ys = [float(v) for v in re.findall(r"[ML][\d.]+,([\d.]+)", g)]
        bas = max(ys) if ys else cy + 40
        cel.append(f'<mxCell id="k_{code}" value="{esc(nom)}" style="shape=umlActor;verticalLabelPosition=bottom;'
                   f'verticalAlign=top;html=1;outlineConnect=0;fontSize={taille};" vertex="1" parent="1">'
                   f'<mxGeometry x="{cx - 15:.0f}" y="{cy - r:.0f}" width="30" height="{bas - cy + r:.0f}" as="geometry"/></mxCell>')

    styles = {
        "-->": "endArrow=open;endFill=0;endSize=10;",
        "..>": "endArrow=open;endFill=0;endSize=10;dashed=1;",
        "o--": "startArrow=diamondThin;startFill=0;startSize=16;endArrow=none;",
    }
    for i, L in enumerate(liens):
        st = (f"html=1;rounded=0;edgeStyle=none;fontSize={taille};labelBackgroundColor=#FFFFFF;" + styles[L["type"]])
        val = esc(L["lab"]) if L["lab"] else ""
        m = re.search(rf'<g id="link_{L["a"]}_{L["b"]}"><path[^>]*? d="([^"]+)"', s)
        nums = [tuple(map(float, p.split(","))) for p in re.findall(r"-?[\d.]+,-?[\d.]+", m.group(1))] if m else []
        pts = nums[3:-1:3] if len(nums) > 4 else []        # extrémités des segments de Bézier intermédiaires
        pts = "".join(f'<mxPoint x="{px_:.0f}" y="{py_:.0f}"/>' for px_, py_ in pts)
        pts = f'<Array as="points">{pts}</Array>' if pts else ""
        cel.append(f'<mxCell id="e{i}" value="{val}" style="{st}" edge="1" parent="1" source="k_{L["a"]}" target="k_{L["b"]}">'
                   f'<mxGeometry relative="1" as="geometry">{pts}</mxGeometry></mxCell>')
        for cote, mult in ((-1, L["ma"]), (1, L["mb"])):
            if mult:
                cel.append(f'<mxCell id="e{i}_{cote + 1}" value="{esc(mult)}" style="edgeLabel;html=1;align=center;'
                           f'verticalAlign=middle;resizable=0;points=[];fontSize={taille};" vertex="1" connectable="0" '
                           f'parent="e{i}"><mxGeometry x="{0.8 * cote}" relative="1" as="geometry">'
                           f'<mxPoint x="12" y="0" as="offset"/></mxGeometry></mxCell>')
    vb = re.search(r'viewBox="0 0 ([\d.]+) ([\d.]+)"', s)
    W, H = float(vb.group(1)), float(vb.group(2))
    t = (f'<mxCell id="titre" value="{esc(titre)}" style="text;html=1;align=center;verticalAlign=middle;fontStyle=1;'
         f'fontSize=15;" vertex="1" parent="1"><mxGeometry x="0" y="5" width="{W:.0f}" height="30" as="geometry"/></mxCell>')
    return fichier_drawio(src.stem.split("_")[0], W + 40, H + 40, [t] + cel)


if __name__ == "__main__":
    for src in sorted(PUML.glob("*.puml")):
        if src.stem.startswith("etats-"):
            # Etats-transitions : non traduits, ils restent en PlantUML.
            continue
        svg = SVG / f"{src.stem}.svg"
        contenu = classes(src, svg) if src.stem.startswith("classes-") else sequence(src, svg)
        (DIO / f"{src.stem}.drawio").write_text(contenu, encoding="utf-8")
        print("écrit", (DIO / f"{src.stem}.drawio").name)
