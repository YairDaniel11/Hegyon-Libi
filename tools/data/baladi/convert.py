#!/usr/bin/env python3
"""The prayers of the Yemenite rite (בלדי), from Hebrew Wikisource, as the app's text files.

Usage: python3 -I convert.py <pages.json> <out dir>
  pages.json: a list of the answers of the site's API (action=parse, prop=text|revid) for the
  pages in PAGES below. The version of each page is written in SOURCES.txt.
Out: <kind>/<id>.txt, a segment a line, "<kind letter><tags>\\t<text>" (see build.js and Corpus.kt),
  with U+2028 for a new line inside a segment.

The words, vowels and punctuation of the prayers are those of the source; nothing is added,
corrected or taken from another rite. What changes is only the form:
 - a label of the source that names a day ("בחנוכה:", "לשני וחמישי") becomes a tag, and the app shows
   the passage on that day. What has no label is always shown;
 - references to verses inside a sentence are left out;
 - where the source has "…" for a text that nobody has typed yet, the app says so (kind "i").
Every rule here says how many places it must find, so a changed page stops the conversion.
"""
import json, os, re, sys
from html.parser import HTMLParser

LS = '\u2028'
NIKUD = re.compile('[\u0591-\u05bd\u05bf-\u05c7]')
bare = lambda s: re.sub('[\u0591-\u05bd\u05bf-\u05c7]', '', s)
P = 'סידור/נוסח תימן בלדי/'
PAGES = {
    P + 'שחרית לחול': 'weekday/shacharit', P + 'מנחה לחול': 'weekday/mincha', P + 'ערבית לחול': 'weekday/arvit',
    P + 'קבלת שבת': 'shabbat/maariv', P + 'שחרית לשבת': 'shabbat/shacharit',
    'ברכת המזון/בלדי': 'extras/birkat_hamazon', 'ברכת מעין שלוש - נוסח תימן בלדי': 'extras/meein_shalosh',
    'שבע ברכות (בלדי)': 'extras/sheva_brachot', P + 'ברכת הלבנה': 'extras/kiddush_levana',
    P + 'הדלקת נרות חנוכה': 'extras/hadlakat_ner_chanukah', P + 'קריאת שמע שעל המיטה': 'extras/kriat_shema_al_hamita',
}
MISSING = 'הטקסט חסר במקור של נוסח זה.'


class Node:
    def __init__(s, tag, attrs): s.tag, s.a, s.kids = tag, attrs, []
    cls = property(lambda s: s.a.get('class') or '')
    style = property(lambda s: (s.a.get('style') or '').replace(' ', '').upper())

    def text(s):
        if s.tag in ('style', 'script'): return ''
        return ''.join(k if isinstance(k, str) else '\n' if k.tag == 'br' else k.text() for k in s.kids)


class Tree(HTMLParser):
    VOID = {'br', 'img', 'link', 'input', 'hr', 'meta', 'wbr'}

    def __init__(s, html):
        super().__init__(convert_charrefs=True)
        s.root = Node('root', {}); s.st = [s.root]; s.feed(html)

    def handle_starttag(s, t, a):
        n = Node(t, dict(a)); s.st[-1].kids.append(n)
        if t not in s.VOID: s.st.append(n)

    def handle_endtag(s, t):
        for i in range(len(s.st) - 1, 0, -1):
            if s.st[i].tag == t: del s.st[i:]; return

    def handle_data(s, d): s.st[-1].kids.append(d.replace('\n', ' '))


