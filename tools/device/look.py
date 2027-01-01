"""Reads a uiautomator dump and a screenshot of the emulator, and says in words what they show:
texts <xml>; button <xml> <png> <label>; arrows <xml> <png> ""; fonts <dir>;
softkeys <xml> (the captions at the bottom, from left to right); edges <xml> <png> "" (where each
line of the prayer ends); colors <xml> <png> "" (the colors most seen); widget <xml> <png> "" (its colors);
word <xml> <png> <text> (the size of its letters and how much ink they have)"""
import collections, glob, hashlib, os, re, sys
kind = sys.argv[1]


def nodes(path):
    for n in re.findall(r"<node [^>]*>", open(path, encoding="utf8", errors="replace").read()):
        # Android 4.4 writes a text that has " in it between two '
        a = {k: x or y for k, x, y in re.findall(r"""([\w-]+)=(?:"([^"]*)"|'([^']*)')""", n)}
        a["box"] = [int(x) for x in re.findall(r"\d+", a.get("bounds", ""))]
        yield a


def lum(c):
    v = [x / 255 for x in c[:3]]
    v = [x / 12.92 if x <= .03928 else ((x + .055) / 1.055) ** 2.4 for x in v]
    return .2126 * v[0] + .7152 * v[1] + .0722 * v[2]


def contrast(a, b):
    a, b = lum(a) + .05, lum(b) + .05
    return max(a, b) / min(a, b)


if kind == "pages":
    # the pages that were turned, from the app's log: each has to begin at the last line of the one before it, which is seen again, or at the line after it; up, to end at its first line or at the line before it
    rows = []
    for l in open(sys.argv[2], encoding="utf8", errors="replace"):
        m = re.search(r"\[hegyon\] page (-?1): (-?\d+) px", l)
        if m:
            rows.append([int(m.group(1)), int(m.group(2)), None])
        m = re.search(r"\[hegyon\] seen (\d+):(\d+)/(\d+) to (\d+):(\d+)/(\d+)", l)
        if m and rows:
            rows[-1][2] = [int(x) for x in m.groups()]
    rows = [r for r in rows if r[2]]
    bad = 0
    for a, b in zip(rows, rows[1:]):
        (p, i, n, q, j, m), (p2, i2, n2, q2, j2, m2) = a[2], b[2]
        if b[0] > 0:
            want = (q, j + 1) if j + 1 < m else (q + 1, 0)
            ok = (p2, i2) <= want if b is rows[-1] else (p2, i2) in (want, (q, j))
        else:
            want = (p, i - 1) if i > 0 else (p - 1, None)
            ok = q2 > want[0] or (q2 == want[0] and (j2 >= want[1] if want[1] is not None else j2 == m2 - 1))
        if not ok:
            bad += 1
            print("   LINE LOST: page %+d: %s, then %s" % (b[0], a[2], b[2]))
    print("   %d pages, %d with a line lost" % (len(rows), bad))
elif kind == "texts":
    inside = None
    for a in nodes(sys.argv[2]):
        mark = "* " if a.get("focused") == "true" else "  "
        if mark == "* ":
            inside = a["box"]
        b = a["box"]
        if inside and len(b) == 4 and inside[0] <= b[0] and inside[1] <= b[1] and b[2] <= inside[2] and b[3] <= inside[3]:
            mark = "* "
        t = re.sub("[\u0591-\u05c7]", "", a.get("text") or "")
        if t:
            print("   " + mark + t[:70].replace("&#10;", " / "))
elif kind == "softkeys":
    all_ = [a for a in nodes(sys.argv[2]) if len(a["box"]) == 4]
    low = max(a["box"][3] for a in all_ if "il.hegyonlibi" in a.get("package", ""))
    row = sorted((a["box"][0], a["box"][2], a["text"]) for a in all_ if a.get("text") and a["box"][3] >= low - 12 and a["box"][3] - a["box"][1] < 60)
    print("   at the bottom, left to right:", " | ".join("%s (%d-%d)" % (t, x0, x1) for x0, x1, t in row) or "nothing")
