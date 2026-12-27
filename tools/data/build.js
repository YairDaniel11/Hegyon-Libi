// Builds the app's data from the Siduron plugin for Otzaria (Y-PLONI/siduron_plugin):
//   out/texts/<kind>/<nusach>/<id>.txt  prayer texts, one segment a line (see Corpus.kt)
//   out/verses.txt                       the verses in them, with te'amim (see Teamim.kt)
//   out/omer.json                        the Omer corpus (templates, used by Assembler.kt)
//   out/extras.txt                       the list of extra prayers (id, title, category, nusachim, those of them with sections)
//   out/flags.bin                        the day flags of every date in range (Calendar.kt)
//   golden/                              what the plugin itself shows for sample days,
//                                        compared with the app's engine in the unit tests
// Usage: node tools/data/build.js <siduron dir> <out dir> <golden dir>
'use strict';
const fs = require('fs'), path = require('path'), vm = require('vm');
const [SRC, OUT, GOLD] = process.argv.slice(2).map(p => path.resolve(p));

// ---------- load the plugin's scripts in one context, as its page does ----------
const ctx = { console, Promise, setTimeout, clearTimeout };
ctx.window = ctx; ctx.self = ctx; ctx.globalThis = ctx;
vm.createContext(ctx);
// Mistakes of the plugin that the app does not repeat (Services.kt), mended here before it runs,
// so that the golden files are what it should show:
const FIXES = { 'js/calendar.js': [
  // מנחה of ערב שבת has no תחנון: the plugin left it out only on days with none in שחרית too.
  ["if (f.has(DF.erevShavuot)) skipMinchaOnly = true;",
    "if (f.has(DF.erevShavuot) || f.has(DF.dayFriday)) skipMinchaOnly = true;"],
  // The same מנחה before a day that has none, as the user of the app asked: ערב ראש חודש, ערב תשעה באב …
  // Not before ערב יום כיפור, and not before תענית אסתר, which is not such a day (the plugin has it as one).
  ["if (f.has(DF.skipTachanun)) f.add(DF.skipLamenatzeach);",
    `if (f.has(DF.skipTachanun)) f.add(DF.skipLamenatzeach);
    if (!ctx.eve && !f.has(DF.shabbat) && !f.has(DF.skipTachanunMincha)) {
      var tomorrow = new Date(date.getTime()); tomorrow.setDate(tomorrow.getDate() + 1);
      var next = flagsFor(tomorrow, Object.assign({}, ctx, { eve: true })).flags;
      if (next.indexOf(DF.skipTachanun) >= 0 && next.indexOf(DF.erevYomKippur) < 0 && next.indexOf(DF.fastEsther) < 0)
        f.add(DF.skipTachanunMincha);
    }`],
  // ערב פסח had the flags of פסח itself: יעלה ויבוא, מוסף and the prayers of יום טוב in place of a weekday's.
  ["{ f.add(DF.pesach); f.add(DF.erevPesach); }", "{ f.add(DF.erevPesach); }"],
  // For 'leap' below: the whole of a leap year. The other flag is from ראש חודש חשוון to ראש חודש ניסן,
  // where a ראש חודש on the 30th is of the month after it.
  ["if (!c.isLeap) return;", "if (!c.isLeap) return;\n    f.add('leap_year');"],
  ["if (leapMonths.indexOf(c.month) >= 0) f.add(DF.leapKeferatPashay);",
    "if (c.month === M.TISHREI ? c.day === 30 : leapMonths.indexOf(c.month) >= 0 && !(c.month === M.NISAN && c.day === 30)) f.add(DF.leapKeferatPashay);"],
], 'js/services.js': [
  // Without a minyan, a title whose words were all left out, and with no note in their place, is left out too.
  ["    var plan = { drop: drop, note: note };",
    `    for (i = 0; i < segs.length;) {
      if (segs[i].kind !== 'header') { i++; continue; }
      var end = i + 1, all = true;
      for (; end < segs.length && segs[end].kind !== 'header'; end++) if (!drop[end] || note[end] != null) all = false;
      if (!drop[i] && end > i + 1 && all) drop[i] = true;
      i = end;
    }
    var plan = { drop: drop, note: note };`],
  // בורא מאורי האש was left out of הבדלה, and shown on the night of any תשעה באב. When that is מוצאי שבת
  // it is before איכה, once: not again after the קינות, and not in הבדלה.
  ["case 'tishaaBeav': case 'tishaaBeavFire': case 'fire': return has('tisha_beav');",
    "case 'tishaaBeav': return has('tisha_beav');\n      case 'tishaaBeavFire': return false;\n      case 'fire': return !has('tisha_beav');"],
  ["case 'noChonantanu':", "case 'yachid': return !has('with_minyan');\n      case 'noChonantanu':"],
  // ולכפרת פשע in מוסף of ראש חודש never showed.
  ["case 'leap': return false;", "case 'leap': return has('leap_year');"],
  ["case 'kaparatPasha': case 'leap_keferat_pashay': return false;", "case 'kaparatPasha': case 'leap_keferat_pashay': return has('leap_keferat_pashay');"],
  // Hiding אבינו מלכנו also hid what the source has after it with no heading: נפילת אפיים, שומר ישראל, a קדיש.
  ["while (j < segs.length && segs[j].kind !== 'header') j++;",
    "while (j < segs.length && segs[j].kind !== 'header' && /^(?:אבינו מלכנו|מכאן אומרים|עד כאן)/.test(plain(segs[j].text))) j++;"],
  // ויהי נעם and ואתה קדוש of מוצאי שבת showed on every night. תשעה באב and פורים have their own ואתה קדוש.
  ["case 'kadosh': case 'em_kadosh': return true;",
    "case 'kadosh': case 'em_kadosh': return has('motzaei_shabbat') && !has('tisha_beav');"],
  ['if (!evalTag(cond[i], has)) return false;\n',
    "if (!evalTag(cond[i], has)) return false;\n    if (/(^|,)(em_)?kadosh(,|$)/.test((cond || []).join()) && cond.indexOf('sun') < 0 && has('purim')) return false;\n"],
] };
function load(f) {
  let code = fs.readFileSync(path.join(SRC, f), 'utf8').replace(/\r\n/g, '\n');
  for (const [from, to] of FIXES[f] || []) {
    if (code.split(from).length !== 2) throw new Error(`${f}: no single place for the fix of: ${from}`);
    code = code.replace(from, () => to);
  }
  vm.runInContext(code, ctx, { filename: f });
}
const chunks = {};
ctx.SiduronData = { register: (k, v) => { chunks[k] = v; }, has: k => !!chunks[k], loaded: () => true, retain() {} };
load('vendor/hebcal.js');
for (const f of ['js/calendar.js', 'js/assembler.js', 'js/render.js', 'js/services.js', 'js/extras.js']) load(f);
(function walk(d) {
  for (const f of fs.readdirSync(path.join(SRC, d))) {
    const p = path.join(d, f);
    if (fs.statSync(path.join(SRC, p)).isDirectory()) walk(p); else if (p.endsWith('.js')) load(p);
  }
})('data/chunks');
load('data/catalog.js');
console.log('marks: %d changed, %d dropped', ...require('./marks.js').cleanMarks(chunks));
require('./breaks.js').addBreaks(chunks);
// קבלת שבת has a page of its own, in every rite as its ערבית of שבת has it. In אשכנז it is only there,
// and ערבית begins with ברכו, as the user of the app asked.
{
  const bare = s => String(s.text).replace(/<[^>]*>|[\u0591-\u05C7]/g, '').trim();
  const split = (segs, first) => {
    const i = segs.findIndex(s => s.kind === 'header' && bare(s) === first);
    if (i <= 0) throw new Error('קבלת שבת: no ' + first);
    return i;
  };
  // The titles of its parts in אשכנז, in the text and in the list of sections, as the user of the app
  // wrote them: the source's one, and after it the one to show. A second line is written small, under it.
  const TITLES = {
    'תהילים צה': "לכו נרננה\nפרק צה",
    'תהילים צו': "שירו לה' שיר חדש\nפרק צו",
    'תהילים צז': "ה' מלך תגל הארץ\nפרק צז",
    'תהילים צח': "מזמור שירו לה' שיר חדש\nפרק צח",
    'תהילים צט': "ה' מלך ירגזו עמים\nפרק צט",
    'תהילים כט': "מזמור לדוד\nפרק כט",
    'תהילים צב': "מזמור שיר ליום השבת\nפרק צב",
    'תהילים צג': "ה' מלך גאות לבש\nפרק צג",
    'קדיש יתום': "קדיש",
  };
  const NIGHT = { ashkenaz: 'ברכו', sfard: 'ברכו', edot_mizrach: 'תפילת ערבית של שבת' };
  for (const [n, first] of Object.entries(NIGHT)) {
    const k = `shabbat/${n}/maariv`, i = split(chunks[k], first);
    chunks[`extras/kabbalat_shabbat/${n}`] = chunks[k].slice(0, i);
    if (n === 'ashkenaz') chunks[k] = chunks[k].slice(i);
  }
  const own = chunks['extras/kabbalat_shabbat/ashkenaz'];
  for (const [from, to] of Object.entries(TITLES)) {
    const s = own.filter(x => x.kind === 'header' && bare(x) === from);
    if (s.length !== 1) throw new Error('קבלת שבת: no single ' + from);
    own[own.indexOf(s[0])] = { ...s[0], text: to };
  }
  ctx.SIDURON_CATALOG.extras.items.push({ id: 'kabbalat_shabbat', title: 'קבלת שבת', category: 'תפילות', nusachim: ['ashkenaz', 'sfard', 'edot_mizrach'] });
  // ויתן לך of מוצאי שבת is after everything, as the user of the app asked: in ספרד it is there in the source,
  // and in אשכנז it was before עלינו לשבח. The other rites have none in the source.
  for (const n of ['ashkenaz', 'sfard']) {
    const night = chunks[`weekday/${n}/arvit`], i = night.findIndex(s => s.kind === 'header' && bare(s) === 'ויתן לך');
    let j = i + 1;
    while (j < night.length && night[j].kind !== 'header') j++;
    if (i < 0 || !night.slice(i, j).every(s => (s.cond || []).join() === 'sun')) throw new Error('ויתן לך of ' + n);
    night.push(...night.splice(i, j - i));
  }
  // אל מלך נאמן before שמע is of one who prays alone: it has a tag of its own, and with a minyan it is not shown.
  {
    let n = 0;
    for (const [k, segs] of Object.entries(chunks)) {
      if (!/^(weekday|shabbat|yomtov)\//.test(k)) continue;
      for (let i = 0; i < segs.length; i++) {
        if (segs[i].kind === 'header' || !/^(יחיד אומר:? ?)?אל מלך נאמן[:.]$/.test(bare(segs[i]))) continue;
        segs[i] = { ...segs[i], cond: (segs[i].cond || []).concat('yachid') };
        n++;
        const before = segs[i - 1], said = String(before.text).split(/\r?\n/);
        if (before.kind !== 'instruction' || bare({ text: said[said.length - 1] }) !== 'יחיד אומר:') continue;
        const label = { ...before, text: said.pop(), cond: (before.cond || []).concat('yachid') };
        const rest = said.join('\n').trim();
        segs.splice(i - 1, 1, ...(rest ? [{ ...before, text: rest }] : []), label);
        if (rest) i++;
      }
    }
    if (n !== 12) throw new Error(`אל מלך נאמן: ${n} places`);
  }
  // מנחה of אשכנז: the title תחנון was before אבינו מלכנו, so on days that have it, תחנון itself was under
  // the title of אבינו מלכנו. As in שחרית, the title and its notes are after it.
  {
    const day = chunks['weekday/ashkenaz/mincha'];
    const i = day.findIndex(s => s.kind === 'header' && bare(s) === 'תחנון');
    let j = i + 1;
    while (j < day.length && day[j].kind !== 'header') j++;
    let k = j;
    while (k < day.length && /^(אבינו מלכנו|מכאן אומרים|עד כאן)/.test(bare(day[k]))) k++;
    if (i < 0 || day.slice(i + 1, j).some(s => s.kind !== 'instruction') || k === j || bare(day[k]) !== 'נפילת אפיים')
      throw new Error('תחנון of מנחה, אשכנז');
    day.splice(i, k - i, ...day.slice(j, k), ...day.slice(i, j));
  }
  // each קינה is a section of its own; in the source its name is only an instruction
  // (on their page, and in ערבית of the night)
  for (const k of ['extras/kinot_tisha_beav/ashkenaz', 'weekday/ashkenaz/arvit', 'weekday/sfard/arvit']) {
  const kinot = [];
  let n = 0;
  for (const s of chunks[k]) {
    const names = s.kind === 'instruction' ? String(s.text).split(/\r?\n/).map(x => x.trim()).filter(x => x) : [];
    const at = names.findIndex(x => /^קינה .['׳]$/.test(bare({ text: x })));
    if (at < 0) { kinot.push(s); continue; }
    // with no geresh: "קינה ה'" would be read as the Name
    n++;
    kinot.push({ ...s, kind: 'header', text: names[at].replace(/['׳]$/, '') });
    if (at + 1 < names.length) kinot.push({ ...s, text: names.slice(at + 1).join('\n') });
  }
  if (n !== 5) throw new Error(`${k}: ${n} קינות`);
  chunks[k] = kinot;
  }
}
// the globals the plugin's loader would fill
const put = (glob, key, v) => { const g = ctx[glob] || (ctx[glob] = {}); g[key] = v; };
for (const [k, v] of Object.entries(chunks)) {
  const p = k.split('/');
  if (p[0] === 'weekday') (ctx.SIDURON_SERVICES ||= {})[p[1]] = Object.assign(ctx.SIDURON_SERVICES?.[p[1]] || {}, { [p[2]]: v });
  else if (p[0] === 'shabbat') (ctx.SIDURON_SHABBAT ||= {})[p[1]] = Object.assign(ctx.SIDURON_SHABBAT?.[p[1]] || {}, { [p[2]]: v });
  else if (p[0] === 'yomtov') (ctx.SIDURON_YOMTOV ||= {})[p[1]] = Object.assign(ctx.SIDURON_YOMTOV?.[p[1]] || {}, { [p[2]]: v });
  else if (p[0] === 'slichot') (ctx.SIDURON_SLICHOT ||= {})[p[1]] = Object.assign(ctx.SIDURON_SLICHOT?.[p[1]] || {}, { [p[2]]: v });
  else if (p[0] === 'extras') (ctx.SIDURON_EXTRA_TEXT ||= {})[p[1]] = Object.assign(ctx.SIDURON_EXTRA_TEXT?.[p[1]] || {}, { [p[2]]: v });
  else if (p[0] === 'bahab') put('SIDURON_BAHAB', p[1], v);
  else if (k === 'omer') ctx.SIDURON_OMER = v;
}
// dates must come from the plugin's own realm (hebcal checks instanceof Date)
const mkDate = vm.runInContext('(function (y, m, d) { return new Date(y, m, d, 12); })', ctx);
// The Yemenite rite (בלדי), from Hebrew Wikisource: tools/data/baladi/README.md. It is not in the
// plugin, so it is kept apart from its chunks: the golden files are only what the plugin shows.
const BALADI = 'teiman_baladi', baladi = {};
(function walk(d) {
  const root = path.join(__dirname, 'baladi/texts');
  for (const f of fs.readdirSync(path.join(root, d)).sort()) {
    const p = path.join(d, f);
    if (fs.statSync(path.join(root, p)).isDirectory()) { walk(p); continue; }
    if (!d) continue;
    const kinds = { h: 'header', i: 'instruction', s: 'special', w: 'winter', u: 'summer', t: 'text' };
    const id = f.replace(/\.txt$/, '');
    baladi[d === 'extras' ? `extras/${id}/${BALADI}` : `${d}/${BALADI}/${id}`] =
      fs.readFileSync(path.join(root, p), 'utf8').split('\n').filter(l => l).map(l => {
        const [head, text] = l.split('\t');
        return { kind: kinds[head[0]], cond: head.slice(1).split(',').filter(t => t), text: text.replace(/\u2028/g, '\n') };
      });
  }
})('');

// What Wikisource lacks, from the תכלאל of "אור ההלכה", by its permission: tools/data/tichlal/README.md.
// weekday/x.y.txt goes into the prayer weekday/x, in the place where the source says that y is missing.
{
  const root = path.join(__dirname, 'tichlal/texts');
  const kinds = { h: 'header', i: 'instruction', s: 'special', w: 'winter', u: 'summer', t: 'text' };
  const read = p => fs.readFileSync(path.join(root, p + '.txt'), 'utf8').split('\n').filter(l => l).map(l => {
    const [head, text] = l.split('\t');
    return { kind: kinds[head[0]], cond: head.slice(1).split(',').filter(t => t), text };
  });
  const tagged = (s, t) => ({ ...s, cond: s.cond.concat(t) });
  const at = (segs, kind, cond, text) => {
    const ix = segs.map((s, i) => i).filter(i => segs[i].kind === kind && segs[i].cond.join() === cond && segs[i].text.startsWith(text));
    if (ix.length !== 1) throw new Error(`tichlal: ${ix.length} places for ${text}`);
    return ix[0];
  };
  const day = baladi[`weekday/${BALADI}/shacharit`], night = baladi[`weekday/${BALADI}/arvit`], meal = baladi[`extras/birkat_hamazon/${BALADI}`];
  let i = at(day, 'header', '', 'קדיש תתקבל');
  const titkabal = day.slice(i, i + 5);
  if (day[i + 5].text !== 'פטום הקטורת') throw new Error('tichlal: קדיש תתקבל');
  day.splice(i, 0, ...read('weekday/shacharit.musaf'));
  day.splice(at(day, 'instruction', 'musaf', 'תפילת מוסף חסרה'), 1);
  i = at(day, 'header', 'tora', 'קריאת התורה');
  if (!day[i + 1].text.startsWith('הטקסט חסר')) throw new Error('tichlal: קריאת התורה');
  day.splice(i, 2, ...read('weekday/shacharit.tora'));
  i = at(day, 'instruction', 'hallel', 'כאן אומרים הלל');
  if (day[i + 1].text !== 'חצי קדיש') throw new Error('tichlal: הלל');
  // on ראש חודש the הלל ends with קדיש תתקבל, and there is no חצי קדיש in this place
  day.splice(i, 3, ...read('weekday/shacharit.hallel'), ...titkabal.map(s => tagged(s, 'rh')),
    tagged(day[i + 1], 'noRh'), tagged(day[i + 2], 'noRh'));
  i = at(night, 'instruction', 'omer', 'ספירת העומר');
  // Services.renderPartial puts the page of the night here
  night[i] = { kind: 'instruction', cond: ['omer'], text: 'כאן סופרים את העומר. הברכה והספירה של הלילה בדף "ספירת העומר".' };
  night.splice(i, 0, ...read('weekday/arvit.motzash'));
  meal.splice(at(meal, 'instruction', 'purim', 'על הנסים של פורים'), 1, ...read('extras/birkat_hamazon.purim'));
  for (const x of ['havdala', 'tefilat_haderech', 'borei_nefashot', 'brit_milah', 'kinot_tisha_beav']) {
    if (baladi[`extras/${x}/${BALADI}`]) throw new Error('tichlal: ' + x);
    baladi[`extras/${x}/${BALADI}`] = read('extras/' + x);
  }
  for (let d = 1; d <= 49; d++) baladi[`omer/${BALADI}/${d}`] = read('omer/' + d);
}
{
  const night = baladi[`shabbat/${BALADI}/maariv`], i = night.findIndex(s => s.kind === 'header' && s.text.startsWith('ערבית של שבת'));
  if (i <= 0) throw new Error('קבלת שבת: ' + BALADI);
  baladi[`extras/kabbalat_shabbat/${BALADI}`] = night.slice(0, i);
}
// ספירת העומר: the plugin assembles it from templates (js/assembler.js + js/render.js) and it
// depends only on the day and the nusach, so each of the 49 days is written out ready to show.
const omer49 = {};
{
  const A = ctx.SiduronAssembler;
  for (const nusach of ['ashkenaz', 'sfard', 'edot_mizrach']) for (let d = 1; d <= 49; d++) {
    const segs = A.assemble('sefirat_haomer_' + nusach, { nusach }, { flags: [], omerDay: d });
    const out = [];
    for (const sg of segs) {
      if (sg.groupId) throw new Error('omer: groups are not expected');
      const lbl = A.label(sg.id), body = (sg.resolvedText || '').trim();
      if (sg.optional) {
        if (body) { out.push({ kind: 'instruction', text: (lbl || 'תוספת') + ' (רשות)' }); out.push({ kind: 'text', text: body }); }
        continue;
      }
      if (lbl) out.push({ kind: 'header', text: lbl });
      if (body) out.push({ kind: 'text', text: body });
    }
    (omer49[nusach] ||= {})[d] = out;
  }
}
// נוסח הגר"א, from the texts of אשכנז as they are now: tools/data/hagra.js. It too is not in the plugin.
const HAGRA = require('./hagra.js');
const hagra = HAGRA.make(chunks, omer49.ashkenaz, (() => {
  const s = chunks['weekday/sfard/arvit'].filter(x => /^למנצח על אילת השחר/.test(String(x.text).replace(/[\u0591-\u05C7]/g, '')));
  if (s.length !== 1) throw new Error('psalm 22');
  return s[0].text;
})());
const S = ctx.SiduronServices, C = ctx.SiduronCalendar, E = ctx.SiduronExtras;

function mkdir(p) { fs.mkdirSync(p, { recursive: true }); }
mkdir(OUT); mkdir(GOLD);

// ---------- texts ----------
const T = require('./teamim/teamim.js');
const VERSES = T.load(path.join(__dirname, 'teamim/tanakh.txt'));
const refsIn = f => new Set(fs.readFileSync(path.join(__dirname, f), 'utf8').split('\n').filter(l => l && l[0] !== '#'));
const SIDDUR_EDOT = refsIn('teamim/siddur-edot.txt');
const SHEMA = /^(דברים\|6\|[4-9]|דברים\|11\|(1[3-9]|2[01])|במדבר\|15\|(3[7-9]|4[01]))$/;
// read from a scroll or a book with te'amim, in every nusach
const READING = /^(קריאת התורה|סדר קריאת התורה|הפטרה|מגילת|תיקון רחל|תיקון לאה)/;
const plainHeb = t => t.replace(/[\u0591-\u05BD\u05BF-\u05C7]/g, '').trim();
const nVerses = [0, 0];
// verses in which נוסח הגר"א has another vowel: lines of their own after all the others
const hagraVerses = new Map();
const verseId = (key, v) => {
  const own = key.split('/').includes(HAGRA.NAME) ? HAGRA.verse(v.text) : null;
  if (own == null) return v.id;
  if (own.length !== v.text.length) throw new Error('hagra: the verse ' + v.ref);
  if (!hagraVerses.has(v.id)) hagraVerses.set(v.id, { id: VERSES.verses.length + hagraVerses.size, text: own });
  return hagraVerses.get(v.id).id;
};
/**
 * Where a segment has verses, for the app to show them with te'amim (Teamim.kt):
 * "<from>,<to>,<verse>[,<from in the verse>,<to in the verse>]" for each, separated by ";",
 * where <verse> is a line of verses.txt; "*" before those that are shown also in the usual mode:
 * קריאת שמע, Torah and haftara readings, the megillot and תיקון חצות, and in עדות המזרח every
 * passage that Otzaria's siddur has with te'amim.
 */
function teamimOf(key, header, s) {
  if (s.kind === 'header' || s.kind === 'instruction') return '';
  const text = String(s.text || '').replace(/\r\n/g, '\n');
  const ps = T.patches(VERSES, text);
  if (!ps.length) return '';
  let usual = p => SHEMA.test(p.verse.ref);
  if (READING.test(plainHeb(header)) || /^extras\/(megillat|tikkun_chatzot)/.test(key)) usual = () => true;
  else if (/(^|\/)edot_mizrach(\/|$)/.test(key) && ps.filter(p => SIDDUR_EDOT.has(p.verse.ref)).length * 2 >= ps.length) usual = () => true;
  nVerses[0] += ps.length;
  nVerses[1] += ps.filter(usual).length;
  return ps.map(p => (usual(p) ? '*' : '') + [p.from, p.to, verseId(key, p.verse)]
    .concat(p.vf > 0 || p.vt < p.verse.text.length ? [p.vf, p.vt] : []).join(',')).join(';');
}
const KIND = { header: 'h', instruction: 'i', special: 's', winter: 'w', summer: 'u', text: 't' };
const LS = '\u2028';
let nSegs = 0;
function writeSegs(file, segs) {
  const key = path.relative(path.join(OUT, 'texts'), file).replace(/\.txt$/, '');
  let header = '';
  const lines = segs.map(s => {
    if (s.kind === 'header') header = String(s.text);
    const k = KIND[s.kind];
    if (!k) throw new Error('unknown kind ' + s.kind + ' in ' + file);
    const t = String(s.text == null ? '' : s.text);
    if (t.includes(LS) || t.includes('\t')) throw new Error('separator inside text in ' + file);
    for (const c of s.cond || []) if (!/^[A-Za-z0-9_]+$/.test(c)) throw new Error('bad tag ' + c);
    nSegs++;
    const enc = x => x.replace(/\r?\n/g, LS);
    const marks = teamimOf(key, header, s);
    return k + (s.cond || []).join(',') + '\t' + enc(t) + (marks ? '\t' + marks : '');
  });
  mkdir(path.dirname(file));
  fs.writeFileSync(file, lines.join('\n') + '\n');
}
for (const [k, v] of Object.entries(chunks).concat(Object.entries(baladi), Object.entries(hagra))) {
  if (k === 'omer' || k === 'fallback') continue;
  writeSegs(path.join(OUT, 'texts', k + '.txt'), v);
}
for (const [nusach, days] of Object.entries(omer49)) for (const [d, segs] of Object.entries(days))
  writeSegs(path.join(OUT, 'texts', 'omer', nusach, d + '.txt'), segs);
fs.writeFileSync(path.join(OUT, 'verses.txt'), VERSES.verses.map(v => v.text).concat([...hagraVerses.values()].map(v => v.text)).join('\n') + '\n');
const items = ctx.SIDURON_CATALOG.extras.items;
// more than one section: a heading after the beginning
const parted = k => (chunks[k] || baladi[k] || hagra[k] || []).some((s, i) => i > 0 && s.kind === 'header');
fs.writeFileSync(path.join(OUT, 'extras.txt'),
  items.map(it => [it.id, it.title, it.category, it.nusachim.concat([[BALADI, baladi], [HAGRA.NAME, hagra]].filter(([n, t]) => t[`extras/${it.id}/${n}`]).map(([n]) => n))])
    .map(([id, title, category, nus]) => [id, title, category, nus.join(','), nus.filter(n => parted('extras/' + id + '/' + n)).join(',')].join('\t')).join('\n') + '\n');

// ---------- flags ----------
// Every date from START for DAYS days, in Israel and abroad, with a man's profile, with a
// minyan, purim on the 14th and a nusach other than עדות המזרח. The app adds the profile
// flags itself; the few days where the other choices change anything are listed as exceptions.
const START = Date.UTC(2025, 0, 1), DAYS = Math.round((Date.UTC(2061, 0, 1) - START) / 864e5);
function dateAt(i) { const d = new Date(START + i * 864e5); return mkDate(d.getUTCFullYear(), d.getUTCMonth(), d.getUTCDate()); }
const PROFILE = new Set(['gender_male', 'gender_female', 'in_israel', 'not_in_israel', 'with_minyan']);
const names = [], nameIx = {}, sets = [], setIx = {};
function nameId(n) { if (!(n in nameIx)) { nameIx[n] = names.length; names.push(n); } return nameIx[n]; }
function setId(flags) {
  const ids = flags.filter(f => !PROFILE.has(f)).map(nameId).sort((a, b) => a - b);
  const key = ids.join(',');
  if (!(key in setIx)) { setIx[key] = sets.length; sets.push(ids); }
  return setIx[key];
}
const VARIANTS = [
  { purimDate: 'fifteenth', nusach: 'sfard' },
  { purimDate: 'both', nusach: 'sfard' },
  { purimDate: 'fourteenth', nusach: 'edot_mizrach' },
  { purimDate: 'fifteenth', nusach: 'edot_mizrach' },
  { purimDate: 'both', nusach: 'edot_mizrach' },
];
const base = [[], []], omer = new Uint8Array(DAYS), exceptions = [];
for (let i = 0; i < DAYS; i++) {
  const date = dateAt(i);
  for (const il of [0, 1]) {
    const c = { nusach: 'sfard', gender: 'male', isInIsrael: !!il, withMinyan: true, purimDate: 'fourteenth' };
    const r = C.flagsFor(date, c);
    const b = setId(r.flags);
    base[il].push(b);
    if (il === 1) omer[i] = r.omerDay || 0;
    else if ((r.omerDay || 0) !== omer[i] && omer[i]) throw new Error('omer differs by place');
    if (il === 0 && r.omerDay) omer[i] = r.omerDay;
    VARIANTS.forEach((v, vi) => {
      const s = setId(C.flagsFor(date, Object.assign({}, c, v)).flags);
      if (s !== b) exceptions.push([vi + 1, il, i, s]);
    });
  }
}
// big-endian, read with DataInputStream
const parts = [];
function u8(v) { const b = Buffer.alloc(1); b.writeUInt8(v); parts.push(b); }
function u16(v) { const b = Buffer.alloc(2); b.writeUInt16BE(v); parts.push(b); }
function i32(v) { const b = Buffer.alloc(4); b.writeInt32BE(v); parts.push(b); }
function str(s) { const b = Buffer.from(s, 'utf8'); u16(b.length); parts.push(b); }
i32(0x464C4731); // "FLG1"
const d0 = new Date(START); i32(d0.getUTCFullYear()); u8(d0.getUTCMonth() + 1); u8(d0.getUTCDate());
i32(DAYS);
u16(names.length); names.forEach(str);
u16(sets.length); sets.forEach(s => { u16(s.length); s.forEach(u16); });
for (const il of [0, 1]) base[il].forEach(u16);
parts.push(Buffer.from(omer));
i32(exceptions.length); exceptions.forEach(([v, il, i, s]) => { u8(v); u8(il); i32(i); u16(s); });
fs.writeFileSync(path.join(OUT, 'flags.bin'), Buffer.concat(parts));

// ---------- golden: what the plugin shows ----------
// One line per element, in order: H|I|S|P|N <text>. N = the note on what is said only with a minyan.
function decode(s) { return s.replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&amp;/g, '&'); }
// renderSegs joins its elements with "\n" and no element holds a newline, so each line of
// the html is one element.
function canon(html) {
  if (!html) return [];
  const lines = h => (h.match(/<div class="s-line">[\s\S]*?<\/div>/g) || []).map(x => x.slice(20, -6));
  const clean = h => decode(h.replace(/<span class="s-firstword">([\s\S]*?)<\/span>/g, '$1')).trim();
  return html.split('\n').map(el => {
    let m;
    if ((m = /^<h3 class="s-section" id="[^"]*">([\s\S]*)<\/h3>$/.exec(el))) return 'H ' + clean(m[1]);
    if ((m = /^<div class="s-minyan-note">([\s\S]*)<\/div>$/.exec(el))) return 'N ' + clean(m[1]);
    if (el.startsWith('<div class="s-instruction">')) return 'I ' + lines(el).map(clean).join(LS);
    if (el.startsWith('<div class="s-special">')) return 'S ' + lines(el).map(clean).join(LS);
    if ((m = /^<div class="s-seg s-line">([\s\S]*)<\/div>$/.exec(el))) return 'P ' + clean(m[1]);
    if (el.startsWith('<div class="s-seg">')) return 'P ' + lines(el).map(clean).join(LS);
    throw new Error('unknown element: ' + el.slice(0, 80));
  });
}
// golden files hold a short form of each element (type, length, start) and the index holds
// a hash of the whole; the tests compare the hash and show the short forms on a mismatch
const crypto = require('crypto');
function short(lines) { return lines.map(l => l.slice(0, 2) + l.length + ' ' + l.slice(2, 26)); }
function hash(lines) { return crypto.createHash('sha1').update(lines.join('\n'), 'utf8').digest('hex'); }
const goldDates = ['2026-12-21', '2026-12-19', '2026-12-26', '2027-01-07', '2027-02-09', '2027-03-08', '2027-03-23',
  '2027-03-24', '2027-04-18', '2027-04-22', '2027-04-25', '2027-05-04', '2027-06-11', '2027-07-22', '2027-08-12',
  '2027-09-02', '2027-09-20', '2027-10-02', '2027-10-04', '2027-10-11', '2027-10-19', '2027-12-05', '2027-12-08',
  '2028-01-03', '2028-03-12'];
const NUS = ['edot_mizrach', 'sfard', 'ashkenaz'];
const index = [];
let gi = 0;
for (const iso of goldDates) {
  const [y, mo, da] = iso.split('-').map(Number);
  const date = mkDate(y, mo - 1, da);
  for (const nusach of NUS) for (const il of [true, false]) for (const minyan of [true, false]) {
    const c = { nusach, gender: 'male', isInIsrael: il, withMinyan: minyan, purimDate: 'fourteenth' };
    const flags = C.flagsFor(date, c);
    const flist = flags.flags.slice().sort();
    for (const svc of ['shacharit', 'mincha', 'maariv']) {
      const has = f => flags.flags.indexOf(f) >= 0;
      const full = (has('pesach') || has('shavuot') || has('sukkot') || has('shemini_atzeret') || has('simchat_torah')) &&
        !has('chol_hamoed_pesach') && !has('chol_hamoed_sukkot');
      let r, route;
      if (full && S.hasYomtov(nusach, svc)) { r = S.renderYomtov(nusach, svc, flags); route = 'yomtov'; }
      else if (has('shabbat') && S.hasShabbat(nusach, svc)) { r = S.renderShabbat(nusach, svc, flags); route = 'shabbat'; }
      else { r = S.render(nusach, svc === 'maariv' ? 'arvit' : svc, flags); route = 'weekday'; }
      const f = 'g' + (gi++) + '.txt', c2 = canon(r && r.html);
      fs.writeFileSync(path.join(GOLD, f), short(c2).join('\n') + '\n');
      index.push([f, iso, nusach, il ? 1 : 0, minyan ? 1 : 0, svc, route, hash(c2), flist.join(',')].join('\t'));
    }
    if (il && minyan) for (const it of ['birkat_hamazon', 'meein_shalosh', 'havdala', 'tefilat_haderech']) {
      const r = E.renderExtra(it, nusach, flags);
      const f = 'g' + (gi++) + '.txt', c2 = canon(r.html);
      fs.writeFileSync(path.join(GOLD, f), short(c2).join('\n') + '\n');
      index.push([f, iso, nusach, 1, 1, 'extra:' + it, 'extras', hash(c2), flist.join(',')].join('\t'));
    }
  }
}
fs.writeFileSync(path.join(GOLD, 'index.txt'), index.join('\n') + '\n');
// flags straight from the plugin, to check the table and its exceptions
const fl = [];
for (let i = 0; i < DAYS; i += 7) for (const v of [{}].concat(VARIANTS)) for (const il of [true, false]) for (const g of ['male', 'female']) {
  const date = dateAt(i + (i / 7) % 7);
  if (i + (i / 7) % 7 >= DAYS) continue;
  const c = Object.assign({ nusach: 'sfard', gender: g, isInIsrael: il, withMinyan: g === 'male', purimDate: 'fourteenth' }, v);
  const r = C.flagsFor(date, c);
  fl.push([date.getFullYear() + '-' + (date.getMonth() + 1) + '-' + date.getDate(), c.nusach, c.purimDate, il ? 1 : 0, g, c.withMinyan ? 1 : 0,
    r.omerDay || 0, r.flags.slice().sort().join(',')].join('\t'));
}
fs.writeFileSync(path.join(GOLD, 'flags.txt'), fl.join('\n') + '\n');
// the Name, as the plugin's app.js writes it in each mode
{
  const app = fs.readFileSync(path.join(SRC, 'js/app.js'), 'utf8');
  const a = app.indexOf('/* ────────────── Divine-name display'), b = app.indexOf('function divineText');
  if (a < 0 || b < 0) throw new Error('divine-name code not found in app.js');
  const dctx = { STATE: { divineName: 'yy' } };
  vm.createContext(dctx);
  vm.runInContext(app.slice(a, b) + '\nthis.applyDivineName = applyDivineName;', dctx);
  const seen = new Set(), rows = [];
  for (const [k, v] of Object.entries(chunks)) {
    if (!Array.isArray(v)) continue;
    for (const sg of v) {
      const t = String(sg.text || '');
      if (seen.has(t) || !/ה/.test(t) || !(/י\p{Mn}*ה\p{Mn}*ו\p{Mn}*ה/u.test(t) || /ה[׳']/.test(t))) continue;
      seen.add(t);
      if (seen.size % 3 && seen.size > 1500) continue;
      for (const mode of ['yy', 'yedovid', 'hashem']) {
        dctx.STATE.divineName = mode;
        rows.push([mode, t.replace(/\r?\n/g, LS), dctx.applyDivineName(t).replace(/\r?\n/g, LS)].join('\t'));
      }
    }
  }
  fs.writeFileSync(path.join(GOLD, 'divine.txt'), rows.join('\n') + '\n');
}
console.log(`data: ${Object.keys(chunks).length} chunks and ${Object.keys(baladi).length} of בלדי, ${Object.keys(hagra).length} of נוסח הגר"א, ${nSegs} segments, ${DAYS} days, ${names.length} flags, ${sets.length} sets, ` +
  `${exceptions.length} exceptions, ${index.length} golden views, ${nVerses[0]} places of verses (${nVerses[1]} with te'amim in the usual mode)`);
