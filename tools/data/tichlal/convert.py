#!/usr/bin/env python3
"""The prayers of the תכלאל (בלדי) of "אור ההלכה", from the paragraphs copied from its site (source/)
to the segments of the app (texts/). See README.md. A line of texts/: <kind><tag,tag>\t<text>, where
kind is h(eader), i(nstruction), t(ext), s(pecial), w(inter) or u (summer).

Every paragraph of a source file is used exactly once, or is named here as left out: anything else stops."""
import os, re, shutil

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, 'texts')


class Page:
    def __init__(self, name):
        with open(os.path.join(HERE, 'source', name + '.txt'), encoding='utf-8') as f:
            self.lines = f.read().rstrip('\n').split('\n')[1:]
        self.name, self.used = name, [False] * len(self.lines)

    def __getitem__(self, i):
        self.used[i] = True
        return self.lines[i]

    def plain(self, i):
        return re.sub('[\u0591-\u05bd\u05bf-\u05c7]', '', self.lines[i])

    def skip(self, *ix):
        for i in ix:
            self.used[i] = True

    def done(self):
        left = [i for i, u in enumerate(self.used) if not u]
        assert not left, (self.name, 'not used', left)


out = {}


def seg(to, kind, tags, text):
    assert '\t' not in text and text.strip()
    out.setdefault(to, []).append(f'{kind}{tags}\t{text}')


def label(text, was):
    """The paragraph without the label of the day in front of it, which became a tag."""
    assert text.startswith(was), (text, was)
    return text[len(was):].strip()


def tag(*t):
    return ','.join(x for x in t if x)


rh, suk, pes = Page('rosh-chodesh'), Page('chol-hamoed-sukkot'), Page('chol-hamoed-pesach')

# ---------- הלל ----------
H = 'weekday/shacharit.hallel'
seg(H, 'h', 'sucot', suk[5])
seg(H, 'i', 'sucot', suk[4])
seg(H, 't', 'sucot', suk[6])
seg(H, 'i', 'sucot', suk[7])
seg(H, 't', 'sucot', suk[8])
seg(H, 'i', 'sucot', suk[9])
seg(H, 'h', 'fullHallel', suk[10])
seg(H, 'i', 'fullHallel', suk[11])
for i in range(12, 40):
    text, wave = suk[i], None
    if text.endswith('(מנענעים הלולב)'):
        text, wave = text[:-len('(מנענעים הלולב)')].strip(), 'מנענעים הלולב'
    seg(H, 't', 'fullHallel', text)
    if wave:
        seg(H, 'i', 'fullHallel,sucot', wave)
seg(H, 'h', 'halfHallel', rh[0])
seg(H, 'i', 'halfHallel', rh[1])
for i in range(2, 20):
    seg(H, 't', 'halfHallel', rh[i])
suk.skip(0, 1, 2, 3)  # the blessing of sitting in the סוכה: no page of the app is for it

# ---------- מוסף ----------
M = 'weekday/shacharit.musaf'
tora = Page('birchot-hatora')
seg(M, 'h', 'musaf', 'חצי קדיש')
seg(M, 't', 'musaf,m_kaddish', tora.lines[12])  # the same paragraph as after the reading
seg(M, 'h', 'rh,musaf', rh[20])
seg(M, 'h', 'sucot,musaf', suk[40])
seg(M, 'h', 'pesach,musaf', pes[0])


def same(i, j=None, k=None):
    """A paragraph that the three prayers share: it has to be the same in all of them."""
    a = rh[i]
    if j is not None:
        assert suk[j] == a, (i, j)
    if k is not None:
        assert pes[k] == a, (i, k)
    return a


for i in (21, 22, 23):
    seg(M, 't', 'musaf', same(i, i + 20, i - 20))
assert suk[44] == rh.lines[24] and suk[45] == rh.lines[25] and pes[4] == label(rh.lines[24], 'בקיץ:')
seg(M, 'u', 'musaf,summerTal', label(rh[24], 'בקיץ:'))
seg(M, 'w', 'musaf,winterTal', label(rh[25], 'בחורף:'))
seg(M, 't', 'musaf', same(26, 46, 5))
seg(M, 'i', 'musaf,m_kedusha', same(27, 47, 6))
seg(M, 't', 'musaf,m_kedusha', same(28, 48, 7))
seg(M, 't', 'musaf', same(29, 49, 8))
for i in (30, 31, 32):
    seg(M, 't', 'rh,musaf', rh[i])