# label in the text → (tags, until where: line = the end of the line or the next label, box = the
# end of its box or the next day's label, kind, is the label itself shown)
LABELS = {
    'בקיץ:': (['summerTal'], 'line', 'u', False), 'בחורף:': (['winterTal'], 'line', 'w', False),
    'בעשי"ת:': (['ayt'], 'box', 's', False),
    'בחזרת הש"ץ:': (['m_kedusha'], 'box', 't', True),
    'בחזרת הש"ץ, הקהל אומר:': (['m_modim'], 'box', 't', True),
    'בחזרת הש"ץ בתענית ציבור:': (['taanit', 'm_chazara'], 'box', 's', True),
    'בתשעה באב אומרים במקום "תשכון":': (['tishaaBeav'], 'box', 's', True),
    'בתענית ציבור:': (['taanit'], 'box', 's', True),
    'בראש חודש ובחול המועד:': (['or_rh_pesach_sucot'], 'box', 's', False),
    'בראש חודש:': (['rh'], 'line', 's', False), 'בפסח:': (['pesach'], 'line', 's', False), 'בסוכות:': (['sucot'], 'line', 's', False),
    'בחנוכה:': (['chanuka'], 'box', 's', False), 'בפורים:': (['purim'], 'box', 's', False),
}
NAV = {
    'לעשרת ימי תשובה': ['ayt'], 'לשני וחמישי': ['monThuTachanun'], 'לראש חודש': ['rh'], 'לחנוכה': ['chanuka'],
    'לתעניות ולפורים': ['or_taanit_purim'], 'לתענית אסתר': ['ester'], 'בליל ראש חודש': ['rh'], 'במוצאי שבת': ['chonantanu'],
    'ברכת כהנים בתענית ציבור': ['taanit', 'm_kohanim'], 'לשבת ראש חודש': ['rh'],
    # the app can't know them; listed in README.md
    'לבית האבל': None, 'לבית החתן': None,
}
DAYS = {'יום ראשון': 'sun', 'יום שני': 'mon', 'יום שלישי': 'tue', 'יום רביעי': 'wed', 'יום חמישי': 'thu', 'יום ששי': 'fri'}
AMEN = {'(אמן)', 'אמן', 'כן יהי רצון.'}
BLOCK = {'p', 'li', 'dd', 'dt', 'div', 'blockquote', 'pre', 'center', 'ul', 'ol', 'dl'}


