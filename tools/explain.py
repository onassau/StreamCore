#!/usr/bin/env python3
"""Draws the explaining pictures of the README: python3 tools/explain.py

One idea per picture, left "before" and right "after", or steps from left to right. Few words, large enough to read on
a phone. The drawing part is the same in the three StreamCore repositories; the pictures of this app are at the end.
"""
from html import escape
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "docs/diagrams/tour"
BG, PANEL, EDGE, CARD, MINT, TEXT, SOFT, GOLD, RED = "#0c1917", "#192c28", "#36584f", "#23463b", "#a1e8c1", "#f2faf6", "#c0d3ca", "#ffde99", "#f09a8c"
SKY = {"blue": ("#295170", "#8fd2dd", "#11384c"), "pink": ("#6b3558", "#f2b5cf", "#3d1c33"), "gold": ("#7a5626", "#f3cf8a", "#46300f"),
       "ice": ("#3b4a6b", "#d8e6f7", "#1f2942"), "green": ("#2c5f49", "#9fdcb4", "#143527"), "rust": ("#7a3d2a", "#f0a988", "#43200f")}


class Picture:
    def __init__(self, title, text, height=298, width=720):
        self.w, self.h, self.parts = width, height, []
        self.head = (f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{height}" viewBox="0 0 {width} {height}" role="img" aria-labelledby="title description">\n'
                     f'<title id="title">{escape(title)}</title>\n<desc id="description">{escape(text)}</desc>\n'
                     f'<rect width="{width}" height="{height}" rx="22" fill="{BG}"/>\n<g font-family="Arial, Liberation Sans, sans-serif">\n')

    def add(self, part):
        self.parts.append(part)
        return self

    def text(self, x, y, value, size=22, color=TEXT, bold=True, anchor="middle"):
        return self.add(f'<text x="{x:g}" y="{y:g}" font-size="{size}" fill="{color}"{" font-weight=\"700\"" if bold else ""} text-anchor="{anchor}">{escape(value)}</text>')

    def lines(self, x, y, values, size=20, color=SOFT, bold=False, anchor="middle", step=None):
        for i, value in enumerate(values):
            self.text(x, y + i * (step or size * 1.35), value, size, color, bold, anchor)
        return self

    def rect(self, x, y, w, h, r=14, fill=PANEL, stroke=EDGE, width=1, dash=False):
        return self.add(f'<rect x="{x:g}" y="{y:g}" width="{w:g}" height="{h:g}" rx="{r}" fill="{fill}" stroke="{stroke}" stroke-width="{width}"{" stroke-dasharray=\"7 6\"" if dash else ""}/>')

    def path(self, d, color=MINT, width=5, fill="none", dash=False):
        return self.add(f'<path d="{d}" fill="{fill}" stroke="{color}" stroke-width="{width}" stroke-linecap="round" stroke-linejoin="round"{" stroke-dasharray=\"2 9\"" if dash else ""}/>')

    def arrow(self, x, y, length=42, color=MINT):
        return self.path(f"M{x:g} {y:g}h{length:g}m-16 -16l16 16l-16 16", color, 6)

    def both(self, x, y, length, color=MINT, dash=False):
        self.path(f"M{x:g} {y:g}h{length:g}", color, 4, dash=dash)
        return self.path(f"M{x + 11:g} {y - 11:g}l-11 11l11 11M{x + length - 11:g} {y - 11:g}l11 11l-11 11", color, 4)

    def two(self, left, right, split=(18, 302, 395, 307), top=68, bottom=20):
        """The frame of every "before and after": two panels with an arrow between them."""
        a, aw, b, bw = split
        self.text(a + aw / 2, 48, left, 28, SOFT).text(b + bw / 2, 48, right, 28, MINT)
        self.rect(a, top, aw, self.h - top - bottom).rect(b, top, bw, self.h - top - bottom)
        gap = b - a - aw
        return self.arrow(a + aw + gap / 2 - 20, top + (self.h - top - bottom) / 2, 40)

    def poster(self, x, y, w, h, color="blue", number=None, missing=False):
        if missing:
            self.rect(x, y, w, h, 9, "none", SOFT, 2, True)
            return self.text(x + w / 2, y + h / 2 + 10, "?", 30, SOFT)
        sky, light, dark = SKY[color]
        self.add(f'<svg x="{x:g}" y="{y:g}" width="{w:g}" height="{h:g}" viewBox="0 0 100 140" preserveAspectRatio="none"><rect width="100" height="140" rx="9" fill="{sky}"/>'
                 f'<circle cx="68" cy="38" r="19" fill="{GOLD}"/><path d="M0 81L37 28L69 80L88 58L100 82V126H0Z" fill="{light}"/>'
                 f'<path d="M0 68L29 90L68 62L100 99V132Q100 140 92 140H8Q0 140 0 132Z" fill="{dark}"/></svg>')
        if number is not None:
            self.add(f'<circle cx="{x + 15:g}" cy="{y + 15:g}" r="14" fill="{BG}"/>').text(x + 15, y + 21, str(number), 17)
        return self

    def phone(self, x, y, w, h, edge=MINT):
        self.rect(x, y, w, h, 16, "#0a1311", edge, 3)
        return self.rect(x + w / 2 - 12, y + 7, 24, 4, 2, edge, "none", 0)

    def heart(self, x, y, s=1.0, color="#4be39a"):
        return self.add(f'<path transform="translate({x:g} {y:g}) scale({s:g})" d="M0 12C-22 -2 -15 -17 -6 -15C-2 -14 0 -10 0 -8C0 -10 2 -14 6 -15C15 -17 22 -2 0 12Z" fill="{color}"/>')

    def check(self, x, y, s=1.0, color=MINT):
        return self.path(f"M{x - 8 * s:g} {y:g}l{6 * s:g} {6 * s:g}l{11 * s:g} {-13 * s:g}", color, 4 * s)

    def cross(self, x, y, s=1.0, color=RED):
        return self.path(f"M{x - 6 * s:g} {y - 6 * s:g}l{12 * s:g} {12 * s:g}m0 {-12 * s:g}l{-12 * s:g} {12 * s:g}", color, 4 * s)

    def pill(self, x, y, w, value, fill=CARD, stroke=MINT, color=TEXT, size=19, h=36, dash=False):
        return self.rect(x, y, w, h, h // 2, fill, stroke, 2, dash).text(x + w / 2, y + h / 2 + size * .36, value, size, color)

    def box(self, x, y, w, h, title, values=(), own=True, dash=False, size=19):
        self.rect(x, y, w, h, 14, CARD if own else PANEL, MINT if own else EDGE, 2, dash)
        self.text(x + w / 2, y + 32, title, 22)
        return self.lines(x + w / 2, y + 62, values, size)

    def steps(self, items, top=68, bottom=20):
        """Three steps with a number, a title, a drawing (called with the middle and the top) and one line."""
        w = (self.w - 36 - 2 * 38) / 3
        for i, (title, draw, line) in enumerate(items):
            x = 18 + i * (w + 38)
            self.rect(x, top, w, self.h - top - bottom)
            self.text(x + w / 2, 46, f"{i + 1}. {title}", 24, MINT if i == 2 else SOFT)
            draw(self, x + w / 2, top + 18)
            self.lines(x + w / 2, self.h - bottom - 14 - 25 * (len(line) - 1), line, 19, TEXT, step=25)
            if i < 2:
                self.path(f"M{x + w + 11:g} {top + (self.h - top - bottom) / 2 - 11:g}l12 11l-12 11", MINT, 5)
        return self

    def save(self, name):
        OUT.mkdir(parents=True, exist_ok=True)
        (OUT / f"{name}.svg").write_text(self.head + "\n".join(self.parts) + "\n</g>\n</svg>\n", encoding="utf-8")


def start(name, title, text, a, b, c):
    """The same three steps to begin with in every app."""
    def app(p, x, y): p.phone(x - 38, y, 76, 126).path(f"M{x:g} {y + 38:g}v44m-16 -16l16 16l16 -16", MINT, 6)
    def link(p, x, y): p.phone(x - 78, y + 12, 60, 102).phone(x + 18, y + 12, 60, 102, GOLD).both(x - 14, y + 63, 28)
    def done(p, x, y): p.phone(x - 38, y, 76, 126).poster(x - 26, y + 22, 52, 72, "blue").check(x, y + 110)
    Picture(title, text, 306).steps([(a[0], app, a[1:]), (b[0], link, b[1:]), (c[0], done, c[1:])]).save(name)


def versions(name, title, text, build, signed, you):
    def test(p, x, y): p.rect(x - 60, y + 14, 120, 92, 10, BG, EDGE).lines(x - 42, y + 44, ["✓ tests", "✓ scan", "✓ e2e"], 18, MINT, anchor="start", step=25)
    def key(p, x, y): p.add(f'<circle cx="{x - 24:g}" cy="{y + 58:g}" r="24" fill="none" stroke="{GOLD}" stroke-width="8"/>').path(f"M{x:g} {y + 58:g}h52m-14 0v18m-16 -18v13", GOLD, 8)
    def get(p, x, y): p.phone(x - 38, y - 4, 76, 120).path(f"M{x:g} {y + 32:g}v44m-16 -16l16 16l16 -16", MINT, 6)
    Picture(title, text, 306).steps([(build[0], test, build[1:]), (signed[0], key, signed[1:]), (you[0], get, you[1:])]).save(name)


def order(name, t):
    p = Picture(t[0], t[1], 300).two(t[2], t[3], (18, 318, 384, 318))
    names = dict(zip("wsla", t[4])); col = {"w": "ice", "s": "green", "l": "pink", "a": "rust"}
    for x0, seq in ((26, "wsla"), (392, "lsaw")):
        for i, k in enumerate(seq):
            x = x0 + i * 77
            p.poster(x, 98, 68, 96, col[k], i + 1).text(x + 34, 222, names[k], 18)
            if x0 > 300: p.check(x + 34, 248)
    p.text(177, 256, t[5], 18, SOFT, False)
    p.save(name)


def together(name, t):
    p = Picture(t[0], t[1], 306).two(t[2], t[3], (18, 350, 430, 272))
    for i, who in enumerate(t[4]):
        x = 34 + i * 112
        p.phone(x, 84, 94, 148).poster(x + 15, 102, 64, 84, "blue").heart(x + 47, 210, 1.1).text(x + 47, 262, who, 19)
    p.rect(486, 84, 160, 186, 14, CARD, MINT, 3).poster(526, 98, 80, 104, "blue").heart(546, 236, 1.2).text(566, 244, t[5], 23, MINT, anchor="start")
    p.save(name)


def series(name, t):
    p = Picture(t[0], t[1], 300).two(t[2], t[3], (18, 372, 452, 250))
    for i, state in enumerate(("seen", "seen", "half", "miss", "open")):
        x = 30 + i * 71
        if state == "miss": p.rect(x, 108, 62, 62, 9, "none", RED, 2, True)
        else: p.rect(x, 108, 62, 62, 9, CARD, MINT if state == "half" else EDGE, 3 if state == "half" else 1)
        p.text(x + 31, 147, str(i + 1), 26, RED if state == "miss" else TEXT)
        if state == "seen": p.check(x + 31, 196)
        if state == "half": p.rect(x, 188, 62, 9, 4, PANEL, EDGE).rect(x, 188, 34, 9, 4, MINT, "none", 0)
        if state == "miss": p.cross(x + 31, 194)
    p.text(204, 248, t[4], 20, RED, False)
    p.rect(480, 92, 194, 98, 12, CARD, MINT, 3).path("M560 120v42l36 -21z", MINT, 3, MINT).text(577, 222, t[5], 21).text(577, 250, t[6], 20, SOFT, False)
    p.save(name)


def tv(name, t):
    p = Picture(t[0], t[1], 300).two(t[2], t[3], (18, 200, 290, 412))
    for i, c in enumerate(t[4]): p.rect(32, 84 + i * 47, 172, 38, 8, CARD, EDGE).text(118, 110 + i * 47, c, 19)
    p.path("M430 72V274", GOLD, 4).path("M422 70h16l-8 10z", GOLD, 2, GOLD)
    for i, (a, b, w) in enumerate(t[5]):
        y = 84 + i * 47
        p.rect(304, y, w, 38, 8, CARD, MINT, 2).text(304 + w / 2, y + 26, a, 18).rect(312 + w, y, 376 - w, 38, 8, PANEL, EDGE).text(312 + w + (376 - w) / 2, y + 26, b, 18, SOFT, False)
    p.save(name)


def apps(name, t):
    p = Picture(t[0], t[1], 350)
    p.text(360, 46, t[0], 27, MINT)
    p.box(235, 76, 250, 160, "StreamCore", t[2]).box(18, 100, 172, 136, "Companion", t[3], False, True, 18).box(530, 100, 172, 136, "Mesh", t[4], False, True, 18)
    p.both(196, 166, 33).both(491, 166, 33)
    p.lines(360, 280, t[5], 20, SOFT).save(name)


def demo(name, t):
    p = Picture(t[0], t[1], 306).two(t[2], t[3], (18, 200, 320, 382))
    p.phone(70, 84, 96, 186).rect(84, 118, 68, 40, 8, "none", EDGE, 2, True).pill(82, 214, 72, "Demo", MINT, MINT, BG, 18, 34)
    for r in range(2):
        for i in range(6): p.poster(338 + i * 59, 86 + r * 82, 50, 70, list(SKY)[(i + r * 2) % 6])
    p.text(511, 272, t[4], 20, MINT).save(name)


def privacy(name, t):
    p = Picture(t[0], t[1], 336).two(t[2], t[3], (18, 380, 452, 250))
    for i, v in enumerate(t[4]): p.pill(36 + (i % 2) * 176, 88 + (i // 2) * 52, 166, v, size=18)
    p.lines(208, 268, t[6], 19, SOFT)
    for i, v in enumerate(t[5]): p.pill(476, 88 + i * 52, 202, v, PANEL, GOLD, size=18, dash=True)
    p.save(name)


def roadmap(name, t):
    p = Picture(t[0], t[1], 270)
    for i, (head, rows) in enumerate(t[2]):
        x = 18 + i * 234
        p.text(x + 108, 46, head, 25, (MINT, TEXT, SOFT)[i]).rect(x, 66, 216, 184, 14, CARD if i == 0 else PANEL, (MINT, EDGE, EDGE)[i], 2, i == 2)
        p.lines(x + 108, 104, rows, 19, TEXT if i < 2 else SOFT, step=32)
        if i < 2: p.path(f"M{x + 220:g} 147l9 11l-9 11", MINT, 4)
    p.save(name)


for x, n in (("", 0), ("-nl", 1)):
    order("order" + x, (("Two orders of one film series", "Left the order of release: winter, summer, spring, autumn. Right the order of the story: spring, summer, autumn, winter.", "By release", "By the story", ("Winter", "Summer", "Spring", "Autumn"), "Winter came out first"),
                        ("Twee volgordes van één filmreeks", "Links de volgorde van uitkomen: winter, zomer, lente, herfst. Rechts de volgorde van het verhaal: lente, zomer, herfst, winter.", "Op jaartal", "Op tijdlijn", ("Winter", "Zomer", "Lente", "Herfst"), "Winter kwam als eerste uit"))[n])
    together("together" + x, (("Everyone swipes, one film wins", "Three people like the same film on their own device. That film is the match.", "Everyone swipes", "One film", ("You", "Kelly", "Sam"), "Match"),
                              ("Iedereen swipet, één film wint", "Drie mensen vinden op hun eigen toestel dezelfde film leuk. Die film is de match.", "Iedereen swipet", "Eén film", ("Jij", "Kelly", "Sam"), "Match"))[n])
    series("series" + x, (("Continue where you stopped", "Episodes one and two are seen, three is halfway, four is missing at the provider. The app offers to continue with three.", "One season", "One button", "Episode 4 is missing", "Continue", "Episode 3, halfway"),
                          ("Verder waar je stopte", "Aflevering één en twee zijn gezien, drie is half gezien, vier ontbreekt bij de provider. De app biedt aan om verder te gaan met drie.", "Eén seizoen", "Eén knop", "Aflevering 4 ontbreekt", "Verder kijken", "Aflevering 3, halverwege"))[n])
    tv("tv" + x, (("From channels to what is on", "Left a list of channels. Right the same channels with the current and the next programme; a line marks the present moment.", "Channels", "Now and next", ("News", "Sport", "Movies", "Kids"), (("Headlines", "Weather", 190), ("Live match", "Analysis", 236), ("Red Sand", "Coral", 160), ("Little Giant", "Cosmos", 206))),
                  ("Van zenders naar wat er nu is", "Links een lijst met zenders. Rechts dezelfde zenders met het programma van nu en straks; een lijn geeft het huidige moment aan.", "Zenders", "Nu en straks", ("Nieuws", "Sport", "Film", "Kids"), (("Journaal", "Weer", 190), ("Wedstrijd", "Analyse", 236), ("Rood Zand", "Koraal", 160), ("Kleine Reus", "Kosmos", 206))))[n])
    apps("apps" + x, (("Three apps, one job each", "StreamCore keeps the catalog, playback and choices. The optional Companion brings knowledge about titles. The optional Mesh connects your own devices.", ("Your sources and catalog", "Playback and history", "Every decision", "Complete by itself"), ("What a film", "is about", "optional"), ("Your own", "devices", "optional"), ("Add-ons never receive stream addresses,", "passwords or viewing history.")),
                      ("Drie apps, elk één taak", "StreamCore bewaart de catalogus, het afspelen en de keuzes. De optionele Companion brengt kennis over titels. De optionele Mesh verbindt je eigen apparaten.", ("Je bronnen en catalogus", "Afspelen en geschiedenis", "Elke beslissing", "Compleet op zichzelf"), ("Waar een film", "over gaat", "optioneel"), ("Je eigen", "apparaten", "optioneel"), ("Add-ons krijgen nooit streamadressen,", "wachtwoorden of kijkgeschiedenis.")))[n])
    demo("demo" + x, (("One tap fills the app", "Left an empty app with a demo button. Right the app filled with films, series and channels.", "Empty", "One tap later", "49 films · 15 series · 14 channels"),
                      ("Eén tik vult de app", "Links een lege app met een demoknop. Rechts de app gevuld met films, series en zenders.", "Leeg", "Eén tik later", "49 films · 15 series · 14 zenders"))[n])
    privacy("privacy" + x, (("What stays and what leaves", "Catalog, history, passwords, profiles and choices stay on the device. Only what you switch on asks something outside.", "Stays on your device", "Only if you want", ("Catalog", "History", "Passwords", "Profiles", "Choices", "Settings"), ("Film details", "Trailers", "Own devices"), ("No account, no ads,", "no tracking.")),
                            ("Wat blijft en wat weggaat", "Catalogus, geschiedenis, wachtwoorden, profielen en keuzes blijven op het toestel. Alleen wat je aanzet, vraagt iets buiten het toestel.", "Blijft op je toestel", "Alleen als jij wilt", ("Catalogus", "Geschiedenis", "Wachtwoorden", "Profielen", "Keuzes", "Instellingen"), ("Filmgegevens", "Trailers", "Eigen toestellen"), ("Geen account, geen reclame,", "geen tracking.")))[n])
    roadmap("roadmap" + x, (("Where StreamCore is going", "Now: version 0.8.1. Next: the TV guide, profiles on every device and an encrypted backup. Later: Android TV and family controls.", (("Now · v0.8.1", ("Film series", "Swipe together", "Device sync", "Dutch, English")), ("Next", ("TV and guide", "Profiles on", "every device", "Encrypted backup")), ("Later", ("Android TV", "Family controls", "Shared lookups", "Statistics")))),
                            ("Waar StreamCore naartoe gaat", "Nu: versie 0.8.1. Hierna: de tv-gids, profielen op elk apparaat en een versleutelde back-up. Later: Android TV en gezinsbeheer.", (("Nu · v0.8.1", ("Filmreeksen", "Samen swipen", "Apparaatsync", "Nederlands, Engels")), ("Hierna", ("Tv en gids", "Profielen op", "elk apparaat", "Veilige back-up")), ("Later", ("Android TV", "Gezinsbeheer", "Samen opzoeken", "Statistieken")))))[n])
    start("start" + x, *(("Three steps to your first film", "Install the app, add your own source or the demo, and watch.", ("Install", "Download the", "signed APK"), ("Add a source", "Your provider,", "or the demo"), ("Watch", "Sync and", "press play")),
                         ("Drie stappen naar je eerste film", "Installeer de app, voeg je eigen bron of de demo toe, en kijk.", ("Installeer", "Download de", "ondertekende APK"), ("Bron", "Je provider,", "of de demo"), ("Kijk", "Synchroniseer", "en speel af")))[n])
    versions("versions" + x, *(("How a version reaches you", "Every change is tested, then signed after the owner approves, and then offered as a download that updates the installed app.", ("Tested", "Test build", "from develop"), ("Signed", "After approval", "by the owner"), ("Yours", "Updates your", "installed app")),
                               ("Hoe een versie bij je komt", "Elke wijziging wordt getest, na akkoord van de eigenaar ondertekend, en dan aangeboden als download die de geïnstalleerde app bijwerkt.", ("Getest", "Testversie", "van develop"), ("Ondertekend", "Na akkoord van", "de eigenaar"), ("Van jou", "Werkt je app", "gewoon bij")))[n])
