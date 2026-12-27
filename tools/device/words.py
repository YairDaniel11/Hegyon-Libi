"""Whether the words of a prayer were on the screen while it was turned page by page.
words.py <folder of the uiautomator dumps, a page each> <words that have to be there> <words that may not>,
each a list with | between them; without vowels and stops. A first word * only counts the pages."""
import glob, html, re, sys


def plain(s):
    s = re.sub("<[^>]*>", " ", s)
    s = re.sub("[\u0591-\u05bd\u05bf-\u05c7\u034f\u200b-\u200f\u2060]", "", s)
    s = re.sub("[׳״'\"״,:.׀׃()\\[\\]־]", "", s)
    return re.sub(r"\s+", " ", s).strip()


pages = []
for f in sorted(glob.glob(sys.argv[1] + "/*.xml")):
    t = open(f, encoding="utf8", errors="replace").read()
    pages.append(" ".join(html.unescape(html.unescape(a or b)) for a, b in re.findall(r""" text=(?:"([^"]*)"|'([^']*)')""", t)))
text = plain(" ".join(pages))
yes, no = ([w for w in x.split("|") if w] for x in sys.argv[2:4])
missing = [w for w in yes if plain(w) not in text]
extra = [w for w in no if plain(w) in text]
print("    %d pages, %d letters; there: %d of %d; not there: %d of %d" % (len(pages), len(text), len(yes) - len(missing), len(yes), len(no) - len(extra), len(no)))
for w in missing:
    print("    WRONG, missing: " + w)
for w in extra:
    print("    WRONG, on the screen: " + w)
