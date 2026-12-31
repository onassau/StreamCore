#!/usr/bin/env python3
"""The four apps as people will install them, together on one device.

These are the release builds: shrunk by R8, without test code, each with its own certificate. Nothing
is reached from the inside. The script only installs, taps what is on the screen and reads it back,
so it proves what a user can do: start fresh, link every add-on, get metadata, keep a film and play it
without internet, survive a restart, and update from the published versions without losing anything.

The certificates are thrown away afterwards. The real signature is checked where it is made: in the
signing job of every repository.
"""
import argparse
import json
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

CORE, COMPANION, MESH, OFFLINE = "nl.streamcore", "nl.streamcore.metadata.tmdb", "nl.streamcore.mesh", "nl.streamcore.offline"
DEVICE = "emulator-5554"
# A demo film. The part of the actor is only in the data of the Companion, so it proves where the page came from.
FILM, ONLY_FROM_COMPANION = "Asfaltkoning", "Dex Moreau"
# A demo file can last only a minute and a film goes on where it stopped, so the third time playing takes another film.
SECOND_FILM = "Blauwdruk"
results, shots = [], None


def adb(*cmd, check=True, timeout=300):
    p = subprocess.run(["adb", "-s", DEVICE, *cmd], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=timeout)
    text = p.stdout.decode("utf-8", "replace")
    if check and p.returncode:
        raise RuntimeError(f"adb {' '.join(cmd[:4])}: {text[-600:]}")
    return text


def shell(*cmd, **kw):
    return adb("shell", *cmd, **kw)