class Page:
    def __init__(s, name, html):
        s.name = name; s.segs = []; s.buf = ''; s.kind = 't'; s.tags = []; s.left_out = []; s.dropped = []
        s.label = []            # tags of a label in the text, on top of s.tags
        s.day = []; s.sect = []  # tags of the heading we are under
        s.amidah = False
        s.walk(Tree(html).root)
        s.flush()

    # ---------- writing ----------
    def cond(s, extra=()):
        out = []
        for t in s.sect + s.day + s.tags + s.label + list(extra):
            if t not in out: out.append(t)
        return out

    @staticmethod
    def clean(t):
        t = re.sub('[\u200e\u200f\u034f\u202a-\u202e]', '', t)
        t = re.sub('[ \t\u00a0\u2002\u2003\u2009]+', ' ', t)
        return re.sub(r'\n+', '\n', '\n'.join(l.strip() for l in t.split('\n'))).strip('\n')

    def add(s, kind, text, cond=None):
        t = s.clean(text)
        if t: s.segs.append([kind, s.cond() if cond is None else cond, t])

    def flush(s):
        t = s.clean(s.buf); s.buf = ''
        if not t: return
        if t == '…': return s.add('i', MISSING)
        # words with no vowels are the source's own instructions
        s.add('i' if not NIKUD.search(t) else s.kind, t)

    # ---------- reading ----------
    def kids(s, n):
        for k in n.kids:
            if isinstance(k, str): s.buf += k
            else: s.walk(k)

    def walk(s, n):
        t, c, y = n.tag, n.cls, n.style
        # the space between the two halves of a line
        if 'INLINE-SIZE' in y: s.buf += ' '
        if t in ('style', 'script', 'label', 'input') or 'mw-editsection' in c or c == 'toc' or 'printfooter' in c: return
        if 'COLOR:GRAY' in y: return s.left_out.append(s.clean(n.text()))
        if t == 'br':
            if s.label and s.scope == 'line': s.end_label()
            # after "בראש חודש: …" the sentence of יעלה ויבוא goes on
            if s.scope == 'inner' and s.clean(s.buf): s.flush(); s.label, s.kind = s.outer; s.scope = 'box'
            s.buf += '\n'; return
        if re.fullmatch('h[2-6]', t): return s.heading(int(t[1]), s.clean(n.text()))
        if c.startswith('NavFrame'): return s.nav(n)
        if 'BACKGROUND-COLOR:#F3F6FB' in y and t == 'span': return s.instruction(s.clean(n.text()))
        if 'BACKGROUND-COLOR:#E5E4E2' in y and t == 'span': return s.insert(n)
        if t == 'table': return s.table(n)
        if t == 'small':
            x = s.clean(n.text())
            # the source of a psalm or a passage, over it
            if not s.clean(s.buf) and x and not NIKUD.search(x) and not x.startswith('['):
                s.flush(); return s.add('i', x)
            return s.kids(n)
        if t in BLOCK:
            s.flush()
            box = t == 'div' and 'BACKGROUND-COLOR' in y
            was = (s.kind, s.label, getattr(s, 'scope', ''))
            s.kids(n); s.flush()
            if box or was[1] == []: s.kind, s.label, s.scope = was[0], was[1], was[2]
            return
        s.kids(n)

    def heading(s, level, t):
        s.flush(); s.label = []; s.kind = 't'
        if level == 2:
            s.sect = []; s.day = []
            s.amidah = t in ('עמידה', 'תפילת עמידה')
            if t == 'תחנונים': s.sect = ['minchaTachanun' if s.name.endswith('mincha') else 'shacharitTachanun']
            if t == 'קריאת התורה': s.sect = ['tora']
            if s.amidah: t = 'עמידה'
        else:
            s.day = [DAYS[t]] if t in DAYS else ['or_rh_chanuka_taanit_purim'] if t == 'למועדים' else []
            if s.amidah:
                # the names of the blessings are no headings in the other rites either
                s.dropped.append(t)
                if t == 'ברכת כהנים': s.day = ['m_kohanim']
                return
        s.add('h', t)

    def nav(s, n):
        s.flush()
        head = next(k for k in n.kids if not isinstance(k, str) and k.cls.startswith('NavHead'))
        body = next(k for k in n.kids if not isinstance(k, str) and k.cls.startswith('NavContent'))
        label = s.clean(head.text())
        tags = NAV[label]
        if tags is None: s.dropped.append(label); s.left_out.append(s.clean(body.text())); return
        was = s.tags, s.day
        s.tags = s.tags + tags
        if 'or_rh_chanuka_taanit_purim' in s.day: s.add('i', label)
        else: s.dropped.append(label)
        for k in body.kids:
            if not isinstance(k, str): s.walk(k)
            else: s.buf += k
        s.flush()
        s.tags, s.day = was

    def end_label(s): s.flush(); s.label = []; s.kind = s.under

    under = 't'

    def instruction(s, x):
        so_far = bare(s.clean(s.buf))
        if bare(x) in AMEN or so_far.endswith(('[', '(')): s.buf += x; return
        if so_far.startswith(('יתגדל ויתקדש', 'ברכו את')):
            s.buf += '\n' + x + ' '; return
        if x in LABELS:
            tags, scope, kind, shown = LABELS[x]
            # "בראש חודש:" inside יעלה ויבוא keeps its tag
            if scope == 'line' and s.label and s.scope == 'box':
                s.flush(); s.outer = (s.label, s.kind)
                s.label = s.label + tags; s.kind = kind; s.scope = 'inner'
                return s.dropped.append(x)
            s.flush()
            if scope == 'line' and not s.label: s.under = 't'
            s.label = list(tags); s.scope = scope; s.kind = kind
            if shown: s.add('i', x)
            else: s.dropped.append(x)
            return
        if s.label and s.scope == 'line': s.end_label()
        s.flush(); s.add('i', x)

    scope = ''

    def insert(s, n):
        """The words of עשרת ימי תשובה inside a blessing."""
        x = s.clean(n.text())
        # the label and its words are two spans
        if bare(x) in ('בעשי"ת:', 'בעשרת ימי תשובה:'): s.ins = x; return
        if not s.ins: raise SystemExit('insert without a label: ' + x)
        label, s.ins = s.ins, ''
        if bare(x) in ('כהם', 'ומתפללים ללא יועיל'): s.buf += ' (' + label + ' ' + x + ') '; return
        s.dropped.append(label); s.flush()
        s.add('s', x, s.cond(['ayt']))

    ins = ''

    def table(s, n):
        s.flush()
        rows = []

        def find(k):
            for x in k.kids:
                if isinstance(x, str): continue
                if x.tag == 'tr': rows.append([c for c in x.kids if not isinstance(c, str) and c.tag in ('td', 'th')])
                else: find(x)
        find(n)
        first = [bare(s.clean(r[0].text())) for r in rows if r]
        if first and first[0] == 'אבינו מלכנו':
            s.add('t', '\n'.join(' '.join(s.clean(c.text()) for c in r) for r in rows)); return
        if first and first[0].startswith('אנא בכח'):
            def line(r):
                c = [s.clean(x.text()) for x in r]; c = [x for x in c if x]
                return c[0] + ' (' + c[1] + ')'
            s.add('t', '\n'.join(line(r) for r in rows)); return
        for r in rows:
            for c in r: s.kids(c); s.flush(); s.label = []; s.kind = 't'