elif kind == "word":
    from PIL import Image
    im = Image.open(sys.argv[3]).convert("L")
    for a in nodes(sys.argv[2]):
        if re.sub("[\u0591-\u05c7]", "", a.get("text") or "") == sys.argv[4]:
            g = im.crop(a["box"])
            bg = collections.Counter(g.getdata()).most_common(1)[0][0]
            pts = [(x, y) for y in range(g.height) for x in range(g.width) if abs(g.getpixel((x, y)) - bg) > 60]
            if pts:
                w = max(p[0] for p in pts) - min(p[0] for p in pts) + 1
                h = max(p[1] for p in pts) - min(p[1] for p in pts) + 1
                print("   %s: %d x %d, ink %d (%d%% of its box)" % (sys.argv[4], w, h, len(pts), 100 * len(pts) // (w * h)))
            break
    else:
        print("   not on the screen: " + sys.argv[4])
elif kind == "widget":
    from PIL import Image
    im = Image.open(sys.argv[3]).convert("RGB")
    all_ = list(nodes(sys.argv[2]))
    for a in all_:
        if a.get("resource-id") == "il.hegyonlibi:id/widget_root":
            b = a["box"]
            c = collections.Counter(im.crop(b).getdata()).most_common(300)
            back = c[0][0]
            ink = max((x for x, n in c if n >= 3), key=lambda x: contrast(x, back))
            words = [n["text"] for n in all_ if n.get("text") and len(n["box"]) == 4 and b[0] <= n["box"][0] and b[1] <= n["box"][1] and n["box"][2] <= b[2] and n["box"][3] <= b[3]]
            print("   widget %s back #%02x%02x%02x %d%%" % ((b,) + back + (100 * c[0][1] // ((b[2] - b[0]) * (b[3] - b[1])),)),
                  "words #%02x%02x%02x contrast %.1f" % (ink + (contrast(ink, back),)),
                  "corner #%02x%02x%02x" % im.getpixel((b[0] + 1, b[1] + 1)), "side #%02x%02x%02x" % im.getpixel((b[0] + 3, (b[1] + b[3]) // 2)), words)
            break
    else:
        print("   no widget on the screen")
elif kind in ("edges", "colors"):
    from PIL import Image
    im = Image.open(sys.argv[3]).convert("RGB")
    w, h = im.size
    im = im.crop((0, int(h * .2), w, int(h * .88)))
    if kind == "colors":
        c = collections.Counter(im.getdata()).most_common(9)
        print("   colors:", ", ".join("#%02x%02x%02x %d" % (x + (n,)) for x, n in c))
    else:
        g = im.convert("L")
        bg = collections.Counter(g.getdata()).most_common(1)[0][0]
        px = g.load()
        rows = [[x for x in range(6, w - 6) if abs(px[x, y] - bg) > 90] for y in range(g.height)]
        bands, cur = [], []
        for r in rows + [[]]:
            if r:
                cur.append(r)
            elif cur:
                bands.append((len(cur), min(q[0] for q in cur), max(q[-1] for q in cur))); cur = []
        tall = max((b[0] for b in bands), default=0)
        bands = [b for b in bands[1:-1] if b[0] >= tall * .45]  # not the cut lines, not vowels alone
        print("   lines: left ends", [b[1] for b in bands], "right ends", [b[2] for b in bands])
elif kind == "fonts":
    from PIL import Image
    seen = collections.defaultdict(list)
    for f in sorted(glob.glob(sys.argv[2] + "/40-font-*.png")):
        im = Image.open(f).convert("L")
        w, h = im.size
        part = im.crop((0, int(h * .3), w, int(h * .85)))
        dark = sum(1 for p in part.getdata() if p < 110)
        seen[hashlib.md5(part.tobytes()).hexdigest()].append(os.path.basename(f)[8:-4])
        print("   %-12s ink %d" % (os.path.basename(f)[8:-4], dark))
    print("   the same picture:", [v for v in seen.values() if len(v) > 1] or "none")
else:
    from PIL import Image
    im = Image.open(sys.argv[3]).convert("RGB")
    for a in nodes(sys.argv[2]):
        b = a["box"]
        if kind == "button" and a.get("text") == sys.argv[4]:
            c = collections.Counter(im.crop(b).getdata()).most_common(400)
            total = (b[2] - b[0]) * (b[3] - b[1])
            fill = c[0][0]
            ink = max((x for x, n in c if n > total * .002), key=lambda x: contrast(x, fill))
            print("   button %s focused=%s fill=#%02x%02x%02x" % ((a["text"], a.get("focused")) + fill),
                  "best contrast on it %.1f," % contrast(ink, fill), "main colors", ["#%02x%02x%02x %d%%" % (x + (100 * n // total,)) for x, n in c[:4]])
        if kind == "arrows" and a.get("text") in ("\u2039", "\u203a"):
            g = im.crop((b[0] + 4, b[1] + 4, b[2] - 4, b[3] - 4)).convert("L")
            bg = collections.Counter(g.getdata()).most_common(1)[0][0]
            pts = [(x, y) for y in range(g.height) for x in range(g.width) if abs(g.getpixel((x, y)) - bg) > 90]
            if not pts:
                print("   arrow: nothing drawn"); continue
            x0, x1 = min(p[0] for p in pts), max(p[0] for p in pts)
            mid = sum(p[1] for p in pts) / len(pts)
            spread = lambda side: [abs(p[1] - mid) for p in pts if (p[0] - x0 <= (x1 - x0) / 3) == side]
            left, right = (sum(spread(s)) / max(1, len(spread(s))) for s in (True, False))
            print("   arrow %s at x=%d points %s" % (a.get("content-desc"), (b[0] + b[2]) // 2, "left" if left < right else "right"))