class Node:
    def __init__(self, n):
        self.text, self.label, self.package = n.get("text", ""), n.get("content-desc", ""), n.get("package", "")
        self.enabled, self.scrolls = n.get("enabled") == "true", n.get("scrollable") == "true"
        self.box = tuple(map(int, re.findall(r"-?\d+", n.get("bounds", "[0,0][0,0]"))))

    @property
    def words(self):
        return self.text or self.label

    def tap(self):
        x1, y1, x2, y2 = self.box
        shell("input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))


def screen():
    """What is on the screen now. A moving picture can make one reading fail; the next one works."""
    for _ in range(8):
        text = shell("uiautomator dump /sdcard/gate.xml >/dev/null 2>&1 && cat /sdcard/gate.xml; rm -f /sdcard/gate.xml", check=False)
        if "<hierarchy" in text:
            try:
                nodes = [Node(n) for n in ET.fromstring(text[text.index("<?xml"):text.rindex(">") + 1]).iter("node")]
            except ET.ParseError:
                continue
            slow = next((n.text for n in nodes if "responding" in n.text), "")
            if not slow:
                return nodes
            # The emulator itself may be slow just after its start. For one of the four apps this is a failure.
            assert not slow.startswith("StreamCore"), slow
            find(nodes, "Wait").tap()
        time.sleep(1)
    focus = re.search(r"mCurrentFocus=(.*)", shell("dumpsys", "window", check=False))
    raise RuntimeError("The screen cannot be read: " + shell("uiautomator", "dump", "/dev/null", check=False).strip()[-300:] +
                       f". Window: {focus[1].strip() if focus else '?'}")


def find(nodes, words, package=None, part=False, enabled=True, last=False):
    """last: the bar at the bottom comes after the page, which may use the same word."""
    for n in reversed(nodes) if last else nodes:
        if (package is None or n.package == package) and (n.enabled or not enabled):
            if any(w == words or part and words in w for w in (n.text, n.label)):
                return n
    return None


def snap(name):
    if shots:
        with open(shots / f"{len(list(shots.glob('*.png'))):02d}-{re.sub(r'[^a-z0-9]+', '-', name.lower())}.png", "wb") as f:
            subprocess.run(["adb", "-s", DEVICE, "exec-out", "screencap", "-p"], stdout=f, timeout=60)


def wait(words, seconds=60, **kw):
    """Several words: whichever comes first."""
    options = [words] if isinstance(words, str) else words
    end = time.time() + seconds
    while True:
        nodes = screen()
        for w in options:
            if n := find(nodes, w, **kw):
                return n
        if time.time() > end:
            snap("not reached " + options[0])
            seen = " | ".join(dict.fromkeys(n.words.replace("\n", " ") for n in nodes if n.words))
            raise AssertionError(f"Not on the screen: {' / '.join(options)}. There is: {seen[:1500]}")
        time.sleep(0.7)


def once_more(words, press, seconds=60, **kw):
    """Only for a version that is already published and cannot change any more: v0.8.1 redraws its list while titles come
    in, and a tap at that moment is lost. A person taps again. What is tested here is the update that follows; the new
    versions get one tap."""
    try:
        return wait(words, 25, **kw)
    except AssertionError:
        if n := find(screen(), press, part=True):
            print(f"The published version did not react to {press}: once more", flush=True)
            n.tap()
    return wait(words, seconds, **kw)


def still(n, words, **kw):
    """A list that is still filling moves; a tap on the old place would press something else."""
    for _ in range(8):
        again = find(screen(), words, **kw)
        if again and again.box == n.box:
            return again
        n = again or n
        time.sleep(0.5)
    raise AssertionError(f"Keeps moving: {words}")


def tap(words, seconds=60, **kw):
    n = still(wait(words, seconds, **kw), words, **kw)
    n.tap()
    time.sleep(0.8)
    return n


def scroll_to(words, part=False, tries=14):
    """Down the page, up and down again: a part that arrives after it was passed stands above. Never opens the page anew."""
    seen = {}
    for turn, (start_y, end_y) in enumerate(((1500, 800), (800, 1500), (1500, 800))):
        before = None
        for _ in range(tries):
            nodes = screen()
            if not any(n.words for n in nodes):
                time.sleep(1)  # Now and then a reading comes before the app has told what is on its page.
                nodes = screen()
            if n := find(nodes, words, part=part):
                if turn:
                    print(f"{words} came later than the first look at the page", flush=True)
                return n
            seen.update(dict.fromkeys(n.words.replace("\n", " ") for n in nodes if n.words))
            now = [(n.words, n.box) for n in nodes]
            if now == before:
                break
            before = now
            shell("input", "swipe", "500", str(start_y), "500", str(end_y), "300")
            time.sleep(0.8)
        time.sleep(3)
    snap("not on the page " + words)
    window = re.search(r"mCurrentFocus=(.*)", shell("dumpsys", "window", check=False))
    raise AssertionError(f"Not on the page: {words}. Window: {window[1].strip() if window else '?'}. Seen: {' | '.join(seen)[:2500]}")


def scenario(name, action):
    started, status, detail = time.time(), "PASS", ""
    try:
        action()
        snap(name)
    except Exception as e:
        status, detail = "FAIL", str(e) or type(e).__name__
    results.append({"scenario": name, "status": status, "seconds": round(time.time() - started, 1), "detail": detail})
    print(f"[{status}] {name} ({results[-1]['seconds']} s) {detail}", flush=True)
    return status == "PASS"


def installed(package):
    text = shell("dumpsys", "package", package)
    return int(re.search(r"versionCode=(\d+)", text)[1])


def start(package=CORE):
    activity = {CORE: ".MainActivity", COMPANION: ".LookupActivity", MESH: ".MeshActivity", OFFLINE: ".MainActivity"}[package]
    try:
        answer = shell("am", "start", "-W", "-n", f"{package}/{activity}", timeout=60)
    except subprocess.TimeoutExpired:
        # Android now and then never answers here, right after an installation. Whether the app opened, the next step sees
        # on the screen itself, and says what is there instead.
        print(f"Android did not say that {package} opened:",
              *[l.strip()[:200] for l in shell("dumpsys", "activity", "activities", check=False).splitlines()
                if "ResumedActivity" in l], sep="\n  ")
        return
    assert "Error" not in answer, answer  # A slow device reports a timeout, while the app does open.


def reopen():
    """StreamCore from its first screen, wherever it was: an app that is open would only come back to the same page."""
    shell("am", "force-stop", CORE)
    start()


def welcome(addons, published=False):
    """The first start of StreamCore: language, demo catalogue, and every add-on that is installed."""
    start()
    tap("Nederlands"); tap("Verder"); tap("Laat me de app zien")
    tap("Rondleiding sluiten", 120)
    tap("Alles automatisch")
    tap("Vertrouwen en koppelen")
    allow(addons, published)
    tap("Naar StreamCore")


def allow(addons, published=False):
    """Every add-on asks for permission on its own screen, one after the other."""
    asked, end = [], time.time() + 60 * len(addons)
    while len(asked) < len(addons):
        n = once_more("Toestaan en terug", "Vertrouwen en koppelen") if published else wait("Toestaan en terug", max(1, end - time.time()))
        assert n.package in addons, f"{n.package} asked for permission"
        if n.package not in asked:
            asked.append(n.package)
        n.tap(); time.sleep(1.5)
    assert sorted(asked) == sorted(addons), asked


def choose_film(film=FILM):
    """From the first screen of StreamCore to a tap on a demo film."""
    reopen()
    tap("Films", 90, last=True)
    still(scroll_to(film, part=True), film, part=True).tap()


def open_film(published=False):
    choose_film()
    if published:
        once_more("Beschikbare streams", FILM, part=True)
        return
    # StreamCore gives the Companion 1.2 seconds to answer a tap and otherwise plays the film (docs/technical/
    # smart-playback.md). On this slow emulator a Companion that still has to start can miss that. Only when the film did
    # start is there a second tap, with the Companion running; a tap that does nothing still fails.
    if played_at_once():
        print("The film played at once: the Companion did not answer within 1.2 seconds. Once more", flush=True)
        choose_film()
    wait("Beschikbare streams", part=True)


def played_at_once(seconds=20):
    """After a tap on a film: the player, or the question that comes before it, instead of the page of the film."""
    end = time.time() + seconds
    while time.time() < end:
        nodes = screen()
        if find(nodes, "Beschikbare streams", part=True):
            return False
        if find(nodes, "Video voor de demo") or any(re.fullmatch(r"[\d:]+ / [\d:]+", n.text) for n in nodes):
            return True
        time.sleep(0.7)
    return False


def play_button(nodes):
    return next((n for w in ("Slim verder kijken", "Verder kijken", "Slim afspelen", "Afspelen") if (n := find(nodes, w))), None)


def place_kept(streams=False):
    """The place in the film is still known. streams: say which stream has it, also when the button knows it.

    The page opens before the place has been read. StreamCore keeps the place with the stream that played, and Smart
    selection may recommend another one after a stream that stuttered, as it does on a slow emulator. The button then
    says nothing about it, so look at the streams themselves too."""
    known = lambda: any("verder kijken" in w.lower() for n in screen() for w in (n.text, n.label))
    end = time.time() + 15
    while time.time() < end:
        if known():
            print("The button goes on at the place", flush=True)
            if not streams:
                return
            break
        time.sleep(1)
    snap("place on the page")
    still(scroll_to("Streams uitklappen"), "Streams uitklappen").tap()
    time.sleep(1)
    seen, before = {}, None
    for _ in range(16):
        nodes = screen()
        seen.update(dict.fromkeys(n.words.replace("\n", " ") for n in nodes if n.words))
        # The button at the top may say it too; the streams come below their own heading.
        top = find(nodes, "Beschikbare streams", part=True)
        if any("verder kijken" in w.lower() and (not top or n.box[1] > top.box[1]) for n in nodes for w in (n.text, n.label)):
            print("A stream on the page has the place: " + " | ".join(seen)[:1500], flush=True)
            return
        now = [(n.words, n.box) for n in nodes]
        if now == before:
            break
        before = now
        # Slow, so that the page stops with the finger: after a quick swipe it runs on and a stream passes by unseen.
        shell("input", "swipe", "500", "1500", "500", "1000", "1200")
        time.sleep(0.5)
    snap("place not with a stream")
    raise AssertionError("The place in the film is gone: " + " | ".join(seen)[:2500])


def place():
    """The place in the film and its length, from the controls of the player."""
    for _ in range(12):
        nodes = screen()
        for n in nodes:
            if m := re.fullmatch(r"([\d:]+) / ([\d:]+)", n.text):
                return tuple(sum(int(part) * 60 ** i for i, part in enumerate(reversed(t.split(":")))) for t in m.groups())
        assert not find(nodes, "Afspelen onderbroken"), "The player stopped: " + " | ".join(n.words for n in nodes if n.words)
        shell("input", "tap", "540", "400")
        time.sleep(0.5)
    raise AssertionError("No player: " + " | ".join(n.words for n in screen() if n.words)[:800])


def watch(seconds_long=12):
    def press():
        n = play_button(screen())
        assert n, "Nothing to play"
        n.tap()
    press()
    if not demo_video():
        open_film(); press()
    second = playing(seconds_long)
    wait("Beschikbare streams", part=True)
    return second


def demo_video(tries=5):
    """Fetches the video of the demo when StreamCore asks for it, the way a person does. False: start the film again.

    GitHub refuses a shared address now and then. That says nothing about the four apps, so the same files then come
    from the checkout; StreamCore checks their size when it starts."""
    end, taps = time.time() + 5, 0
    while time.time() < end or find(screen(), "Video voor de demo"):
        nodes = screen()
        if not find(nodes, "Video voor de demo"):
            time.sleep(0.5)
            continue
        if button := find(nodes, "Ophalen en afspelen"):
            if taps == tries:
                break
            taps += 1
            button.tap()
            time.sleep(5 * taps)
        time.sleep(1)
        end = time.time() + 1
    else:
        return True
    print("GitHub does not hand out the demo video now; it comes from the checkout", flush=True)
    folder = "/data/data/nl.streamcore/no_backup/demo-video"
    shell("am", "force-stop", CORE)
    adb("push", str(Path(__file__).parents[2] / "Demo-data/video"), "/data/local/tmp/demo")
    shell(f"su 0 sh -c 'mkdir -p {folder} && cp /data/local/tmp/demo/bbb-*.m* /data/local/tmp/demo/bbb-live.ts {folder}/ && "
          f"chown -R $(stat -c %u:%g /data/data/nl.streamcore/no_backup) {folder} && restorecon -R {folder}'")
    return False


def playing(seconds_long=12):
    """The film runs. Ends with a step back."""
    end = time.time() + 30
    while time.time() < end and any(find(screen(), w) for w in ("Metadata-opties", "Bibliotheek")):
        time.sleep(1)  # A tap for the controls would press something on the page that is still there.
    first, length = place()
    time.sleep(seconds_long)
    second, _ = place()
    # A busy emulator holds the picture up for a while, or takes two taps for the controls as one double tap, which
    # steps back. A film that runs moves on again after that.
    end = time.time() + 45
    while second <= first:
        assert time.time() < end, f"The film stands still at {second} of {length} s: " + " | ".join(n.words for n in screen() if n.words)[:400]
        first = second
        time.sleep(4)
        second, _ = place()
    snap("player")
    shell("input", "keyevent", "KEYCODE_BACK")
    return second


def linked(*roles):
    """What StreamCore itself says about its add-ons, on the page of the film."""
    open_film()
    if "metadata" in roles:
        scroll_to(ONLY_FROM_COMPANION, part=True, tries=20)
    if "devices" in roles:
        # Mesh answered: it knows this StreamCore and has no other device yet.
        # The line stands just below the streams and appears once Mesh has answered, so the page only moves in small steps.
        open_film()
        for _ in range(5):
            try:
                wait("Synchroniseren met apparaten", 12)
                break
            except AssertionError:
                shell("input", "swipe", "500", "1200", "500", "850", "400")
        wait("Synchroniseren met apparaten", 5)
        wait("Geen geschikt gekoppeld apparaat")


def restart():
    for package in (CORE, COMPANION, MESH, OFFLINE):
        shell("am", "force-stop", package)


def version_names(apps):
    return ", ".join(f"{a['repository']} {a['version']} ({a['build']})" for a in apps.values())


def uses_wifi(dump):
    """Whether Android really sends traffic over Wi-Fi: connected alone is not enough."""
    default = re.search(r"Active default network: (\d+)", dump)
    return bool(default) and any(
        "network{%s}" % default.group(1) in l and "WIFI CONNECTED" in l and re.search(r"[&:] ?IS_VALIDATED", l)
        for l in dump.splitlines() if "NetworkAgentInfo{" in l)


def on_wifi(tries=4):
    """Now and then the Wi-Fi of a fresh emulator does not get its check of the internet through. Android then stays on
    mobile data, and Offline Travel Cinema rightly waits for Wi-Fi. So see to it that the device is on Wi-Fi first."""
    for n in range(tries):
        if n:
            print("Wi-Fi is on, but Android does not use it: once more")
            shell("svc", "wifi", "disable"); time.sleep(3); shell("svc", "wifi", "enable")
        end = time.time() + 30
        while time.time() < end:
            if uses_wifi(shell("dumpsys", "connectivity")):
                return
            time.sleep(2)
    raise AssertionError("The device has no working Wi-Fi")


def main(note=""):
    global shots
    p = argparse.ArgumentParser()
    p.add_argument("--set", type=Path, required=True, help="answer of resolve.py")
    p.add_argument("--apks", type=Path, required=True, help="<app>.apk and, from the last release, <app>-published.apk")
    p.add_argument("--out", type=Path, required=True)
    o = p.parse_args()
    apps = json.loads(o.set.read_text())["apps"]
    package = {app: a["package"] for app, a in apps.items()}
    shots = o.out / "screens"
    shots.mkdir(parents=True, exist_ok=True)
    apk = {app: o.apks / f"{app}.apk" for app in apps}
    old = {app: f if (f := o.apks / f"{app}-published.apk").exists() else apk[app] for app, a in apps.items() if a["published"]}
    shell("settings", "put", "global", "stay_on_while_plugged_in", "7")

    def install(files):
        for app, file in files.items():
            adb("install", "-r", "-g", str(file))

    def remove():
        for name in package.values():
            adb("uninstall", name, check=False)

    def fresh():
        remove(); install(apk)
        for app, a in apps.items():
            assert installed(a["package"]) == a["build"], app
        welcome([COMPANION, MESH, OFFLINE])

    def keep_offline():
        on_wifi()
        open_film()
        watch()
        tap("Afspeelopties"); tap("Offline klaarzetten")
        try:
            wait("Staat offline klaar", 180, part=True)
        except Exception:
            # "Waiting for Wi-Fi" can be the network of the device, or a transfer that does not go on: only this tells which.
            network = [l.strip()[:300] for l in shell("dumpsys", "connectivity", check=False).splitlines()
                       if "Active default network" in l or "NetworkAgentInfo" in l]
            print("Network when keeping stopped:", *network, sep="\n  ")
            jobs = shell("dumpsys", "jobscheduler", OFFLINE, check=False).splitlines()
            print("Tasks:", *[l.strip()[:200] for l in jobs if "constraints" in l or "Ready" in l or "Backoff" in l], sep="\n  ")
            print("Service:", OFFLINE in shell("dumpsys", "activity", "services", OFFLINE, check=False) and "running" or "none")
            raise

    def without_internet():
        """The demo plays from the device itself, so its video goes first: only the sealed copy is left."""
        restart()
        shell("cmd", "connectivity", "airplane-mode", "enable")
        try:
            shell("su 0 rm -rf /data/data/nl.streamcore/no_backup/demo-video")
            open_film()
            wait("Staat offline klaar", 60, part=True)
            place_kept()
            watch()
        finally:
            shell("cmd", "connectivity", "airplane-mode", "disable")

    def reboot():
        adb("reboot")
        adb("wait-for-device", timeout=600)
        end = time.time() + 600
        while shell("getprop", "sys.boot_completed", check=False).strip() != "1":
            assert time.time() < end, "The device did not start"
            time.sleep(3)
        shell("input", "keyevent", "82")

    def after_restart():
        reboot()
        linked("metadata", "devices")
        open_film(); wait("Staat offline klaar", 60, part=True)

    def without_addons():
        for name in (COMPANION, MESH, OFFLINE):
            adb("uninstall", name)
        # Without a Companion there is nothing more to tell about a film, so a tap plays it at once.
        choose_film(SECOND_FILM)
        if not demo_video():
            choose_film(SECOND_FILM)
        playing()
        wait("Films", last=True)

    def published():
        # The apps before this played films for ten minutes and went away while one was on. Twice the emulator drew nothing
        # any more after that. An update starts on a device that works.
        remove(); reboot(); install(old)
        welcome([package[app] for app in old if app != "core"], published=True)
        open_film(published=True); watch()
        # Without this a place that the published version never kept would look like one that the update lost.
        place_kept(streams=True)

    def update():
        install({app: apk[app] for app in old})
        for app in old:
            assert installed(package[app]) == apps[app]["build"], app
        linked(*[role for app, role in (("companion", "metadata"), ("mesh", "devices")) if app in old])
        open_film()
        place_kept(streams=True)

    def late_addon():
        """An add-on that comes later introduces itself; the others stay as they are."""
        new = [app for app in apps if app not in old]
        install({app: apk[app] for app in new})
        reopen(); tap("Bronnen", last=True); tap("Vertrouwen en koppelen")
        allow([package[app] for app in new])
        linked("metadata", "devices")

    if scenario("Fresh start: all add-ons linked from the welcome of StreamCore", fresh):
        scenario("The page of a film has what the Companion knows, and Mesh answers", lambda: linked("metadata", "devices"))
        if scenario("A film is kept by Offline Travel Cinema", keep_offline):
            scenario("Without internet and without the original it plays on from the same place", without_internet)
            scenario("After a restart of the device every link and the kept film are still there", after_restart)
        scenario("StreamCore goes on when all add-ons are removed", without_addons)
    if len(old) < 2 or "core" not in old:
        results.append({"scenario": "Update from the published versions", "status": "FAIL", "seconds": 0, "detail": "No published version was found"})
    elif scenario("The published versions work together", published):
        scenario("Update to the new versions: nothing to set up again, the place in the film is kept", update)
        if len(old) < len(apps):
            scenario("A new add-on links afterwards", late_addon)

    failed = [r for r in results if r["status"] != "PASS"]
    (o.out / "result.json").write_text(json.dumps({"apps": apps, "results": results, "compatible": not failed}, indent=2))
    lines = ["## Release builds together", "", version_names(apps), "", *([note, ""] if note else []), "Optimized release builds on one Android 14 device, demo data, throwaway certificates.", "",
             "| Scenario | Result | Seconds |", "|---|---|---|"] + [f"| {r['scenario']} | {r['status']} | {r['seconds']} |" for r in results]
    (o.out / "summary.md").write_text("\n".join(lines) + "\n")
    if failed:
        try:
            crashes = adb("logcat", "-d", "-v", "time", "AndroidRuntime:E", "*:S", check=False, timeout=60)
        except subprocess.TimeoutExpired:
            crashes = "The device no longer answers"
        (o.out / "crashes.txt").write_text(crashes[-200000:])
        print(crashes[-6000:])
    return 1 if failed else 0


if __name__ == "__main__":
    code = main()
    tools = Path(__file__).resolve().parent.parent / "e2e"
    # Once, and only when the emulator itself broke down.
    if code and subprocess.run([tools / "device_gone.sh", "5554"]).returncode == 0:
        subprocess.run([tools / "device_report.sh"])
        subprocess.run([tools / "start_emulators.sh", "5554"], check=True)
        results.clear()
        code = main("The emulator stopped by itself in the first round; these are the results on a new one.")
    raise SystemExit(code)