# ---------- what is said about single passages ----------
class Rules:
    def __init__(s, page): s.p = page; s.g = page.segs

    def find(s, start, n=None, kind=None):
        ix = [i for i, x in enumerate(s.g) if bare(x[2]).startswith(start) and (kind is None or x[0] == kind)]
        if not ix or n is not None and len(ix) != n: raise SystemExit('%s: "%s" found %d times' % (s.p.name, start, len(ix)))
        return ix

    def tag(s, start, tags, n=1, kind=None):
        for i in s.find(start, n, kind): s.g[i][1] = s.g[i][1] + [t for t in tags if t not in s.g[i][1]]

    def split(s, start, at, tags_after, n=1):
        """[at]: the words the second part begins with; they get [tags_after]."""
        for i in reversed(s.find(start, n)):
            k, c, t = s.g[i]
            b = bare(t); w = b.index(at)
            # the same letter in the text with vowels
            j = m = 0
            while m < w: m += 0 if NIKUD.match(t[j]) else 1; j += 1
            while NIKUD.match(t[j]): j += 1
            s.g[i:i + 1] = [[k, c, t[:j].strip()], [k, c + tags_after, t[j:].strip()]]

    def drop(s, start, n, kind=None):
        for i in reversed([i for i in s.find(start, None, kind) if kind != 'i'][:n]): s.p.dropped.append(s.g[i][2]); del s.g[i]

    def note(s, i, text, tags): s.g.insert(i, ['i', tags, text])


def amidah(r, svc):
    r.tag('ברוך אתה יי, האל הקדוש.', ['noayt'])
    r.split('השיבה שופטינו', 'מלך אוהב צדקה', ['noayt'])
    r.tag('תשכן בתוך ירושלים', ['noTishaaBeav'])


