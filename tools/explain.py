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
    p = Picture(t[0], t[1], 452)
    p.text(360, 46, t[0], 27, MINT).box(200, 70, 320, 164, "StreamCore", t[2])
    p.path("M126 272V252H594V272M360 234V272", MINT, 3)
    for i, (head, rows) in enumerate(t[3]): p.box(18 + i * 234, 272, 216, 130, head, rows, False, True, 18)
    p.text(360, 434, t[4], 20, SOFT).save(name)


def system_map():
    """The technical map of docs/architecture.md and docs/what-works.md."""
    p = Picture("The current system, v0.9.2", "Your sources go into StreamCore, which keeps the encrypted catalog, recognises titles, plays them and takes every decision. "
                "Three optional add-ons connect through Android: the Metadata Companion to services on the internet, Synced Devices Mesh to your own devices, and Offline Travel Cinema to sealed storage on the device. A TV is reached by StreamCore itself.", 780, 1100)
    p.text(550, 46, "The current system · v0.9.2 on develop", 28, MINT)
    p.box(30, 76, 200, 120, "Your sources", ("Playlists, accounts", "and TV guides"), False)
    p.box(30, 256, 200, 120, "Your TV", ("DLNA, webOS, FCast", "over your own network"), False)
    p.rect(300, 76, 770, 370, 16, "none", MINT, 3).text(685, 112, "StreamCore", 25).text(685, 140, "complete by itself, every decision is taken here", 18, SOFT)
    p.path("M232 136H290m-10 -8l12 8l-12 8", MINT, 4).path("M298 316H242m10 -8l-12 8l12 8", MINT, 4)
    parts = (("Catalog", ("Encrypted database", "Import switches at the end", "Time Machine")), ("Recognition", ("Title rules, bundles", "Your choice always wins", "Refused pairs stay apart")),
             ("Metadata engine", ("One queue for all lookups", "On screen goes first", "Kept at most 150 days")), ("Player", ("Best stream, failover", "Trailers, subtitles", "Stream to a TV")),
             ("Screens", ("TV with guide, films, series", "Lists, people, film series", "Library, swipe together")), ("Profiles", ("Favorites, positions", "Watch on another device", "Kids screen")))
    for i, (head, rows) in enumerate(parts): p.box(318 + (i % 3) * 248, 160 + (i // 3) * 142, 236, 130, head, rows, True, size=17)
    p.text(685, 482, "Android service between apps · signer checked on every call · consent per capability", 18, GOLD)
    p.path("M685 446V462M685 494V510M168 540V510H932V540M550 510V540", GOLD, 3)
    add = (("Metadata Companion", ("Details, artwork, cast, lists", "Ratings, trailers, subtitles", "Holds your own keys")), ("Synced Devices Mesh", ("Pairing and encrypted transport", "Recognised titles, swipe rooms", "Films sent to a device")),
           ("Offline Travel Cinema", ("Queue, Wi-Fi and charging rules", "Titles in sealed storage", "No internet permission")))
    out = (("Services on the internet", "each off until you switch it on"), ("Your own paired devices", "directly, without a server"), ("Storage of this device", "a trip, the kids screen, the TV"))
    for i, (head, rows) in enumerate(add):
        x = 30 + i * 358
        p.box(x, 540, 324, 126, head, rows, False, True, 18).path(f"M{x + 162} 668V690m-7 -8l7 9l7 -9", EDGE, 4)
        p.text(x + 162, 716, out[i][0], 20).text(x + 162, 742, out[i][1], 17, SOFT, False)
    p.save("../system-map-v092")


def proven():
    p = Picture("From an idea to proven", "Five steps: built, checked by automated tests, on develop with a test version, released with a signature, and tried on a real device. Each step is recorded separately; the last one is never assumed.", 290, 1100)
    p.text(550, 46, "Five steps, each recorded on its own", 27, MINT)
    for i, (head, rows) in enumerate((("Built", ("The code and", "the page about it")), ("Checked", ("Automated tests", "are green")), ("On develop", ("In a test version", "you can install")), ("Released", ("Signed, after the", "owner's approval")), ("Tried for real", ("On a device, with", "a real source")))):
        x = 24 + i * 214
        p.box(x, 96, 196, 118, head, rows, i < 4, i == 4, 18).add(f'<circle cx="{x + 98}" cy="90" r="17" fill="{MINT if i < 4 else GOLD}"/>').text(x + 98, 97, str(i + 1), 19, BG)
    p.text(550, 258, "A green test never counts as a test on a real device.", 20, SOFT).save("../proven")


def one_answer():
    p = Picture("Planned for v0.9.4: one answer and one form", "Now three parts of the app each decide whether a title is in the catalog. Planned: one recognition that weighs evidence, identity and your decisions, and on top of it one form of storage that travelling profiles and the encrypted backup both use.", 542, 1100)
    p.text(270, 46, "Now", 27, SOFT).text(820, 46, "Planned for v0.9.4", 27, MINT).rect(24, 66, 492, 452).rect(584, 66, 492, 452)
    p.path("M536 270l14 13l-14 13", MINT, 5)
    for i, (a, b) in enumerate((("Lists, film series, people", "own rules"), ("Related titles", "own rules"), ("TV guide", "own rules"))):
        p.rect(48, 92 + i * 86, 444, 70, 14, PANEL, GOLD, 2).text(66, 134 + i * 86, a, 21, TEXT, True, "start").text(474, 134 + i * 86, b, 18, GOLD, True, "end")
    p.rect(48, 366, 444, 104, 14, PANEL, GOLD, 2).text(270, 404, "Favorites and watchlist", 21).text(270, 434, "belong to one stream, not to the film", 18, SOFT)
    p.pill(608, 90, 138, "Lists", PANEL, EDGE, size=18).pill(760, 90, 138, "Related", PANEL, EDGE, size=18).pill(912, 90, 138, "TV guide", PANEL, EDGE, size=18)
    p.path("M830 130V154m-8 -9l8 10l8 -10", MINT, 4).box(608, 162, 442, 84, "One recognition", ("Evidence · identity · your decisions",), True)
    p.path("M830 250V288m-8 -9l8 10l8 -10", MINT, 4).box(608, 296, 442, 82, "One form of what you keep", ("Designed once, belongs to the film",), True)
    p.path("M719 382V404m-8 -9l8 10l8 -10M939 382V404m-8 -9l8 10l8 -10", MINT, 4)
    p.box(608, 412, 214, 82, "Profiles", ("that travel · v0.9.6",), False, True, 16).box(836, 412, 214, 82, "Backup", ("encrypted · v0.9.7",), False, True, 16)
    p.save("../one-answer")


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


def three(name, texts, draws, height=306):
    """Three steps in English and Dutch: (title, description, three times (heading, line, line))."""
    for language, (title, text, *steps) in zip(("", "-nl"), texts):
        Picture(title, text, height).steps([(s[0], d(language), s[1:]) for s, d in zip(steps, draws)]).save(name + language)


def seamless(name, t):
    p = Picture(t[0], t[1], 300).two(t[2], t[3], (18, 372, 452, 250))
    for i, letter in enumerate("ABC"):
        x = 38 + i * 116
        p.rect(x, 84, 100, 170, 12, CARD if letter == "B" else BG, MINT if letter == "B" else EDGE, 3 if letter == "B" else 1)
        p.poster(x + 14, 94, 72, 100, "blue").text(x + 50, 222, letter, 22).text(x + 50, 245, t[4][i], 17, SOFT, False)
    p.rect(494, 84, 166, 170, 12, CARD, MINT, 3).poster(541, 94, 72, 100, "blue").text(577, 222, t[5], 22).text(577, 245, t[6], 17, MINT)
    p.save(name)


def accounts(name, t):
    p = Picture(t[0], t[1], 300).two(t[2], t[3], (18, 372, 452, 250))
    p.poster(38, 98, 92, 128, "blue").text(84, 254, t[4], 19, SOFT)
    for i, (who, state) in enumerate(t[5]):
        y = 98 + i * 76
        p.rect(150, y, 222, 62, 12, CARD if i else BG, MINT if i else EDGE, 3 if i else 1).text(166, y + 27, who, 20, anchor="start").text(166, y + 50, state, 17, MINT if i else GOLD, False, "start")
    p.path("M344 187l7 7l13 -15", MINT, 4)
    p.rect(480, 92, 194, 98, 12, CARD, MINT, 3).path("M560 120v42l36 -21z", MINT, 3, MINT).text(577, 222, t[6], 21).text(577, 250, t[7], 19, SOFT, False)
    p.save(name)


def time_machine(name, t):
    p = Picture(t[0], t[1], 300).two(t[2], t[3], (18, 262, 340, 362))
    for i, c in enumerate(("blue", "pink", "gold")): p.poster(34 + i * 80, 108, 68, 96, c)
    p.text(149, 246, t[4], 19, SOFT, False)
    for i, c in enumerate(("blue", "gold", "green", None)):
        x = 356 + i * 85
        if c: p.poster(x, 108, 72, 96, c)
        else: p.rect(x, 108, 72, 96, 9, "none", RED, 2, True)
        if i == 1: p.rect(x - 3, 105, 78, 102, 11, "none", GOLD, 3)
        if i == 2: p.rect(x - 3, 105, 78, 102, 11, "none", MINT, 3)
        if i == 3: p.cross(x + 36, 156, 1.6)
        p.text(x + 36, 246, t[5][i], 18, (SOFT, GOLD, MINT, RED)[i])
    p.save(name)


def people(name, t):
    p = Picture(t[0], t[1], 300)
    p.text(360, 46, t[2], 27, MINT).rect(18, 66, 684, 60, 12, PANEL, EDGE).text(360, 104, t[3], 20, SOFT)
    for i, who in enumerate(t[4]):
        x = 18 + i * 234
        p.path(f"M{x + 108:g} 128v16", MINT, 4).rect(x, 146, 216, 134, 14, CARD, MINT, 2)
        p.add(f'<circle cx="{x + 40:g}" cy="182" r="20" fill="{(GOLD, "#f2b5cf", "#8fd2dd")[i]}"/>').text(x + 72, 190, who, 23, anchor="start")
        for k in range(3): p.poster(x + 18 + k * 62, 214, 40, 54, list(SKY)[(i * 2 + k) % 6])
    p.save(name)


def face(p, x, y, color=GOLD, s=1.0):
    p.add(f'<circle cx="{x:g}" cy="{y:g}" r="{17 * s:g}" fill="{color}"/>')
    return p.path(f"M{x - 28 * s:g} {y + 50 * s:g}q0 -26 {28 * s:g} -26t{28 * s:g} 26z", color, 2, color)


def new_steps():
    def small(p, x, y): p.phone(x - 38, y, 76, 126).poster(x - 26, y + 22, 52, 72, "blue").rect(x - 26, y + 104, 52, 7, 3, PANEL, EDGE).rect(x - 26, y + 104, 24, 7, 3, MINT, "none", 0)
    def ask(yes, no): return lambda p, x, y: p.rect(x - 84, y + 8, 168, 108, 14, "#0a1311", GOLD, 3).poster(x - 72, y + 24, 46, 64, "blue").pill(x - 16, y + 28, 88, yes, MINT, MINT, BG, 17, 32).pill(x - 16, y + 68, 88, no, PANEL, EDGE, size=17, h=32)
    def play(p, x, y): p.rect(x - 84, y + 8, 168, 108, 14, CARD, MINT, 3).path(f"M{x - 14:g} {y + 34:g}v44l38 -22z", MINT, 3, MINT).rect(x - 66, y + 96, 132, 7, 3, PANEL, EDGE).rect(x - 66, y + 96, 60, 7, 3, MINT, "none", 0)
    three("watch", (("From one device to the other", "You send a film from your phone, the tablet asks whether to watch, and the film goes on where you were.", ("Send", "Three dots,", "choose a device"), ("Watch here?", "The tablet asks,", "you decide"), ("Continue", "At the minute", "where you were")),
                    ("Van het ene toestel naar het andere", "Je stuurt een film vanaf je telefoon, de tablet vraagt of je wilt kijken, en de film gaat verder waar je was.", ("Stuur", "Drie puntjes,", "kies een toestel"), ("Hier kijken?", "De tablet vraagt", "het, jij kiest"), ("Verder", "Op de minuut", "waar je was"))),
          (lambda n: small, lambda n: ask("Ja", "Nee") if n else ask("Yes", "No"), lambda n: play))

    def flags(p, x, y): p.pill(x - 78, y + 20, 72, "NL", MINT, MINT, BG, 20, 40).pill(x + 6, y + 20, 72, "EN", CARD, MINT, size=20, h=40).pill(x - 36, y + 72, 72, "FR", PANEL, EDGE, size=20, h=40)
    def found(p, x, y):
        for i in range(3): p.rect(x - 84, y + 8 + i * 38, 168, 30, 8, CARD if i == 0 else BG, MINT if i == 0 else EDGE, 2).rect(x - 72, y + 20 + i * 38, (104, 84, 94)[i], 6, 3, SOFT, "none", 0)
        p.check(x + 62, y + 24)
    def screen(line): return lambda p, x, y: p.rect(x - 84, y + 8, 168, 108, 14, "#0a1311", MINT, 3).poster(x - 72, y + 16, 144, 62, "blue").text(x, y + 104, line, 18)
    three("subtitles", (("Subtitles in your language", "Choose your language, pick one of the subtitles found through the add-on, and it stands under the film.", ("Your language", "Choose once,", "with a flag"), ("One tap", "Found through", "the add-on"), ("Watch", "Also on", "your TV")),
                        ("Ondertitels in jouw taal", "Kies je taal, neem een van de ondertitels die via de add-on zijn gevonden, en hij staat onder de film.", ("Jouw taal", "Eén keer kiezen,", "met een vlag"), ("Eén tik", "Gevonden via", "de add-on"), ("Kijken", "Ook op", "je tv"))),
          (lambda n: flags, lambda n: found, lambda n: screen("Daar ben je weer." if n else "You came back.")))

    def cast(p, x, y): face(p, x - 56, y + 40, "#8fd2dd", .8); face(p, x, y + 34, GOLD, 1.1); face(p, x + 56, y + 40, "#f2b5cf", .8)
    def work(p, x, y):
        for i in range(6): p.poster(x - 72 + (i % 3) * 50, y + 2 + (i // 3) * 64, 42, 58, list(SKY)[i])
    def have(p, x, y):
        for i in range(3): p.poster(x - 80 + i * 56, y + 18, 48, 66, list(SKY)[i], missing=i == 2)
        p.text(x, y + 114, "2 / 3", 24, MINT)
    three("cast", (("From a face to everything you have", "Tap somebody in the cast, see all their films and series, and how many of them your catalog has.", ("Who is that?", "Tap the face", "under the film"), ("All their work", "Films and", "series"), ("What you have", "Counted on", "your device")),
                   ("Van een gezicht naar alles wat je hebt", "Tik op iemand in de cast, zie alle films en series, en hoeveel je catalogus daarvan heeft.", ("Wie is dat?", "Tik op het", "gezicht"), ("Al het werk", "Films en", "series"), ("Wat je hebt", "Geteld op", "je toestel"))),
          (lambda n: cast, lambda n: work, lambda n: have))

    def rows(p, x, y, on=-1):
        for i in range(4): p.rect(x - 78, y + 4 + i * 30, 156, 24, 7, CARD if i == on else BG, MINT if i == on else EDGE, 2).rect(x - 68, y + 13 + i * 30, (70, 96, 58, 84)[i], 6, 3, SOFT, "none", 0)
    def switch(p, x, y): p.rect(x - 52, y + 34, 104, 56, 28, CARD, MINT, 3).add(f'<circle cx="{x + 24:g}" cy="{y + 62:g}" r="20" fill="{MINT}"/>')
    three("settings", (("Settings in three taps", "Open a group, tap the subject, and switch it on or off. What you leave off, does nothing.", ("Open a group", "Seven groups,", "all folded"), ("Tap a subject", "Each has its", "own page"), ("Switch", "Off means off,", "until you say so")),
                       ("Instellingen in drie tikken", "Open een groep, tik op het onderwerp, en zet het aan of uit. Wat je uit laat staan, doet niets.", ("Open een groep", "Zeven groepen,", "ingeklapt"), ("Tik op iets", "Elk heeft een", "eigen pagina"), ("Schakel", "Uit is uit,", "tot jij het zegt"))),
          (lambda n: rows, lambda n: lambda p, x, y: rows(p, x, y, 1), lambda n: switch))

    def tap(p, x, y): p.phone(x - 38, y, 76, 126).rect(x - 26, y + 24, 52, 22, 6, CARD, EDGE).rect(x - 26, y + 54, 52, 22, 6, CARD, EDGE).add(f'<circle cx="{x + 12:g}" cy="{y + 66:g}" r="17" fill="none" stroke="{GOLD}" stroke-width="4"/>')
    def dim(p, x, y): p.phone(x - 38, y, 76, 126, EDGE).rect(x - 26, y + 24, 52, 22, 6, BG, EDGE).rect(x - 28, y + 52, 56, 26, 6, CARD, MINT, 3)
    def story(p, x, y): p.rect(x - 84, y + 10, 168, 104, 14, CARD, MINT, 2).path(f"M{x - 68:g} {y + 36:g}h90", MINT, 7).path(f"M{x - 68:g} {y + 60:g}h132m-132 20h120m-120 20h76", SOFT, 4)
    three("help", (("Tap it and read what it does", "Switch on Explanation in the settings, tap anything on the screen, and a short text tells what it does.", ("Tap anything", "A button, a card,", "a bar"), ("It lights up", "The rest", "goes dim"), ("In plain words", "What it does and", "what is not there")),
                   ("Tik erop en lees wat het doet", "Zet Uitleg aan in de instellingen, tik iets aan op het scherm, en een korte tekst vertelt wat het doet.", ("Tik iets aan", "Een knop, kaart", "of balk"), ("Het licht op", "De rest", "wordt donker"), ("Gewone taal", "Wat het doet", "en wat niet"))),
          (lambda n: tap, lambda n: dim, lambda n: story))

    def half(p, x, y): p.poster(x - 40, y, 80, 108, "blue").rect(x - 40, y + 116, 80, 8, 4, PANEL, EDGE).rect(x - 40, y + 116, 46, 8, 4, MINT, "none", 0)
    def shelf(p, x, y):
        for i in range(3): p.poster(x - 80 + i * 56, y + 14, 48, 66, list(SKY)[i]).rect(x - 80 + i * 56, y + 88, 48, 7, 3, PANEL, EDGE).rect(x - 80 + i * 56, y + 88, (28, 40, 14)[i], 7, 3, MINT, "none", 0)
    three("library", (("Stop, and find it back", "Stop halfway, find the title in your library, and go on at the same place.", ("Stop", "Phone rings,", "film stops"), ("Library", "Everything you", "started or starred"), ("Continue", "At the same", "place")),
                      ("Stoppen en terugvinden", "Stop halverwege, vind de titel terug in je bibliotheek, en ga verder op dezelfde plek.", ("Stop", "Telefoon gaat,", "film stopt"), ("Bibliotheek", "Alles wat je begon", "of een ster gaf"), ("Verder", "Op dezelfde", "plek"))),
          (lambda n: half, lambda n: shelf, lambda n: play))

    def listing(p, x, y):
        for i in range(4): p.text(x - 64, y + 28 + i * 28, str(i + 1), 18, MINT).rect(x - 46, y + 17 + i * 28, (110, 84, 98, 72)[i], 12, 5, CARD, EDGE)
    def compare(p, x, y): p.phone(x - 38, y, 76, 126).check(x, y + 40, 1.3).check(x, y + 72, 1.3).cross(x, y + 100, 1.2)
    three("lists", (("A list, compared with what you have", "Pick a list, your device compares it with your catalog, and you see at once what you can play.", ("Pick a list", "Popular, new,", "out on this day"), ("Compare", "On your own", "device"), ("Ready to play", "And what is", "still missing")),
                    ("Een lijst, vergeleken met wat je hebt", "Kies een lijst, je toestel vergelijkt hem met je catalogus, en je ziet meteen wat je kunt kijken.", ("Kies een lijst", "Populair, nieuw,", "vandaag jarig"), ("Vergelijk", "Op je eigen", "toestel"), ("Kijk maar", "En wat er nog", "ontbreekt"))),
          (lambda n: listing, lambda n: compare, lambda n: have))

    def box(p, x, y): p.phone(x - 38, y, 76, 126).path(f"M{x - 18:g} {y + 74:g}a26 26 0 0 1 36 0m-27 11a12 12 0 0 1 18 0", MINT, 5).add(f'<circle cx="{x:g}" cy="{y + 95:g}" r="4" fill="{MINT}"/>')
    def tele(p, x, y): p.rect(x - 86, y + 6, 172, 98, 8, "#0a1311", MINT, 3).poster(x - 76, y + 15, 152, 80, "blue").path(f"M{x - 28:g} {y + 116:g}h56", MINT, 5)
    def remote(p, x, y): p.phone(x - 38, y, 76, 126).path(f"M{x - 9:g} {y + 38:g}v28l24 -14z", MINT, 3, MINT).rect(x - 24, y + 84, 48, 7, 3, PANEL, EDGE).rect(x - 24, y + 84, 28, 7, 3, MINT, "none", 0)
    three("tv-screen", (("From your phone to the TV", "Choose the TV on your own network, the film plays there, and your phone is the remote.", ("Choose the TV", "On your own", "Wi-Fi"), ("It plays there", "Repacked when", "the TV needs it"), ("Your remote", "Pause, sound", "and subtitles")),
                        ("Van je telefoon naar de tv", "Kies de tv in je eigen netwerk, de film speelt daar, en je telefoon is de afstandsbediening.", ("Kies de tv", "Op je eigen", "wifi"), ("Daar speelt hij", "Omgepakt als", "de tv dat vraagt"), ("Jouw knoppen", "Pauze, geluid,", "ondertitels"))),
          (lambda n: box, lambda n: tele, lambda n: remote))

    def two(p, x, y): p.phone(x - 78, y + 12, 60, 102).phone(x + 18, y + 12, 60, 102).poster(x - 70, y + 36, 44, 60, "blue").both(x - 14, y + 63, 28).rect(x + 26, y + 36, 44, 60, 9, "none", SOFT, 2, True)
    def both(p, x, y): p.phone(x - 78, y + 12, 60, 102).phone(x + 18, y + 12, 60, 102).poster(x - 70, y + 36, 44, 60, "blue").poster(x + 26, y + 36, 44, 60, "blue").check(x, y + 66)
    def press(p, x, y): p.phone(x - 38, y, 76, 126).poster(x - 24, y + 20, 48, 60, "blue").pill(x - 30, y + 90, 60, "Sync", MINT, MINT, BG, 16, 26)
    three("sync", (("Know a film once", "Press synchronize at a film, your paired devices compare what they both have, and both know the film.", ("Press once", "At a film you", "recognised"), ("Compare", "Same provider,", "same film"), ("Both know it", "Without looking", "it up again")),
                   ("Een film één keer herkennen", "Druk op synchroniseren bij een film, je gekoppelde toestellen vergelijken wat ze allebei hebben, en allebei kennen ze de film.", ("Druk één keer", "Bij een film die", "is herkend"), ("Vergelijk", "Zelfde provider,", "zelfde film"), ("Allebei klaar", "Zonder opnieuw", "op te zoeken"))),
          (lambda n: press, lambda n: two, lambda n: both))

    def login(p, x, y): p.rect(x - 84, y + 8, 168, 108, 14, CARD, MINT, 2).rect(x - 70, y + 26, 140, 24, 7, BG, EDGE).rect(x - 60, y + 35, 84, 6, 3, SOFT, "none", 0).rect(x - 70, y + 58, 140, 24, 7, BG, EDGE).text(x - 60, y + 78, "\u2022 \u2022 \u2022 \u2022 \u2022", 16, SOFT, anchor="start").pill(x - 34, y + 88, 68, "OK", MINT, MINT, BG, 15, 24)
    def bring(p, x, y):
        for i in range(3): p.pill(x - 78, y + 8 + i * 38, 156, bring.words[i], CARD if i < 2 else BG, MINT if i < 2 else EDGE, size=17, h=32).check(x + 60, y + 24 + i * 38)
    def fetch(words):
        def draw(p, x, y): bring.words = words; bring(p, x, y)
        return draw
    three("sources", (("From your subscription to a library", "You enter the account or playlist of your provider, StreamCore fetches it, and it becomes a tidy library.", ("Your source", "Account, list", "or stream"), ("Fetch", "You choose", "what to get"), ("Your library", "Sorted, on", "your device")),
                      ("Van je abonnement naar een bibliotheek", "Je vult het account of de afspeellijst van je provider in, StreamCore haalt het op, en het wordt een nette bibliotheek.", ("Je bron", "Account, lijst", "of stream"), ("Ophalen", "Jij kiest", "wat je wilt"), ("Je bibliotheek", "Gesorteerd, op", "je toestel"))),
          (lambda n: login, lambda n: fetch(("Films", "Series", "Tv")) if n else fetch(("Movies", "Series", "TV")), lambda n: work))

    def field(words): return lambda p, x, y: p.rect(x - 84, y + 40, 168, 44, 22, CARD, MINT, 3).add(f'<circle cx="{x - 62:g}" cy="{y + 60:g}" r="8" fill="none" stroke="{MINT}" stroke-width="3"/>').path(f"M{x - 56:g} {y + 66:g}l7 7", MINT, 3).text(x - 42, y + 68, words, 18, anchor="start")
    def names(p, x, y):
        for i in range(3): p.rect(x - 84, y + 8 + i * 38, 168, 30, 8, CARD, EDGE, 2).rect(x - 72, y + 20 + i * 38, (52, 66, 40)[i], 6, 3, MINT, "none", 0).rect(x - 10, y + 20 + i * 38, (60, 44, 70)[i], 6, 3, SOFT, "none", 0)
    three("search", (("Words in any order", "Type two words in any order, StreamCore looks in every title it knows of a film, and shows the film once.", ("Type", "Any order,", "half words too"), ("Compare", "Also the title in", "other languages"), ("Found", "One card, all", "versions")),
                     ("Woorden in elke volgorde", "Typ twee woorden in elke volgorde, StreamCore kijkt in elke titel die het van een film kent, en toont de film één keer.", ("Typ", "Elke volgorde,", "ook halve woorden"), ("Vergelijk", "Ook de titel in", "andere talen"), ("Gevonden", "Eén kaart, alle", "versies"))),
          (lambda n: field("kaap wachter" if n else "cape keeper"), lambda n: names, lambda n: lambda p, x, y: p.poster(x - 40, y + 2, 80, 112, "blue").check(x + 52, y + 24, 1.3)))

    def pick(p, x, y): p.rect(x - 60, y + 14, 120, 40, 12, CARD, MINT, 3).text(x, y + 41, "English", 19).rect(x - 60, y + 66, 120, 40, 12, BG, EDGE, 2).text(x, y + 93, "Nederlands", 19, SOFT)
    def screens(p, x, y): p.phone(x - 78, y + 6, 66, 112).phone(x + 12, y + 6, 66, 112).text(x - 45, y + 70, "EN", 21, MINT).text(x + 45, y + 70, "NL", 21, MINT)
    def own(p, x, y): p.poster(x - 40, y, 80, 92, "blue").text(x, y + 116, "Asfaltkoning", 18)
    three("language", (("Choose the language of the app", "Choose English or Dutch, every screen follows, and the titles of your provider stay as they are.", ("Choose", "At the top of", "the settings"), ("Every screen", "Buttons, texts", "and help"), ("Titles stay", "As your provider", "writes them")),
                       ("Kies de taal van de app", "Kies Engels of Nederlands, elk scherm volgt, en de titels van je provider blijven zoals ze zijn.", ("Kies", "Bovenaan de", "instellingen"), ("Elk scherm", "Knoppen, teksten", "en uitleg"), ("Titels blijven", "Zoals je provider", "ze schrijft"))),
          (lambda n: pick, lambda n: screens, lambda n: own))

    def broken(p, x, y): p.rect(x - 84, y + 8, 168, 108, 14, "#0a1311", RED, 3).cross(x, y + 54, 2).rect(x - 66, y + 96, 132, 7, 3, PANEL, EDGE).rect(x - 66, y + 96, 78, 7, 3, RED, "none", 0)
    def onward(p, x, y): p.rect(x - 84, y + 8, 168, 108, 14, CARD, MINT, 3).path(f"M{x - 14:g} {y + 34:g}v44l38 -22z", MINT, 3, MINT).rect(x - 66, y + 96, 132, 7, 3, PANEL, EDGE).rect(x - 66, y + 96, 78, 7, 3, MINT, "none", 0)
    three("failover", (("Another version takes over", "A stream stops halfway, StreamCore checks the next version of the same film, and goes on at the same minute.", ("It stops", "The stream", "breaks off"), ("Next version", "Same film, it", "checks first"), ("It goes on", "At the same", "minute")),
                       ("Een andere versie neemt het over", "Een stream stopt halverwege, StreamCore controleert de volgende versie van dezelfde film, en gaat op dezelfde minuut verder.", ("Hij stopt", "De stream", "valt weg"), ("Volgende versie", "Zelfde film, eerst", "gecontroleerd"), ("Hij gaat door", "Op dezelfde", "minuut"))),
          (lambda n: broken, lambda n: found, lambda n: onward))

for x, n in (("", 0), ("-nl", 1)):
    seamless("seamless" + x, (("One film, one card", "Three copies of the same film, A, B and C, become one card with three versions. The most visible cover, B, stays in place.", "Before", "Together", ("1080p", "4K", "Dutch"), "One film", "3 versions"),
                              ("Eén film, één kaart", "Drie kopieën van dezelfde film, A, B en C, worden één kaart met drie versies. De best zichtbare hoes, B, blijft op zijn plek.", "Eerst", "Samen", ("1080p", "4K", "Nederlands"), "Eén film", "3 versies"))[n])
    accounts("accounts" + x, (("One provider, two accounts, one film", "One film that two accounts can play. The first is in use, so it starts through the second.", "One provider", "It just plays", "One film", (("Living room", "in use"), ("Bedroom", "free")), "Through Bedroom", "chosen for you"),
                              ("Eén provider, twee accounts, één film", "Eén film die twee accounts kunnen afspelen. De eerste is bezet, dus hij start via de tweede.", "Eén provider", "Hij speelt gewoon", "Eén film", (("Woonkamer", "in gebruik"), ("Slaapkamer", "vrij")), "Via Slaapkamer", "voor je gekozen"))[n])
    time_machine("time-machine" + x, (("Two synchronizations compared", "Left the catalog of yesterday with three films. Right today: one the same, one changed, one new and one gone.", "Yesterday", "Today", "3 films", ("Same", "Changed", "New", "Gone")),
                                      ("Twee synchronisaties vergeleken", "Links de catalogus van gisteren met drie films. Rechts vandaag: één gelijk, één gewijzigd, één nieuw en één verdwenen.", "Gisteren", "Vandaag", "3 films", ("Gelijk", "Gewijzigd", "Nieuw", "Weg")))[n])
    people("profiles" + x, (("One app, everybody their own", "The sources are shared. Each person has their own history, library and preferences.", "One app, everybody their own", "Sources and catalog are shared", ("You", "Kelly", "Sam")),
                            ("Eén app, ieder zijn eigen", "De bronnen zijn gedeeld. Ieder heeft een eigen geschiedenis, bibliotheek en voorkeuren.", "Eén app, ieder zijn eigen", "Bronnen en catalogus zijn gedeeld", ("Jij", "Kelly", "Sam")))[n])
new_steps()
for x, n in (("", 0), ("-nl", 1)):
    order("order" + x, (("Two orders of one film series", "Left the order of release: winter, summer, spring, autumn. Right the order of the story: spring, summer, autumn, winter.", "By release", "By the story", ("Winter", "Summer", "Spring", "Autumn"), "Winter came out first"),
                        ("Twee volgordes van één filmreeks", "Links de volgorde van uitkomen: winter, zomer, lente, herfst. Rechts de volgorde van het verhaal: lente, zomer, herfst, winter.", "Op jaartal", "Op tijdlijn", ("Winter", "Zomer", "Lente", "Herfst"), "Winter kwam als eerste uit"))[n])
    together("together" + x, (("Everyone swipes, one film wins", "Three people like the same film on their own device. That film is the match.", "Everyone swipes", "One film", ("You", "Kelly", "Sam"), "Match"),
                              ("Iedereen swipet, één film wint", "Drie mensen vinden op hun eigen toestel dezelfde film leuk. Die film is de match.", "Iedereen swipet", "Eén film", ("Jij", "Kelly", "Sam"), "Match"))[n])
    series("series" + x, (("Continue where you stopped", "Episodes one and two are seen, three is halfway, four is missing at the provider. The app offers to continue with three.", "One season", "One button", "Episode 4 is missing", "Continue", "Episode 3, halfway"),
                          ("Verder waar je stopte", "Aflevering één en twee zijn gezien, drie is half gezien, vier ontbreekt bij de provider. De app biedt aan om verder te gaan met drie.", "Eén seizoen", "Eén knop", "Aflevering 4 ontbreekt", "Verder kijken", "Aflevering 3, halverwege"))[n])
    tv("tv" + x, (("From channels to what is on", "Left a list of channels. Right the same channels with the current and the next programme; a line marks the present moment.", "Channels", "Now and next", ("News", "Sport", "Movies", "Kids"), (("Headlines", "Weather", 190), ("Live match", "Analysis", 236), ("Red Sand", "Coral", 160), ("Little Giant", "Cosmos", 206))),
                  ("Van zenders naar wat er nu is", "Links een lijst met zenders. Rechts dezelfde zenders met het programma van nu en straks; een lijn geeft het huidige moment aan.", "Zenders", "Nu en straks", ("Nieuws", "Sport", "Film", "Kids"), (("Journaal", "Weer", 190), ("Wedstrijd", "Analyse", 236), ("Rood Zand", "Koraal", 160), ("Kleine Reus", "Kosmos", 206))))[n])
    apps("apps" + x, (("Four apps, one job each", "StreamCore keeps the catalog, playback and choices. Three optional add-ons: the Companion brings knowledge about titles, Mesh connects your own devices, Offline Travel Cinema keeps titles for the road.",
                       ("Your sources and catalog", "Playback and history", "Every decision", "Complete by itself"), (("Companion", ("What a film", "is about", "optional")), ("Mesh", ("Your own", "devices", "optional")), ("Offline", ("Titles for", "the road", "optional"))), "Add-ons never receive stream addresses or passwords."),
                      ("Vier apps, elk één taak", "StreamCore bewaart de catalogus, het afspelen en de keuzes. Drie optionele add-ons: de Companion brengt kennis over titels, Mesh verbindt je eigen apparaten, Offline Travel Cinema bewaart titels voor onderweg.",
                       ("Je bronnen en catalogus", "Afspelen en geschiedenis", "Elke beslissing", "Compleet op zichzelf"), (("Companion", ("Waar een film", "over gaat", "optioneel")), ("Mesh", ("Je eigen", "apparaten", "optioneel")), ("Offline", ("Titels voor", "onderweg", "optioneel"))), "Add-ons krijgen nooit streamadressen of wachtwoorden."))[n])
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
system_map()
proven()
one_answer()
