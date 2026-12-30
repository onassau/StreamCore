#!/usr/bin/env python3
"""Two isolated Android devices, real Core and Mesh APKs, real cross-app IPC.

Device A holds a confirmed synthetic movie bundle, device B only the same catalog items. The
single replaced part is reachability: emulators cannot see each other's multicast, so a debug-only
Mesh adapter connects through adb-forwarded loopback ports. Pairing, trust, mutual TLS, scope,
signatures, host grants, Core policy and storage are production code. This proves no Wi-Fi
discovery and no Bluetooth behaviour. Every app has its own certificate, like the released apps.
"""
import argparse, hashlib, json, os, re, shlex, subprocess, sys, threading, time
from concurrent.futures import ThreadPoolExecutor
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

CORE = "nl.streamcore.uat"
OFFLINE = "nl.streamcore.offline"  # From the APK as well
MESH = "nl.streamcore.mesh"  # Read from the APK in main(): newer test builds end in .uat
RUNNER = "androidx.test.runner.AndroidJUnitRunner"
A, B = "emulator-5554", "emulator-5556"
LISTEN = 47110  # On the emulators.
# On the host every port is handed out: a fixed one can belong to a connection of the runner ("Address already in use").
HOST = {}
results = []
shot = "setup"

def failure(text):
    """The exception itself is at the start of the trace; the end alone does not name it."""
    at = text.find("INSTRUMENTATION_STATUS: stack=")
    head = text[at:at + 2500] if at >= 0 else text[:2500]
    return head + "\n...\n" + text[-1500:]


def sh(*cmd, timeout=300, check=True):
    p = subprocess.run(cmd, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=timeout)
    if check and p.returncode:
        raise RuntimeError(f"{' '.join(cmd[:5])} failed: {p.stdout[-800:]}")
    return p.stdout

def adb(device, *cmd, **kw):
    return sh("adb", "-s", device, *cmd, **kw)

def instrument(device, package, test, step, **args):
    extra = [x for k, v in {"e2eStep": step, "class": test, "shot": shot, **args}.items() for x in ("-e", k, shlex.quote(str(v)))]
    out = adb(device, "shell", "am", "instrument", "-w", "-r", *extra, f"{package}.test/{RUNNER}", timeout=400)
    # An assumption failure (-4) means the step did not run and must never count as a pass.
    if not re.search(r"^OK \(1 test\)", out, re.M) or "INSTRUMENTATION_STATUS_CODE: -4" in out or "INSTRUMENTATION_STATUS_CODE: -3" in out:
        safe = re.sub(r"e2eInvitation=\S+", "e2eInvitation=<redacted>", out)
        raise RuntimeError(f"{package}#{step} failed:\n{failure(safe)}")
    return out

def core(device, step, **args):
    return instrument(device, CORE, f"nl.streamcore.KnowledgeE2eTest#{step}", step, **args)

def mesh(device, step, **args):
    out = instrument(device, MESH, f"nl.streamcore.mesh.MeshE2eFixture#{step}", step, **args)
    found = re.search(r"e2eInvitation=(\S+)", out)
    return found.group(1) if found else None

def start_mesh(device):
    """Instrumentation stops the package afterwards; the user-enabled availability starts here."""
    adb(device, "shell", "am", "start", "-W", "-n", f"{MESH}/nl.streamcore.mesh.MeshActivity")
    time.sleep(3)
    adb(device, "shell", "input", "keyevent", "KEYCODE_HOME")

def scenario(name, numbers, action):
    global shot
    shot = "-".join(name.lower().split()[:5])
    started = time.time()
    try:
        action(); status, detail = "PASS", ""
    except Exception as e:
        status, detail = "FAIL", str(e)
    results.append({"scenario": name, "spec": numbers, "status": status, "seconds": round(time.time() - started, 1), "detail": detail})
    print(f"[{status}] {name} ({results[-1]['seconds']} s) {detail}", flush=True)
    return status == "PASS"

def addon_state(device, threads=False):
    """While a delivery stays away: did the add-on reach the other device, and what does it hold? States, times and stacks only."""
    def root(command): return adb(device, "shell", "su 0 sh -c " + shlex.quote(command), check=False).strip()
    data = f"/data/data/{MESH}"
    text = f"{device} now {root('date +%s')} contact " + " ".join(re.findall(r'name="at[^"]*" value="(\d+)"', root(f"cat {data}/shared_prefs/mesh_contacts_v1.xml"))) + "\n"
    text += root(f"for f in {data}/databases/*; do case $f in *-journal|*-wal|*-shm) ;; *) sqlite3 $f 'select substr(ref,1,4),state,attempts,next_at,updated_at from outbound' 2>/dev/null;; esac; done") + "\n"
    if threads:
        root(f"rm -f /data/anr/*; kill -3 $(pidof {MESH})"); time.sleep(5)
        stacks = root("cat /data/anr/*").split("\n\n")
        text += "\n".join("\n".join([x.splitlines()[0][:80]] + [l.strip()[:150] for l in x.splitlines() if l.strip().startswith(("at ", "- "))][:14]) for x in stacks if "nl.streamcore" in x and x.startswith('"'))
    return text