def common(r):
    """קדיש and ברכו: only with ten."""
    for i, x in enumerate(r.g):
        b = bare(x[2])
        if b.startswith('יתגדל ויתקדש'): x[1].append('m_kaddish')
        elif x[0] != 'h' and i and 'm_kaddish' in r.g[i - 1][1] and \
                b.startswith(('על ישראל, ועל רבנן', 'יהא שלמא רבא', 'תתקבל צלותכון', 'קהל וש"ץ:')): x[1].append('m_kaddish')
        elif b.startswith('עשה שלום במרומיו') and 'm_kaddish' in r.g[i - 1][1]: x[1].append('m_kaddish')
        elif b.startswith('ברכו את יי המברך'): x[1].append('m_barchu')
    # the season's words of ברכת השנים go by another date than those of גבורות
    for x in r.g:
        if bare(x[2]).startswith('ברכנו יי אלהינו בכל מעשה ידינו'):
            x[1] = [{'summerTal': 'summerBracha', 'winterTal': 'winterBracha'}.get(t, t) for t in x[1]]


def shacharit(r):
    amidah(r, 'shacharit')
    r.tag('בתשעה באב מדלגים על הברכה הבאה', ['tishaaBeav'], 2)
    a, b = r.find('תחינה לשני', 1)[0], r.find('תחינה לחמישי', 1)[0]
    end = next(i for i in range(b + 1, len(r.g)) if bare(r.g[i][2]).startswith('יי אלהי ישראל'))
    for i in range(a, b): r.g[i][1] = r.g[i][1] + ['mon']
    for i in range(b, end): r.g[i][1] = r.g[i][1] + ['thu']
    # answers of one who knows the rite: no יענך on a day without תחנון, no ציצית and תפילין in the morning
    # of תשעה באב, no תפילין on חול המועד
    r.tag('למנצח', ['lamnatzeach'], 1, 'h')
    r.tag('למנצח מזמור לדוד יענך', ['lamnatzeach'])
    i, j = r.find('למנצח', 1, 'h')[0], r.find('למנצח מזמור לדוד יענך', 1)[0]
    for x in r.g[i + 1:j]: x[1] = x[1] + ['lamnatzeach']
    i = r.find('ברכות ציצית ותפילין', 1, 'h')[0]
    r.g[i][1] = r.g[i][1] + ['noTishaaBeav', 'noCholHamoed']
    r.g.insert(i, ['h', ['noTishaaBeav', 'cholHamoed'], 'ברכת ציצית'])
    r.tag('ברוך אתה יי אלהינו מלך העולם, אשר קדשנו במצותיו וצונו להתעטף בציצית', ['noTishaaBeav'])
    for x in ('וצונו להניח תפלין', 'וצונו על מצות תפלין'):
        r.tag('ברוך אתה יי אלהינו מלך העולם, אשר קדשנו במצותיו, ' + x, ['noTishaaBeav', 'noCholHamoed'])
    r.note(r.find('חצי קדיש', None, 'h')[-1], 'כאן אומרים הלל. ' + MISSING, ['hallel'])
    r.note(len(r.g), 'תפילת מוסף חסרה במקור של נוסח זה.', ['musaf'])


def mincha(r): amidah(r, 'mincha')


def arvit(r):
    amidah(r, 'arvit')
    # a public fast begins in the morning, but the source has עננו here too: shown with its label
    for i, x in enumerate(r.g): x[1] = ['or_17tammuz_10tevet_gedalya_ester_tishaaBeav' if t == 'taanit' else t for t in x[1]]
    # "ויש חותמים" is about its first line only
    r.split('ברוך שומר עמו ישראל לעד', 'ברוך יי לעולם, אמן ואמן', [])
    r.g[r.find('ואתה הבדלת', 1)[0]][0] = 's'
    r.note(r.find('מזמורים', 1, 'h')[0], 'ספירת העומר: הברכה והסדר חסרים במקור של נוסח זה.', ['omer'])


def split_song(r):
    i = r.find('א שיר השירים', 1)[0]
    k, c, t = r.g[i]
    parts = re.split('(?:^| )(?=[א-ח] [א-ת][\u05b0-\u05c7])', t)
    parts = [x for x in parts if x]
    assert len(parts) == 8, len(parts)
    r.g[i:i + 1] = [[k, c, x] for x in parts]


