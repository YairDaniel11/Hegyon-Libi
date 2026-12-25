"""The check for an update, on an emulator: against GitHub itself, and against a server on this computer that
answers in its place with a certificate of its own, as a filtered network does. Used by CI only.
update.py <api> <the APK> <a higher version> <a lower version>"""
import http.server, json, os, re, ssl, subprocess, sys, threading, time
API, APK, HIGH, LOW = int(sys.argv[1]), *sys.argv[2:5]
P, PORT = "il.hegyonlibi", 8441
bad = []
os.makedirs("device-out", exist_ok=True); os.makedirs("ca-test", exist_ok=True)


def run(c, ok=False):
    r = subprocess.run(c, shell=True, capture_output=True)
    if r.returncode and not ok: print("  !", c[:90], r.stderr.decode(errors="replace")[-200:])
    return r.stdout.decode("utf8", "replace").replace("\r", "").strip()


def adb(*a):
    try: return subprocess.run(["adb", *a], capture_output=True, timeout=120).stdout.decode("utf8", "replace").replace("\r", "").strip()
    except subprocess.TimeoutExpired: print("  ! adb:", a); return ""


def sh(c): return adb("shell", c)


def nodes():
    sh("uiautomator dump /data/local/tmp/u.xml")
    out = []
    for n in re.findall(r"<node [^>]*>", sh("cat /data/local/tmp/u.xml")):
        a = {k: x or y for k, x, y in re.findall(r"""([\w:-]+)=(?:"([^"]*)"|'([^']*)')""", n)}
        out.append((a.get("text") or a.get("content-desc") or "", [int(x) for x in re.findall(r"\d+", a.get("bounds", ""))], a))
    return out


def texts(): return " | ".join(t for t, _, _ in nodes() if t)


def tap(*words, wait=2):
    for t, b, _ in nodes():
        if t in words and len(b) == 4:
            sh("input tap %d %d" % ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)); time.sleep(wait); return t
    return None


def see(name):
    sh("screencap -p /data/local/tmp/s.png"); adb("pull", "/data/local/tmp/s.png", "device-out/%s.png" % name)
    try:
        from PIL import Image
        i = Image.open("device-out/%s.png" % name).convert("RGB"); i.thumbnail((360, 640)); i.quantize(32).save("device-out/s8.png", optimize=True)
        print("PNG", name, run("base64 -w0 device-out/s8.png"), flush=True)
    except Exception as e: print("  no picture", e)


def check(what, ok):
    print(("  ok: " if ok else "  WRONG: ") + what, flush=True)
    if not ok: bad.append(what)


def log(): return re.findall(r"\[hegyon\] ((?:update|tls|gcm).*)", adb("logcat", "-d"))
def version(): return (re.findall(r"versionCode=(\d+)", sh("dumpsys package " + P)) or ["0"])[0]
def left(): return sh("ls /sdcard/Android/data/%s/files/update 2>/dev/null; ls /data/media/0/Android/data/%s/files/update 2>/dev/null; ls /data/data/%s/files/update 2>/dev/null" % (P, P, P)).split()