def serve_films():
    """A provider with one film of 6 MB, for the add-on that keeps films. The emulator reaches it at its alias for this computer."""
    film = b"".join(hashlib.sha256(i.to_bytes(4, "big")).digest() for i in range(6 * 2 ** 20 // 32))

    class Films(BaseHTTPRequestHandler):
        protocol_version = "HTTP/1.1"
        def do_GET(self):
            asked = re.fullmatch(r"bytes=(\d+)-", self.headers.get("Range", ""))
            at = int(asked[1]) if asked else 0
            self.send_response(206 if asked else 200)
            self.send_header("Content-Type", "video/mp4")
            self.send_header("Content-Length", str(len(film) - at))
            if asked: self.send_header("Content-Range", f"bytes {at}-{len(film) - 1}/{len(film)}")
            self.end_headers()
            try: self.wfile.write(film[at:])
            except OSError: pass
        def log_message(self, *_): pass
    server = ThreadingHTTPServer(("127.0.0.1", 0), Films)
    threading.Thread(target=server.serve_forever, daemon=True).start()
    return "http://" + ".".join(("10", "0", "2", "2")) + f":{server.server_port}", hashlib.sha256(film).hexdigest()

def seed(device, provider="provider-a", **extra):
    core(device, "seed", provider=provider, trust=MESH, **extra)

def main():
    p = argparse.ArgumentParser()
    for n in ("core-apk", "core-test-apk", "mesh-apk", "mesh-test-apk", "stranger-core-apk", "stranger-mesh-apk", "companion-apk", "offline-apk", "core-commit", "mesh-commit", "companion-commit", "offline-commit", "out"):
        p.add_argument("--" + n, required=True)
    o = p.parse_args()
    global MESH, OFFLINE
    MESH, OFFLINE, companion = (sh(f"{os.environ['ANDROID_HOME']}/build-tools/35.0.0/aapt2", "dump", "packagename", apk).strip() for apk in (o.mesh_apk, o.offline_apk, o.companion_apk))
    assert MESH in ("nl.streamcore.mesh", "nl.streamcore.mesh.uat"), MESH
    out = Path(o.out); out.mkdir(parents=True, exist_ok=True)

    def version(package):
        text = adb(A, "shell", "dumpsys", "package", package)
        return re.search(r"versionName=(\S+)", text).group(1) + " (" + re.search(r"versionCode=(\d+)", text).group(1) + ")"

    def signer(apk):
        text = sh(f"{os.environ['ANDROID_HOME']}/build-tools/35.0.0/apksigner", "verify", "--print-certs", apk)
        return re.search(r"certificate SHA-256 digest: ([0-9a-f]{64})", text).group(1)

    def replace_with_stranger(device, package, apk):
        """Android itself refuses the update; only removing the real app makes room for the counterfeit one."""
        refused = adb(device, "install", "-r", "-t", "-g", apk, check=False)
        assert "INSTALL_FAILED_UPDATE_INCOMPATIBLE" in refused, refused[-500:]
        adb(device, "uninstall", package); adb(device, "install", "-t", "-g", apk)

    def install():
        apps = {n: signer(a) for n, a in (("core", o.core_apk), ("mesh", o.mesh_apk), ("companion", o.companion_apk), ("offline", o.offline_apk), ("stranger", o.stranger_core_apk))}
        assert len(set(apps.values())) == 5 and signer(o.stranger_mesh_apk) == apps["stranger"], apps
        for d in (A, B):
            for apk in (o.core_apk, o.core_test_apk, o.mesh_apk, o.mesh_test_apk):
                adb(d, "install", "-r", "-t", "-g", apk)
        # Only the sender has the metadata companion: both combinations exist in one exchange.
        adb(A, "install", "-r", "-t", "-g", o.companion_apk)
        assert companion not in adb(B, "shell", "pm", "list", "packages")
        # Only the receiver keeps films.
        adb(B, "install", "-r", "-t", "-g", o.offline_apk)
        for d in (A, B): HOST[d] = int(adb(d, "forward", "tcp:0", f"tcp:{LISTEN}").strip())

    def pair():
        invite_a = mesh(A, "prepare", listen=LISTEN, remote=HOST[B])
        mesh(B, "prepare", listen=LISTEN, remote=HOST[A])
        invite_b = mesh(B, "accept", invitation=invite_a, join="true", label="Telefoon")
        mesh(A, "accept", invitation=invite_b, join="false", label="Tablet Kelly")
        seed(A, manual="id-1"); seed(B, profile="Kelly")
        start_mesh(B)

    ready = scenario("Install real APKs on two isolated devices", [], install) and \
        scenario("One-time pairing and host authorization", [5], pair)
    if ready:
        def contract():
            """The add-on answers, and gives nothing to a StreamCore that the owner did not allow."""
            instrument(A, CORE, "nl.streamcore.MetadataHeadlessTest#independentlyInstalledExtensionRejectsUnpairedHostAndWrongPin", "contract", requireCompanion="true")
        scenario("The metadata companion gives nothing before it is allowed", [], contract)
        scenario("One action in the Core bundle menu applies knowledge on the other device", [3, 4, 5, 8, 9, 11, 14, 15, 25, 27],
            lambda: (core(A, "sync", expect="APPLIED", label="Tablet Kelly"), core(B, "verify", expect="id-1")))
        scenario("Repeating the action processes nothing again", [17],
            lambda: (core(A, "sync", expect="SAME"), core(B, "verify", expect="id-1")))
        def offline():
            seed(B); adb(B, "shell", "am", "force-stop", MESH)
            core(A, "sync", expect="WAITING"); core(B, "verify", expect="none")
            adb(A, "shell", "am", "force-stop", CORE); adb(A, "shell", "am", "force-stop", MESH)
            start_mesh(B); core(A, "await", expect="APPLIED"); core(B, "verify", expect="id-1")
        scenario("Offline device receives after both apps restarted, without a new action", [20, 21, 22, 26], offline)
        def unavailable():
            seed(B); start_mesh(B); adb(B, "shell", "pm", "disable-user", "--user", "0", CORE)
            try: core(A, "sync", expect="WAITING")
            finally: adb(B, "shell", "pm", "enable", CORE)
            core(B, "verify", expect="none"); core(A, "await", expect="APPLIED"); core(B, "verify", expect="id-1")
        scenario("Reachable device without a committing Core is never shown as success", [23], unavailable)
        def protect():
            seed(B, manual="own-choice"); start_mesh(B)
            core(A, "sync", expect="CONFLICT"); core(B, "verify", expect="own-choice", origin="MANUAL")
        scenario("Local confirmation on the receiver is protected", [13], protect)
        def plain():
            seed(A, manual="id-7", origin="AUTO_TITLE", year="none"); seed(B, manual="wrong", origin="AUTO_TITLE", year="none"); start_mesh(B)
            core(A, "sync", expect="APPLIED", year="none"); core(B, "verify", expect="id-7", origin="PEER_RELATED", year="none")
        scenario("Automatic match of a film without a year replaces an automatic match", [3, 4, 8], plain)
        def automatic():
            seed(A, manual="id-8", origin="AUTO_TITLE", year="none"); seed(B, year="none"); start_mesh(B)
            core(A, "automatic", year="none"); core(B, "verify", expect="id-8", origin="PEER_RELATED", year="none", content="none")
            seed(A, manual="id-1")
        scenario("Automatic mode delivers without pressing anything", [3, 4], automatic)
        def provider():
            seed(B, provider="provider-b"); start_mesh(B)
            core(A, "sync", expect="NO_MATCH"); core(B, "verify", expect="none")
        scenario("Another provider domain receives nothing", [6], provider)
        def live():
            seed(A); seed(B); start_mesh(A); start_mesh(B)
            # Both apps are on screen at the same time. Device B lacks two of the six extra titles.
            with ThreadPoolExecutor(2) as pool:
                guest = pool.submit(core, B, "liveGuest", titles=4); host = pool.submit(core, A, "liveHost", titles=6)
                problems = [f"{name}: {e}" for name, f in (("host", host), ("guest", guest)) if (e := f.exception())]
            if problems: raise RuntimeError("\n".join(problems))
        scenario("Two devices swipe one pile of common titles live and see the same matches", [], live)
        def together(on_tablet, on_phone, seeds={}, **args):
            """Both apps are on screen; a slow delivery also shows what the add-on did in the meantime."""
            seed(A); seed(B, **seeds); start_mesh(A); start_mesh(B)
            with ThreadPoolExecutor(2) as pool:
                tablet = pool.submit(core, B, on_tablet, **seeds, **args); phone = pool.submit(core, A, on_phone)
                seen = []; started = time.time(); looks = 0
                while not (phone.done() and tablet.done()):
                    time.sleep(1)
                    if time.time() - started > 45 + 15 * looks and looks < 13:
                        seen += [f"{int(time.time() - started)}s " + addon_state(d, threads=looks in (0, 3, 6)) for d in (A, B)]; looks += 1
                problems = [f"{name}: {e}" for name, f in (("phone", phone), ("tablet", tablet)) if (e := f.exception())]
            if seen: print("\n".join(["Slow delivery:"] + seen), flush=True)
            if problems: raise RuntimeError("\n".join(problems))
        def away():
            together("awayTablet", "awayPhone")
        scenario("Titles chosen on the phone are made ready by the other device, which reports back", [], away)
        def away_real():
            films, sha = serve_films()
            core(B, "linkOffline", trust=OFFLINE)
            together("awayTabletReal", "awayPhone", {"films": films}, sha256=sha)
        scenario("The same with the real add-on: it keeps the film and one episode, sealed and complete", [], away_real)
        def watch_on():
            together("watchTablet", "watchPhone")
        scenario("A film sent to the other device is accepted there and tells how far it came", [], watch_on)
        def share():
            together("shareTablet", "sharePhone")
        scenario("Changes to a film series reach the other device, which asks before it uses them", [], share)
        def busy():
            seed(A); seed(B); start_mesh(A); start_mesh(B)
            with ThreadPoolExecutor(2) as pool:
                tablet = pool.submit(core, B, "busyTablet"); phone = pool.submit(core, A, "busyPhone")
                problems = [f"{name}: {e}" for name, f in (("phone", phone), ("tablet", tablet)) if (e := f.exception())]
            if problems: raise RuntimeError("\n".join(problems))
            print("Timing: " + re.search(r"e2eTiming=(.+)", phone.result()).group(1), flush=True)
        scenario("A film sent during a large synchronization does not wait for it", [], busy)
        def revoked():
            seed(A, manual="id-1"); seed(B); mesh(B, "revoke"); start_mesh(B)
            core(A, "sync", expect="WAITING"); time.sleep(20); core(B, "verify", expect="none")
        scenario("Revoked trust blocks delivery", [24], revoked)
        def stranger_core():
            replace_with_stranger(B, CORE, o.stranger_core_apk); mesh(B, "strangerCore")
            adb(B, "uninstall", CORE); adb(B, "install", "-r", "-t", "-g", o.core_apk)
        scenario("Mesh refuses a StreamCore with another certificate", [], stranger_core)
        def stranger_mesh():
            seed(B); replace_with_stranger(B, MESH, o.stranger_mesh_apk); core(B, "strangerMesh", trust=MESH)
        scenario("Core refuses a Mesh with another certificate", [], stranger_mesh)
        def companion_only():
            adb(A, "uninstall", MESH); core(A, "standalone")
        scenario("Core works with only the metadata companion", [2], companion_only)
        def alone():
            adb(A, "uninstall", companion); core(A, "standalone")
        scenario("Core works without any add-on", [1], alone)

    failed = [r for r in results if r["status"] != "PASS"]
    report = {"core_commit": o.core_commit, "mesh_commit": o.mesh_commit, "companion_commit": o.companion_commit, "offline_commit": o.offline_commit, "ipc": {"core_host": 1, "capability": 1, "session": "SCB1/2", "live": "SCL1/1"},
        "core_version": version(CORE), "devices": [adb(d, "shell", "getprop", "ro.build.fingerprint").strip() for d in (A, B)],
        "transport": "debug loopback adapter; Wi-Fi discovery and Bluetooth not exercised", "fixtures": "synthetic", "results": results,
        "compatible": not failed}
    report["mesh_version"] = re.search(r"versionName=(\S+)", adb(B, "shell", "dumpsys", "package", MESH)).group(1)
    (out / "result.json").write_text(json.dumps(report, indent=2))
    lines = ["## Core and Mesh end-to-end", "", f"Core `{report['core_version']}` at `{o.core_commit}`  ",
        f"Mesh `{report['mesh_version']}` at `{o.mesh_commit}`  ",
        f"Companion at `{o.companion_commit}`, Offline Travel Cinema at `{o.offline_commit}`  ", f"Transport: {report['transport']}", "", "| Scenario | Spec | Result |", "|---|---|---|"]
    lines += [f"| {r['scenario']} | {', '.join(map(str, r['spec']))} | {r['status']} |" for r in results]
    (out / "summary.md").write_text("\n".join(lines) + "\n")
    print("\n".join(lines), flush=True)
    for d in (A, B):
        adb(d, "pull", f"/sdcard/Android/data/{CORE}/files", str(out / f"screens-{d}"), check=False)
    if failed:
        for d in (A, B):
            log = adb(d, "logcat", "-d", "-v", "time", "AndroidRuntime:E", "ActivityManager:W", "*:S", check=False)
            (out / f"logcat-{d}.txt").write_text(log[-200000:])
    return 1 if failed else 0

if __name__ == "__main__":
    sys.exit(main())