def kabbalat(r):
    split_song(r)
    r.g.append(['h', [], 'ערבית של שבת'])
    r.g.append(['i', [], 'תפילת ערבית של שבת חסרה במקור של נוסח זה.'])


def shabbat(r):
    r.tag('בתשעה באב מדלגים על הברכה הבאה', ['tishaaBeav'], None)
    # "…" twice at the end: the rest of the prayer
    assert [x[2] for x in r.g[-2:]] == [MISSING] * 2
    r.g[-2:] = [['i', [], 'מכאן והלאה תפילת שחרית של שבת חסרה במקור של נוסח זה.']]


def birkat(r):
    # the name of the page, and what it says about its sources (in README.md)
    r.drop('ברכת המזון בלדי', 1, 'h'); r.drop('ברכת המזון בלאדי הוא נוסח', 1); r.drop('קישורים', 1); r.drop('ברכת המזון בלדי.', 1)
    r.g[r.find('(חסר)', 1)[0]][2] = MISSING
    for start, tags, last in (('לחנוכה', ['chanuka'], 'על הנסים'), ('בשבת קודש מוסיפים', [], 'אלהינו ואלהי אבתינו. רצה'),
                              ('בראש חודש ובמועדים', ['yaale'], 'לרחם בו עלינו')):
        a, b = r.find(start, 1, 'h')[0], r.find(last, 1)[0]
        r.g[a][0] = 'i'
        for x in r.g[a:b + 1]: x[1] = x[1] + tags
        for x in r.g[a + 1:b + 1]: x[0] = 's'
    r.note(r.find('ועל כלם יי אלהינו אנו מודים', 1)[0], 'על הנסים של פורים: ' + MISSING, ['purim'])


def levana(r): r.g[r.find('אומרים זה לזה', 1)[0]][0] = 'i'


def candles(r): r.drop('הדלקת נרות חנוכה', 1, 'h')


def shema(r): r.drop('קריאת שמע שעל המיטה', 1, 'h')


RULES = {'extras/birkat_hamazon': birkat, 'extras/kiddush_levana': levana, 'extras/hadlakat_ner_chanukah': candles,
         'extras/kriat_shema_al_hamita': shema, 'weekday/shacharit': shacharit, 'weekday/mincha': mincha, 'weekday/arvit': arvit, 'shabbat/maariv': kabbalat, 'shabbat/shacharit': shabbat}


def main():
    src, out = sys.argv[1:3]
    D = {d['parse']['title']: d['parse'] for d in json.load(open(src, encoding='utf-8'))}
    log = []

    def write(name, segs):
        f = os.path.join(out, name + '.txt'); os.makedirs(os.path.dirname(f), exist_ok=True)
        with open(f, 'w', encoding='utf-8') as w:
            for k, c, t in segs:
                assert '\t' not in t and t.strip(), t
                w.write(k + ','.join(c) + '\t' + t.replace('\n', LS) + '\n')
    for title, name in PAGES.items():
        p = Page(name, D[title]['text'])
        r = Rules(p); common(r)
        if name in RULES: RULES[name](r)
        write(name, r.g)
        if name == 'weekday/shacharit':
            # two of the extra prayers are printed only here
            i = r.find('אשר יצר', 1, 'h')[0]; write('extras/asher_yatzar', [r.g[i + 1]])
            i = r.find('אבינו מלכנו חטאנו לפניך', 1)[0]; write('extras/avinu_malkenu', [['t', [], r.g[i][2]]])
        log.append('%s\t%s\t%d' % (name, title, D[title]['revid']))
        if '-v' in sys.argv: print(name, len(r.g), 'labels turned into rules:', sorted(set(p.dropped)))
    open(os.path.join(out, 'SOURCES.txt'), 'w', encoding='utf-8').write('\n'.join(log) + '\n')


if __name__ == '__main__': main()