def ask():
    """The row in the settings, pressed; the words of the window that it ends with."""
    adb("logcat", "-c"); sh("am force-stop " + P); sh("am start -n %s/.MainActivity --es item page:settings" % P); time.sleep(5)
    size = [int(x) for x in re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1]]
    for _ in range(40):
        if tap("בדיקת עדכון", wait=1): break
        sh("input swipe %d %d %d %d 300" % (size[0] // 2, size[1] * 3 // 4, size[0] // 2, size[1] // 4)); time.sleep(.5)
    else: print("  no row"); return ""
    for _ in range(40):
        t = texts()
        if "בודק אם" not in t: return t
        time.sleep(2)
    return t


print("== a new install, the check at GitHub itself")
if API >= 24: run("adb root"); time.sleep(4); run("adb wait-for-device")
sh("settings put global install_non_market_apps 1"); sh("settings put secure install_non_market_apps 1")
sh("settings put global package_verifier_enable 0"); sh("settings put global verifier_verify_adb_installs 0")
print("  ", adb("install", "-r", APK)[-40:], version(), "Android", sh("getprop ro.build.version.release"))
if API < 24: sh("wm size 240x320"); sh("wm density 120"); time.sleep(5)
sh("am start -n %s/.MainActivity" % P); time.sleep(8); sh("am force-stop " + P)
PREFS = "/data/data/%s/shared_prefs" % P
open("device-out/settings.xml", "w").write("<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><string name=\"nusach\">sfard</string><string name=\"style\">night</string><int name=\"fontSize\" value=\"27\" /></map>")
sh("mkdir " + PREFS); adb("push", "device-out/settings.xml", PREFS + "/settings.xml"); sh("chmod 777 %s; chmod 666 %s/settings.xml; restorecon -R %s" % (PREFS, PREFS, PREFS))
t = ask(); print("  ", t); print("  ", log()); see("90-none")
check("GitHub answered: no public version yet, or one that is not newer", "עוד לא יצאה גרסה ציבורית" in t or "היא האחרונה" in t or "יש גרסה חדשה" in t)
check("nothing was downloaded", not [f for f in left() if f.endswith(".apk")])
tap("חזרה", "סגירה", "ביטול")

print("== with no connection")
sh("svc wifi disable; svc data disable"); time.sleep(6); t = ask(); print("  ", t); check("said in words", "אין חיבור" in t or "אין תשובה" in t); sh("svc wifi enable; svc data enable"); time.sleep(12)

# ---- a server in GitHub's place ----
names = "DNS:api.github.com,DNS:github.com,DNS:release-assets.githubusercontent.com"
run('cd ca-test && openssl req -x509 -newkey rsa:2048 -nodes -keyout ca.key -out ca.pem -days 3000 -subj "/O=Test/CN=Test Root" -addext basicConstraints=critical,CA:TRUE -addext keyUsage=critical,keyCertSign')
for n, san in (("good", names), ("wrong", "DNS:example.com")):
    open("ca-test/%s.ext" % n, "w").write("subjectAltName=%s\nextendedKeyUsage=serverAuth\nbasicConstraints=CA:FALSE\n" % san)
    run('cd ca-test && openssl req -newkey rsa:2048 -nodes -keyout %s.key -out %s.csr -subj "/CN=x" && openssl x509 -req -in %s.csr -CA ca.pem -CAkey ca.key -CAcreateserial -days 90 -sha256 -extfile %s.ext -out %s.pem' % ((n,) * 5))
now = {"tag": "v1.5", "file": HIGH, "cut": 0, "busy": 0}; seen = []


class H(http.server.BaseHTTPRequestHandler):
    def log_message(self, *a): pass

    def do_GET(self):
        h = self.headers.get("Host", ""); seen.append(h + self.path + " " + self.connection.cipher()[0])
        body, loc, code = b"", None, 200
        apk = open(now["file"], "rb").read()
        if h.startswith("api.") and now["busy"]: code = 403
        elif h.startswith("api."): body = json.dumps({"tag_name": now["tag"], "body": "### חדש\n- **בדיקה** של [עדכון](https://example.com)", "assets": [{"name": "hegyon-libi.apk", "size": len(apk), "browser_download_url": "https://github.com/a/hegyon-libi.apk"}]}).encode()
        elif self.path.endswith("/releases/latest"): code, loc = 302, "https://github.com" + self.path.replace("latest", "tag/v1.5" if now["busy"] == 1 else "").rstrip("/")
        elif h.startswith("github.com") and "/releases" in self.path and "/download/" not in self.path: body = b"page"
        elif h.startswith("github.com"): code, loc = 302, "https://release-assets.githubusercontent.com/b"
        else: body = apk
        self.send_response(code); self.send_header("Content-Length", str(len(body)))
        if loc: self.send_header("Location", loc)
        self.end_headers()
        self.wfile.write(body[:len(body) // 2] if now["cut"] and len(body) > 9999 else body)


class S(http.server.ThreadingHTTPServer):
    def handle_error(self, r, a): seen.append("refused: " + str(sys.exc_info()[1])[:80])

    def finish_request(self, r, a):
        r.settimeout(20); s = self.ctx.wrap_socket(r, server_side=True); H(s, a, self); s.close()


def serve(cert, port):
    x = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER); x.load_cert_chain("ca-test/%s.pem" % cert, "ca-test/%s.key" % cert)
    s = S(("0.0.0.0", port), H); s.ctx = x; threading.Thread(target=s.serve_forever, daemon=True).start()


serve("good", PORT); serve("wrong", PORT + 1)


def to(port):
    # only what goes to this computer itself, where the names below lead the emulator
    run("sudo iptables -t nat -F HEGYON; sudo iptables -t nat -N HEGYON; sudo iptables -t nat -C OUTPUT -d 127.0.0.1 -p tcp --dport 443 -j HEGYON || sudo iptables -t nat -A OUTPUT -d 127.0.0.1 -p tcp --dport 443 -j HEGYON; sudo iptables -t nat -A HEGYON -p tcp -j REDIRECT --to-port %d" % port, ok=True)


open("device-out/hosts", "w").write("127.0.0.1 localhost\n" + "".join("10.0.2.2 %s\n" % n[4:] for n in names.split(",")))
adb("push", "device-out/hosts", "/data/local/tmp/hosts"); sh("chmod 644 /data/local/tmp/hosts"); sh("chcon u:object_r:system_file:s0 /data/local/tmp/hosts")
print("  ", sh("mount -o bind /data/local/tmp/hosts /system/etc/hosts; cat /system/etc/hosts | grep -c github"))

print("== a certificate that the phone does not know: refused")
to(PORT); t = ask(); print("  ", t, seen[:3], log()); see("91-refused"); check("refused, in words", "לא אומת" in t); check("no request went out", not any("GET" in s or "/releases" in s for s in seen))

print("== the certificate was installed by the user, as in a filtered network")
h = run("openssl x509 -in ca-test/ca.pem -noout -subject_hash_old"); adb("push", "ca-test/ca.pem", "/data/local/tmp/ca.pem")
for d in ("/data/misc/keychain/cacerts-added", "/data/misc/user/0/cacerts-added"):
    sh("mkdir %s" % d); sh("cat /data/local/tmp/ca.pem > %s/%s.0" % (d, h)); sh("chmod 755 %s; chmod 644 %s/%s.0; chown system.system %s %s/%s.0; restorecon -R %s" % (d, d, h, d, d, h, d))
seen.clear(); to(PORT + 1); t = ask(); print("  ", t, seen[:3]); check("another server's name: refused", "לא אומת" in t)
seen.clear(); to(PORT); t = ask(); print("  ", t, seen, log()); see("92-offer")
check("a new version is offered", "יש גרסה חדשה: 1.5" in t); check("the words of the release, with no signs of a page", "בדיקה של עדכון" in t and "**" not in t and "http" not in t)
check("nothing is downloaded before a yes", len(seen) == 1)
tap("לא עכשיו"); check("a no: nothing is downloaded", len(seen) == 1 and not left())
now["tag"] = "v1.4"; t = ask(); print("  ", t); check("the same version: it is the last", "היא האחרונה" in t); now["tag"] = "v1.5"

now["busy"] = 1; seen.clear(); t = ask(); print("  ", t, seen, log()); check("GitHub limits the questions: asked by its page", "יש גרסה חדשה: 1.5" in t)
now["busy"] = 2; seen.clear(); t = ask(); print("  ", t, seen); check("  and there with no public version", "עוד לא יצאה" in t)
now["busy"] = 0


def take(name):
    """Offers, says yes, and waits for the end of the download."""
    ask(); seen.clear(); tap("הורדה והתקנה", wait=1)
    for i in range(60):
        t = texts()
        if "מוריד את" not in t: break
        if i == 0: see(name)
        time.sleep(1)
    return t


print("== files that are not to be installed")
for what, f, words in (("an older version", LOW, "אינו חדש יותר"), ("another key", "other-key.apk", "לא חתום"), ("another app", "other-app.apk", "אפליקציה אחרת"), ("not an APK", "docs/release-notes.md", "פגום")):
    if not os.path.isfile(f): print("  no file for", what); bad.append(what); continue
    now["file"] = f; t = take("93-down"); print("  ", what, ":", t, log()); check("%s: refused" % what, words in t); check("  and deleted", not left())
now["file"] = HIGH; now["cut"] = 1; t = take("93-down"); print("  ", t); check("a download that was cut: said, not installed", "העדכון לא הצליח" in t and "stream" not in t); now["cut"] = 0; see("94-cut")

print("== the update itself")
before = sh("cat /data/data/%s/shared_prefs/settings.xml" % P)
t = take("93-down")
if API >= 26:
    print("  ", t); check("asks for the permission of Android 8", "צריך אישור" in t); see("95-permission"); tap("להגדרות המכשיר", wait=4); print("  ", texts()); see("96-android"); sh("appops set %s REQUEST_INSTALL_PACKAGES allow" % P); t = take("93-down")
time.sleep(4); print("  ", log(), left())
for i in range(40):
    if version() == "99" or i > 20: break
    t = texts(); print("  installer:", t[:200]); see("97-installer-%d" % i) if i < 3 else None
    tap("Install", "INSTALL", "Update", "UPDATE", "Next", "OK", "Continue", "Install anyway", "התקנה", "עדכון")
    if "Parse error" in t: break
    time.sleep(2)
check("version 99 was installed from inside the app", version() == "99")
time.sleep(8); after = sh("cat /data/data/%s/shared_prefs/settings.xml" % P)
print("  ", re.findall(r'name="(?:nusach|style|fontSize)[^/]*', after))
check("the settings stayed", sorted(re.findall(r"<[^>]*>", before)) == sorted(re.findall(r"<[^>]*>", after)) and "<" in after)
check("the file was deleted after it", not left())
print("   server saw", seen); to(1)
print("  crashes:", len(re.findall("FATAL EXCEPTION", adb("logcat", "-d"))))
print("== the update: " + ("ALL OK" if not bad else "WRONG: " + "; ".join(bad)))