assert pes[9] == suk.lines[50]
seg(M, 't', 'or_pesach_sucot,musaf', suk[50])
seg(M, 't', 'sucot,musaf', suk[51])
seg(M, 't', 'pesach,musaf', pes[10])
seg(M, 't', 'sucot,musaf', suk[52])
seg(M, 't', 'pesach,musaf', pes[11])
for i in (53, 54, 55):
    assert pes[i - 41] == suk.lines[i]
    seg(M, 't', 'or_pesach_sucot,musaf', suk[i])
TEN = {35: 'm_modim', 37: 'm_modim', 38: 'm_modim'}
for i in range(33, 64):
    if 39 <= i <= 41:  # על הנסים, only in the prayer of ראש חודש
        if i == 39:
            assert rh[i] == 'בחנוכה מוסיפים:'
        else:
            seg(M, 's', 'rh,musaf,chanuka', rh[i])
        continue
    a = same(i, i + 23 if i < 39 else i + 20, i - 18 if i < 39 else i - 21)
    ten = TEN.get(i, 'm_kohanim' if 44 <= i <= 57 else None)
    vowels = len(re.findall('[\u05b0-\u05bb]', a))
    seg(M, 't' if vowels > 8 else 'i', tag('musaf', ten), a)

# ---------- קריאת התורה ----------
T = 'weekday/shacharit.tora'
o = Page('hotzaat-sefer-tora')
seg(T, 'h', 'tora', 'הוצאת ספר תורה')
assert o[0] == 'בימים שאומרים בהם תחנון, אומר החזן בעת פתיחת ההיכל:'
assert o[4] == 'בימים שאין אומרים תחנון, אומר החזן בעת פתיחת ההיכל:'
seg(T, 'i', 'tora', 'אומר החזן בעת פתיחת ההיכל:')
seg(T, 't', 'tora,shacharitTachanun', o[1])
seg(T, 't', 'tora,shacharitTachanun', o[2])
o.skip(3)
seg(T, 't', 'tora,noShacharitTachanun', o[5])
for i in range(6, 20):
    seg(T, 'i' if i in (6, 8, 10, 13, 19) else 't', 'tora', o[i])
seg(T, 'h', 'tora', 'קריאת התורה')
for i in range(0, 13):
    ten = 'm_barchu' if i in (4, 5, 6) else 'm_kaddish' if i in (11, 12) else None
    seg(T, 'i' if i in (0, 3, 5, 7, 9, 11) else 't', tag('tora', ten), tora[i])
assert tora.lines[13] == 'ברכת הגומל' and tora.lines[18] == 'ברכות לקהל וליחידים'
seg(T, 'h', 'tora', tora[13])
for i in range(14, 18):
    seg(T, 'i' if i == 14 else 't', 'tora', tora[i])
tora.skip(18)
seg(T, 'h', 'tora', 'מי שברך לקהל')  # the name that the app has for it
for i in range(19, 30):
    seg(T, 'i' if i in (20, 22, 25, 26, 28) else 't', 'tora', tora[i])
seg(T, 'h', 'tora', 'הכנסת ספר תורה')
for i in range(30, 37):
    seg(T, 'i' if i in (30, 32, 34, 36) else 't', 'tora', tora[i])

# ---------- סדר מוצאי שבת ----------
A = 'weekday/arvit.motzash'
m = Page('motzaei-shabbat')
# every מוצאי שבת, unless a יום טוב comes after it in the same week: an answer of one who knows the rite
seg(A, 'h', 'motzashSeder', 'סדר מוצאי שבת')
m.skip(0)
seg(A, 't', 'motzashSeder,m_kaddish', m[1])
seg(A, 'i', 'motzashSeder', m[2])
seg(A, 't', 'motzashSeder', m[3])
seg(A, 't', 'motzashSeder', m[4])
seg(A, 'i', 'motzashSeder', m[5])
seg(A, 't', 'motzashSeder', m[6])
seg(A, 't', 'motzashSeder', m[7])

# ---------- ספירת העומר ----------
c = Page('omer')
DAYS = range(1, 50)
for d in DAYS:
    x = c[3 + d]
    k = x.index('הַאיְדַּנָא')
    date, count = x[:k].strip(), x[k:]
    assert re.fullmatch(r"[א-ת'\"]+ ב(ניסן|אייר|סיון)", date), date
    F = f'omer/{d}'
    seg(F, 'h', '', 'ספירת העומר')
    seg(F, 'i', '', c[0])
    seg(F, 't', '', c[1])
    seg(F, 'i', '', c[2])
    seg(F, 't', '', c[3])
    seg(F, 'i', '', date)
    seg(F, 't', '', count)
    seg(F, 'i', '', c[53])
    seg(F, 't', '', c[54])
    seg(F, 'i', '', c[55])
    seg(F, 't', '', c[56])
    seg(F, 'i', '', c[57])

# ---------- ברכות ----------
h = Page('havdala')
for i in range(14):
    seg('extras/havdala', 'i' if i in (0, 2, 4, 6, 8, 10, 12) else 't', '', h[i])
w = Page('tefilat-haderech')
for i in range(5):
    seg('extras/tefilat_haderech', 't', '', w[i])
b = Page('borei-nefashot')
seg('extras/borei_nefashot', 't', '', b[0])
p = Page('birkat-hamazon-purim')
seg('extras/birkat_hamazon.purim', 'i', 'purim', 'לפורים')
seg('extras/birkat_hamazon.purim', 's', 'purim', p[0])
seg('extras/birkat_hamazon.purim', 's', 'purim', p[1])

# ---------- ברית מילה ----------
def ends(text, was):
    """The words that are said, without the instruction in front of them."""
    assert text.startswith(was), (text, was)
    return text[len(was):].strip()


bm, B = Page('brit-mila'), 'extras/brit_milah'
HEADS = {3: 'כסא אליהו', 13: 'ברכת המילה', 24: 'קריאת השם', 26: 'ברכות על הכוס', 40: 'הלל לתינוק'}
SAID = {2, 5, 7, 9, 12, 14, 16, 19, 21, 23, 28, 29, 30, 31, 32, 34, 36, 38, 41, 43, 45, 47, 48, 49, 51}
for i in range(len(bm.lines)):
    if i in HEADS:
        seg(B, 'h', '', HEADS[i])
    if i in (24, 25):
        was = ('ואז קורא לו שם בנוסח זה', 'והקהל חוזרים ואומרים')[i - 24]
        seg(B, 'i', '', was)
        seg(B, 't', '', ends(bm[i], was))
    else:
        seg(B, 't' if i in SAID else 'i', '', bm[i])

# ---------- קינות לתשעה באב ----------
K = 'extras/kinot_tisha_beav'
# Misprints of the site, confirmed by one who knows the rite (README.md). source/ keeps them as they are.
FIXES = [('kinot-erev', 'נתמלאה (א) (', 'נתמלאה ('), ('kinot-shacharit', 'לעדינה: (א) ולא', 'לעדינה: ולא'),
         ('kinot-shacharit', 'חנינא (א) בן', 'חנינא בן'), ('kinot-shacharit', 'מעי מעי א וחילה', 'מעי מעי אוחילה'),
         ('kinot-shacharit', 'עד ענה בכיה', 'עד אנה בכיה'), ('kinot-shacharit', 'ונסו יגון והנחה', 'ונסו יגון ואנחה')]


def fixed(name, i, text):
    for x in [x for x in FIXES if x[0] == name and x[1] in text]:
        assert text.count(x[1]) == 1, (name, i, x)
        text = text.replace(x[1], x[2])
        FIXES.remove(x)
    return text


kb, ke, ks = Page('kinot-lifnei-hamegilla'), Page('kinot-erev'), Page('kinot-shacharit')
# the site has U+200D between the letters of a few words of a psalm; it isn't shown and isn't in old fonts
for page, head, said_not in (
        (kb, 'קינות לפני קריאת המגילה', ()),
        (ke, 'קינות לערב תשעה באב', (0, 14, 17, 20, 22, 24, 27, 28)),
        (ks, 'קינות לשחרית תשעה באב', (0, 84))):
    seg(K, 'h', '', head)
    for i in range(len(page.lines)):
        seg(K, 'i' if i in said_not else 't', '', fixed(page.name, i, page[i].replace('\u200d', '')))
assert not FIXES, FIXES

for x in (rh, suk, pes, tora, o, m, c, h, w, b, p, bm, kb, ke, ks):
    x.done()

shutil.rmtree(OUT, ignore_errors=True)
for name, lines in out.items():
    f = os.path.join(OUT, name + '.txt')
    os.makedirs(os.path.dirname(f), exist_ok=True)
    with open(f, 'w', encoding='utf-8') as g:
        g.write('\n'.join(lines) + '\n')
print(len(out), 'files', sum(map(len, out.values())), 'segments')
