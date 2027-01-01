// נוסח הגר"א: the prayers of אשכנז with the changes that the user of the app marked and answered, 54 in all.
// Three more came from using it (1.1.2027), and are marked "after the list": a space after שמע ישראל, no רבון העולמים, no הריני מזמן.
// The numbers in brackets are those of that list. Every place is found by its words, and a place that is
// not there, or is there twice, stops the build: a change in the source can not drop one of them in silence.
//   make(chunks, psalm22) -> { 'weekday/hagra/shacharit': segments, ... }
// A text of extras in which nothing changes is not made: the app shows the one of אשכנז (Rites.BASE).
'use strict';
const NAME = 'hagra', BASE = 'ashkenaz';
const M = '[\\u0591-\\u05BD\\u05BF-\\u05C7]';
const MARK = new RegExp(M);
const TSERE = '\u05B5', SEGOL = '\u05B6', PATAH = '\u05B7', QAMATS = '\u05B8', DAGESH = '\u05BC';

// ---------- finding and changing words, without their vowels ----------

/** The text without vowels and tags, and where each letter of it is in [raw]. */
function index(raw) {
  const b = [], p = [];
  for (let i = 0; i < raw.length; i++) {
    if (raw[i] === '<') { i = raw.indexOf('>', i); continue; }
    if (MARK.test(raw[i])) continue;
    b.push(raw[i] === '־' || raw[i] === '\n' ? ' ' : raw[i]);
    p.push(i);
  }
  p.push(raw.length);
  return { b: b.join(''), p };
}
/** The tags of [x] that open or close outside of it: they stay when its words go, or the small writing of "קהל:" would go on over the words after it. */
function loose(x) {
  const open = [], out = [];
  for (const t of x.match(/<\/?[a-z]+>/g) || []) {
    if (t === '<br>') continue;
    if (t[1] !== '/') open.push(t); else if (open.length) open.pop(); else out.push(t);
  }
  return out.concat(open).join('');
}
const bare = s => index(String(s.text)).b.trim();
/** [re] in the text of [s] becomes [to], a text or a function of the words with their vowels; [once]: only the first. Gives how many. */
function change(s, re, to, which, once) {
  let raw = String(s.text), at = 0, n = 0;
  const g = new RegExp(re.source, 'g');
  for (;;) {
    const { b, p } = index(raw);
    g.lastIndex = at;
    const m = g.exec(b);
    if (!m) break;
    if (!m[0]) throw new Error('empty match of ' + re);
    const from = p[m.index];
    let end = p[m.index + m[0].length - 1] + 1;
    while (end < raw.length && MARK.test(raw[end])) end++;
    const old = raw.slice(from, end);
    if (which && !which(old)) { at = m.index + m[0].length; continue; }
    const now = (typeof to === 'function' ? to(old) : to) + (typeof to === 'function' ? '' : loose(old));
    raw = raw.slice(0, from) + now + raw.slice(end);
    if (now !== old) n++;
    at = m.index + index(now).b.length;
    if (once) break;
  }
  if (n) s.text = raw;
  return n;
}
const letter = l => new RegExp(l + M + '*', 'g');
const vowel = (l, from, to) => o => o.replace(letter(l), x => x.replace(from, to));
const holds = (l, v) => o => (o.match(letter(l)) || []).some(x => x.includes(v));

/** The segments of one prayer, and the changes in them; done() gives the new ones. */
class Text {
  constructor(key, segs) {
    this.key = key;
    this.segs = segs.map(s => ({ kind: s.kind, cond: Array.from(s.cond || []), text: String(s.text == null ? '' : s.text).replace(/\r\n/g, '\n') }));
    this.out = new Set(); this.pre = new Map(); this.post = new Map();
  }
  fail(what) { throw new Error(`נוסח הגר"א, ${this.key}: ${what}`); }
  /** All the places of a segment of [kind] whose words begin with [start]; of a title, the whole of it. */
  all(kind, start) {
    const is = kind === 'header' ? b => b === start : b => b.startsWith(start);
    return this.segs.map((_, i) => i).filter(i => this.segs[i].kind === kind && is(bare(this.segs[i])));
  }
  at(kind, start, after = -1, tag = null) {
    const l = this.all(kind, start).filter(i => i > after && (!tag || this.segs[i].cond.includes(tag)));
    if (!l.length || (after < 0 && l.length > 1)) this.fail(`${l.length} places of ${start}`);
    return l[0];
  }
  drop(from, to = from) { for (let i = from; i <= to; i++) this.out.add(i); }
  /** The end of the section that [i] is in. */
  end(i) { let j = i + 1; while (j < this.segs.length && this.segs[j].kind !== 'header') j++; return j - 1; }
  dropSection(name, after) { const i = this.at('header', name, after); this.drop(i, this.end(i)); return i; }
  before(i, ...s) { this.pre.set(i, (this.pre.get(i) || []).concat(s)); }
  after(i, ...s) { this.post.set(i, (this.post.get(i) || []).concat(s)); }
  tag(from, to, ...t) { for (let i = from; i <= to; i++) this.segs[i].cond.push(...t); }
  untag(i, t) { const c = this.segs[i].cond; if (!c.includes(t)) this.fail('no tag ' + t); c.splice(c.indexOf(t), 1); }
  one(i, re, to) { if (!change(this.segs[i], re, to, null, true)) this.fail('no place for ' + re); }
  /** In every segment that stays, the new ones too. */
  every(re, to, which, whole) {
    let n = 0;
    for (const s of new Set(this.done())) {
      const k = change(s, re, to, which);
      // [whole]: what was a line of its own leaves no empty line
      if (k && whole) s.text = s.text.replace(/<br>((?:\s|<\/?[a-z]+>)*?)(?=<br>)/g, '$1');
      n += k;
    }
    return n;
  }
  done() { return this.segs.flatMap((s, i) => (this.pre.get(i) || []).concat(this.out.has(i) ? [] : [s], this.post.get(i) || [])); }
}
const seg = (kind, text, ...cond) => ({ kind, cond, text });

// ---------- the new words ----------

const TZITZIT = 'לְהִתְעַטֵּף בַּצִּיצִית';
const OLAH = 'וְהִפְשִׁיט אֶת הָעֹלָה וְנִתַּח אֹתָהּ לִנְתָחֶיהָ: וְנָתְנוּ בְּנֵי אַהֲרֹן הַכֹּהֵן אֵשׁ עַל הַמִּזְבֵּחַ וְעָרְכוּ עֵצִים עַל הָאֵשׁ: ' +
  'וְעָרְכוּ בְּנֵי אַהֲרֹן הַכֹּהֲנִים אֵת הַנְּתָחִים אֶת הָרֹאשׁ וְאֶת הַפָּדֶר עַל הָעֵצִים אֲשֶׁר עַל הָאֵשׁ אֲשֶׁר עַל הַמִּזְבֵּחַ: ' +
  'וְקִרְבּוֹ וּכְרָעָיו יִרְחַץ בַּמָּיִם וְהִקְטִיר הַכֹּהֵן אֶת הַכֹּל הַמִּזְבֵּחָה עֹלָה אִשֵּׁה רֵיחַ נִיחוֹחַ לַיהוה:';
const KEDUSHA = 'הש"ץ אומר לבדו עד "ואמר", והקהל שותק ושומע:';
const AMEN = ' (קהל: כֵּן יְהִי רָצוֹן)';
const SHEYIBANE = 'יְהִי רָצוֹן מִלְּפָנֶיךָ יהוה אֱלֹהֵינוּ וֵאלֹהֵי אֲבוֹתֵינוּ, שֶׁיִּבָּנֶה בֵּית הַמִּקְדָּשׁ בִּמְהֵרָה בְיָמֵינוּ, וְתֵן חֶלְקֵנוּ בְּתוֹרָתֶךָ.';
const SHEYIBANE_POINTED = SHEYIBANE.replace('יהוה', 'יְהֹוָה');
const HALLEL = 'את "יאמר נא", "יאמרו נא בית אהרן" ו"יאמרו נא יראי ה\'" אומר הש"ץ לבדו, והקהל שומע ועונה "הודו".';
const SHOES = 'בתשעה באב מברכים אותה אחרי צאת הצום ולבישת הנעליים';

// ---------- what changes wherever it is said ----------

/** Words of קדיש, עלינו, the עמידה and so on: the same change in each prayer that has them. */
const EVERYWHERE = {
  // [16] זכר with a segol
  zecher: t => t.every(/(?<![א-ת])[ולבכמש]?זכר(?![א-ת])/, vowel('ז', TSERE, SEGOL), holds('ז', TSERE)),
  // [42] - [44]
  kaddish: t => t.every(/יתגדל ויתקדש גרסת הגר"א: יתגדל ויתקדש(?= שמה)/, 'יִתְגַּדֵּל וְיִתְקַדֵּשׁ') +
    t.every(/יתגדל ויתקדש(?= שמה)/, vowel('ד', PATAH, TSERE)) +
    t.every(/(?<![א-ת])כרעותה/, o => 'כּ' + o.slice(1), o => !holds('כ', DAGESH)(o)) +
    t.every(/ ויתהלל ?,?(?= שמה)/, '') +
    t.every(/(?<=קדשא)\. (?=בריך הוא)/, ' ') +
    t.every(/קהל: ?קבל ברחמים וברצון את תפלתנו: ?|קהל: ?יהי שם יהוה מברך מעתה ועד עולם: ?|קהל: ?עזרי מעם יהוה עשה שמים וארץ: ?/, '', null, true) +
    t.every(/(?<=ובעותהון )דכל (בית|\(בית\)) ישראל/, o => o.replace(new RegExp(`\\(?ב${M}*י${M}*ת${M}*\\)? `), '')),
  // [39]
  aleinu: t => {
    for (const i of t.all('text', 'אל תירא מפחד פתאם')) t.drop(i);
    return t.every(/ומושב יקרו/, 'וְכִסֵּא כְבוֹדוֹ') +
      t.every(/\s*ונאמר[:.]? ?והיה (יהוה|ה') למלך על כל הארץ[.,]? ביום ההוא יהיה (יהוה|ה') אחד ושמו אחד:$/, '');
  },
  // [25]
  purim: t => t.every(/והשבות לו גמולו בראשו/, 'וַהֲשֵׁבוֹתָ לוֹ אֶת גְּמוּלוֹ עַל רֹאשׁוֹ') +
    t.every(/ ?\(,? ?ועשית עמ?הם נס ופלא .*?סלה\)|(?<=העץ\.) ועשית עמהם נס ופלא .*סלה:/, ''),
};

/** [20] - [32]: the עמידה and its repetition. */
function amidah(t) {
  const { segs } = t;
  // [20] in the summer
  const rain = /(?<![א-ת])מוריד הטל/, wind = 'מַשִּׁיב הָרוּחַ וּ';
  let summer = t.every(rain, o => wind + o);
  segs.forEach((s, i) => {
    if (!/^בחורף.*מוריד הגשם:$/.test(bare(s)) || /הטל/.test(bare(segs[i + 1]) + bare(segs[i - 1]))) return;
    t.after(i, seg('text', 'בקיץ: ' + wind + 'מוֹרִיד הַטָּל:'));
    summer++;
  });
  if (!summer) t.fail('מוריד הטל');
  const n = {
    21: t.every(/מחיה המתים/, vowel('י', TSERE, SEGOL), holds('י', TSERE)),
    // of a weekday alone
    22: t.every(/תאבד(?=, וכל אויבי עמך)/, 'יֹאבֵדוּ') + t.every(/וכל אויבי עמך/, 'וְכָל אוֹיְבֶיךָ'),
    23: t.every(/(ביתך[,.]? )?ואשי ישראל[,.]? ותפלתם[,.]?( באהבה)?/, o => o.replace(/[,.]/g, '').replace(/(?<=ל) /, ', ')),
    24: t.every(/אתה הוא לדור ודור[.:]?/, o => o.replace(/[.,:]/g, '').replace('א ל', 'א. ל')),
    26: t.every(/וכל החיים/, o => o.replace(letter('כ'), 'כ' + QAMATS), o => !o.split(' ')[0].includes(QAMATS)),
    // [27] once, at the end of אלהי נצור
    27: t.every(/^יהיו לרצון [^:]*?וגואלי:\s*(?=אלהי[,.]? נצו?ר)/, ''),
    // [29], [31]
    29: t.every(/ושבחך(?= אלהינו מפינו)/, 'וּשְׁבָחֶיךָ'),
  };
  segs.forEach((s, i) => {
    if (s.kind === 'header' || !/^יהיו לרצון אמרי פי והגיון לבי לפניך[,.]? (יהוה|ה') צורי וגואלי:$/.test(bare(s))) return;
    let j = i + 1;
    while (j < segs.length && (segs[j].kind === 'header' || segs[j].cond.includes('kipur'))) j++;
    if (j < segs.length && /^אלהי[,.]? נצו?ר/.test(bare(segs[j]))) { t.drop(i); n[27]++; }
  });
  if (t.key.startsWith('weekday/') && !n[22]) t.fail('no place for 22');
  // (the source has 21 so in the prayers of יום טוב)
  for (const k of [21, 23, 24, 26, 27]) if (!n[k] && !(k === 21 && t.key.startsWith('yomtov/'))) t.fail('no place for ' + k);
  for (const s of segs) if (/ברוך אל ההודאות/.test(bare(s))) change(s, /ברוך (?=אל ההודאות)/, `בָּרוּךְ אַתָּה ${name(t, s)} `);
  // [28]
  segs.forEach((s, i) => { if (/^(נקדש את שמך|נעריצך ונקדישך)/.test(bare(s))) t.before(i, seg('instruction', KEDUSHA, ...s.cond)); });
  // [30]
  segs.forEach((s, i) => {
    if (!/^חזן - הוא אלהינו הוא אבינו/.test(bare(s))) return;
    t.one(i, /להיות לכם לאלהים:/, "לִהְיות לָכֶם לֵאלהִים אֲנִי ה' אֱלהֵיכֶם:");
    let j = i + 1;
    while (/^(קו"ח - )?אני ה' אלהיכם:$/.test(bare(segs[j]))) t.drop(j++);
    if (j === i + 1) t.fail('קדושת מוסף');
  });
  // [32] what the ש"ץ says when no כהנים go up, and not the blessing of the כהנים themselves
  let on = false;
  for (const s of segs) {
    const b = bare(s);
    if (/אלהינו ואלהי אבותינו[,.] ברכנו בברכה/.test(b) && !b.startsWith('החזן בלחש')) on = true;
    if (/לברך את עמו/.test(b)) on = false;
    if (on) change(s, /(וישמרך|ויחנך|וישם לך שלום):/, o => o + AMEN);
  }
}
/** The Name as [s] itself writes it: with its vowels, without them, or ה'. */
function name(t, s) {
  const { b, p } = index(s.text), m = /(יהוה|ה') (?=אלהינו)/.exec(b);
  if (!m) t.fail('the Name');
  return s.text.slice(p[m.index], p[m.index + m[0].length - 1]);
}

// ---------- prayer by prayer ----------

function weekdayShacharit(t, psalm22) {
  const { segs } = t;
  t.one(t.at('text', 'ברוך אתה יהוה, אלהינו מלך העולם, אשר קדשנו במצותיו, וצונו על מצות ציצית'), /על מצות ציצית/, TZITZIT);   // [1]
  // [2]
  const yichud = t.all('text', 'לשם יחוד קדשא');
  if (yichud.length !== 2) t.fail('לשם יחוד');
  for (const i of yichud) { if (bare(segs[i - 1]) !== 'יש אומרים:') t.fail('יש אומרים'); t.drop(i - 1, i); }
  // [3]
  t.one(t.at('instruction', 'יש אומרים שמברכים רק ברכה אחת'), /^יש אומרים שמברכים.*?את שתי הברכות\.\s*/, '');
  t.one(t.at('instruction', 'יהדק את הרצועה'), /, ולפני ההידוק יברך בלחש \(ויש אומרים שלא יברך\):/, '.');
  let i = t.at('text', 'ברוך אתה יהוה, אלהינו מלך העולם, אשר קדשנו במצותיו, וצונו על מצות תפלין');
  t.before(i, seg('instruction', 'רק אם סח ביניהן:', ...segs[i].cond));
  // [4]
  i = t.at('text', 'ומחכמתך אל עליון');
  if (bare(segs[i - 1]) !== 'יש אומרים:') t.fail('ומחכמתך');
  t.drop(i - 1);
  t.drop(t.at('text', 'יגדל אלהים חי'));   // [5]
  // [6]
  segs[t.at('instruction', 'יש שאינם מברכים ברכת "שעשה לי כל צרכי"')].text = SHOES;
  i = t.at('text', 'ברוך אתה יהוה, אלהינו מלך העולם, שעשה לי כל צרכי');
  const nl = segs[i].text.indexOf('\n');
  if (nl < 0) t.fail('שעשה לי כל צרכי');
  t.before(i, seg('text', segs[i].text.slice(0, nl).trim(), 'noTishaaBeav'));
  segs[i].text = segs[i].text.slice(nl + 1);
  // [7]
  t.drop(t.at('text', 'אלהינו ואלהי אבותינו, זכרנו בזכרון טוב לפניך'));
  t.drop(t.at('text', 'רבונו של עולם, כמו שכבש אברהם'));
  // [8], [9]
  i = t.at('text', 'אתה הוא עד שלא נברא העולם');
  if (bare(segs[i - 3]) !== 'שמע ישראל, יהוה אלהינו, יהוה אחד:' || !/^ברוך שם כבוד/.test(bare(segs[i - 1]))) t.fail('שמע ישראל אתה הוא');
  t.one(i - 3, /^שמע ישראל, יהוה אלהינו, יהוה אחד:/, o => o.slice(0, o.indexOf(',')));
  t.drop(i - 2, i - 1);
  apart(t, i - 3, i);
  t.one(i, /המקדש את שמו/, 'הַמְקַדֵּשׁ שְׁמוֹ');
  t.one(i, /(?<=ברבים\.).*$/, '');
  // [10], [11]: the blessings of the תורה before the קרבנות, that begin now with the תמיד
  i = t.at('instruction', 'פרשת הכיור');
  if (bare(segs[i + 2]) !== 'פרשת תרומת הדשן' || bare(segs[i + 4]) !== 'פרשת התמיד' || bare(segs[i - 2]) !== 'סדר הקרבנות') t.fail('קרבנות');
  t.drop(i, i + 3);
  const tora = t.at('header', 'ברכות התורה'), toraEnd = t.end(tora);
  if (toraEnd - tora !== 4) t.fail('ברכות התורה');
  const blessings = segs.slice(tora, toraEnd + 1);
  t.drop(tora, toraEnd);
  t.before(i - 2, ...blessings);
  // [12]
  t.one(i + 5, /^יהי רצון .*?(?=וידבר יהוה)/, '');
  t.one(i + 5, /\s*יהי רצון .*$/, '\n\n' + OLAH);
  // [13]
  i = t.at('instruction', 'פרשת הקטורת') + 1;
  t.one(i, /^אתה הוא .*?(?=ויאמר יהוה)/, '');
  t.one(i, /\s*תנו רבנן.*$/, '');
  // [14]
  i = t.at('text', 'ברוך שם כבוד מלכותו לעולם ועד. ' + ' רבון העולמים');
  t.drop(t.at('instruction', 'סדר המערכה'), i);   // (רבון העולמים too, after the list)
  // [15]
  const chanuka = t.at('text', 'מזמור שיר חנכת הבית'), psalm30 = segs[chanuka].text;
  i = t.at('text', 'הריני מזמן את פי');
  if (i - chanuka !== 8) t.fail('מזמור שיר חנכת הבית');
  t.drop(chanuka, i);   // (הריני מזמן too, after the list)
  t.one(t.at('text', 'אז ישיר משה'), / יהוה מלכותה קאם .*?בתוך הים:/, '');   // [17]
  i = t.at('header', 'שיר המעלות');   // [18]
  if (!/^שיר המעלות, ממעמקים/.test(bare(segs[i + 1]))) t.fail('שיר המעלות');
  t.drop(i, i + 1);
  // [33]
  const tachanun = t.all('text', 'ויאמר דוד אל גד').filter(k => segs[k].cond.includes('shacharitTachanun'));
  if (tachanun.length !== 2) t.fail('תחנון');
  for (const k of tachanun) t.one(k, /^ויאמר דוד אל גד.*?אפלה:\s*/, '');
  i = t.at('text', 'אלהינו ואלהי אבותינו, תבוא לפניך תפלתנו', -1, 'monThu');
  if (!/^ויעבר יהוה/.test(bare(segs[i + 3])) || bare(segs[i + 4]) !== 'תחנונים לשני וחמישי') t.fail('וידוי');
  t.drop(i, i + 3);
  // [34]
  i = t.at('text', 'יהוה אלהי ישראל, שוב מחרון אפך');
  t.untag(i, 'monThu'); t.tag(i, i, 'taanit');
  shomer(t);
  // [35]
  i = t.at('instruction', 'נוסח אשכנז:');
  if (bare(segs[i + 2]) !== 'נוסח פולין:' || !/^אל ארך אפים ומלא רחמים/.test(bare(segs[i + 3]))) t.fail('אל ארך אפים');
  t.drop(i); t.drop(i + 2, i + 3);
  // [37]
  i = t.at('instruction', 'ארבעה פסוקים אלה אומר החזן');
  segs[i].cond.push('fullHallel');
  t.after(i, seg('instruction', HALLEL, 'hallel', 'halfHallel'));
  // [38]
  const days = t.all('text', 'היום יום '), song = t.at('special', 'ברכי נפשי את יהוה');
  if (days.length !== 6 || days[5] + 2 !== song) t.fail('שיר של יום');
  t.tag(days[0], song - 1, 'noRh', 'noChanuka', 'noPurim');
  t.after(song + 2, seg('special', psalm30, 'noTishaaBeav', 'chanuka', 'noRh'), seg('special', psalm22, 'noTishaaBeav', 'purim'));
  end(t);
  // [54]
  const more = t.every(/(?<=זכרון לכלם )יהיו, ותשועת/, 'הָיוּ, תְּשׁוּעַת');
  if (more !== 2) t.fail('מוסף של ראש חודש');
}
/** After the list: segments [a] and [b] in one, with the empty line that parts passages. */
function apart(t, a, b) {
  const { segs } = t;
  if (segs[a].cond.join() !== segs[b].cond.join() || segs[a].kind !== segs[b].kind) t.fail('apart');
  segs[b].text = `${segs[a].text}\n\n${segs[b].text}`;
  t.drop(a);
}
/** [34]: שומר ישראל of a public fast alone, and after it ואנחנו לא נדע of every day. */
function shomer(t) {
  const { segs } = t, i = t.at('text', 'שומר ישראל, שמר');
  if (bare(segs[i - 1]) !== 'שומר ישראל') t.fail('שומר ישראל');
  const { b, p } = index(segs[i].text), cut = b.indexOf('ואנחנו לא נדע');
  if (cut < 0) t.fail('ואנחנו לא נדע');
  t.before(i, seg('text', segs[i].text.slice(0, p[cut]).trim(), ...segs[i].cond, 'taanit'));
  segs[i].text = segs[i].text.slice(p[cut]);
  t.tag(i - 1, i - 1, 'taanit');
}
/** [40], [41] of a weekday. */
function end(t) {
  const i = t.at('text', 'קוה אל יהוה, חזק ויאמץ לבך');
  if (bare(t.segs[i - 1]) !== 'סיום התפילה') t.fail('סיום התפילה');
  t.drop(i - 1, i);
  ledavid(t);
}
function ledavid(t) { t.segs.forEach((s, i) => { if (s.cond.includes('ledavid')) t.drop(i); }); }

function weekdayMincha(t) {
  t.one(t.at('text', 'ויאמר דוד אל גד'), /^ויאמר דוד אל גד.*?אפלה:\s*/, '');   // [33]
  shomer(t);
  end(t);
}

function weekdayArvit(t) {
  const { segs } = t;
  const i = t.at('text', 'ברוך יהוה לעולם אמן ואמן');   // [46]
  if (segs[i].cond.join() !== 'chul') t.fail('ברוך יהוה לעולם');
  t.drop(i);
  ledavid(t);
  // [47]: the count is after the קדיש of עלינו. The page of the night comes in the place of its marker (Services.kt).
  const from = t.at('header', 'ספירת העומר'), to = t.at('text', 'בלחש - ברוך שם כבוד מלכותו לעולם ועד.');
  if (to - from !== 11 || segs.slice(from, to + 1).some(s => s.cond.join() !== 'omer')) t.fail('ספירת העומר');
  t.drop(from, to);
  t.after(afterAleinu(t), segs[from], segs[from + 1], MARKER());
}
const MARKER = () => seg('instruction', 'ברכת ספירת העומר והספירה של הלילה', 'omer', 'omerPage');
/** The last segment of the קדיש after עלינו. */
function afterAleinu(t) {
  const { segs } = t;
  let i = segs.findIndex(s => s.kind === 'header' && /^עלינו/.test(bare(s)));
  if (i < 0) t.fail('עלינו');
  while (!/^קדיש יתום/.test(bare(segs[i]))) if (++i >= segs.length) t.fail('קדיש of עלינו');
  let last = -1;
  while (++i < segs.length && segs[i].kind !== 'header') if (/^(עושה|עשה) ה?שלום/.test(bare(segs[i]))) last = i;
  if (last < 0) t.fail('the end of the קדיש of עלינו');
  return last;
}

function shabbatMaariv(t) {
  const { segs } = t;
  // [48]: the page of קבלת שבת is not made, and here ערבית begins with ברכו as in אשכנז
  if (bare(segs[0]) !== 'ברכו') t.fail('ברכו');
  veshamru(t);
  segs[t.at('instruction', "מעין ז' יאמרו הקהל")].text = 'הש"ץ אומר לבדו, והקהל שומע:';   // [50]
  // [41]: with the קדיש that is under the same title
  t.dropSection('לדוד');
  t.dropSection('יגדל');
  // [47]
  const from = t.at('header', 'ספירת העומר');
  t.drop(from, t.end(from));
  const own = segs.slice(from, from + 2).map(s => ({ ...s, cond: s.cond.concat('omer') }));
  t.after(afterAleinu(t), ...own, MARKER());
}
/** [49]: ושמרו is not said; the verse of a festival stays, and the title only with it. */
function veshamru(t) {
  const i = t.at('header', 'ושמרו');
  if (!/^לשבת: ושמרו/.test(bare(t.segs[i + 1])) || !/^לשלש רגלים:/.test(bare(t.segs[i + 2]))) t.fail('ושמרו');
  t.drop(i + 1);
  t.tag(i, i, 'yomTov'); t.tag(i + 2, i + 2, 'yomTov');
}

/** שחרית of שבת and of יום טוב have the same words until the עמידה. [blessings]: ברכות התורה of a weekday. */
function morning(t, blessings) {
  const { segs } = t;
  t.one(t.at('text', "ברוך אתה ה'. אלהינו מלך העולם. אשר קדשנו במצותיו וצונו על מצות ציצית"), /על מצות ציצית/, TZITZIT);   // [1]
  t.drop(t.at('text', 'לשם יחוד קודשא'));   // [2]
  t.drop(t.at('text', 'הריני מתעטף גופי בציצית'));
  t.dropSection('יגדל');   // [5]
  // [8], [9]
  let i = t.at('text', 'אתה הוא עד שלא נברא העולם');
  if (bare(segs[i - 7]) !== "שמע ישראל ה' אלהינו ה' אחד:" || !/^בלחש - ברוך שם/.test(bare(segs[i - 6]))) t.fail('שמע ישראל אתה הוא');
  t.one(i - 7, /^שמע ישראל ה' אלהינו ה' אחד:/, o => o.slice(0, o.indexOf(" ה'")));
  t.drop(i - 6, i - 1);
  apart(t, i - 7, i);
  t.one(i + 1, /(?<=קרננו) למעלה\..*$/, '.');
  t.one(i + 2, /^ברוך המקדש/, "בָּרוּךְ אַתָּה ה' הַמְקַדֵּשׁ");
  if (t.end(i) !== i + 6) t.fail('אתה הוא');
  t.drop(i + 3, i + 6);
  t.dropSection('פרשת הכיור');   // [10]
  t.dropSection('פרשת תרומת הדשן');
  t.before(t.at('header', 'פרשת קרבן תמיד'), ...blessings.map(s => ({ ...s, cond: [] })));   // [11]
  // [12]
  i = t.at('text', 'ושחט אתו על ירך המזבח');
  if (!/^יהי רצון מלפניך/.test(bare(segs[i + 1]))) t.fail('ושחט');
  t.drop(i + 1);
  t.after(i, seg('text', OLAH.replace('לַיהוה', "לה'")));
  // [13], [14]
  i = t.at('header', 'פרשת הקטורת');
  if (!/^אתה הוא ה' אלהינו שהקטירו/.test(bare(segs[i + 1]))) t.fail('פרשת הקטורת');
  t.drop(i + 1);
  t.drop(t.at('text', 'תנו רבנן פטום הקטרת'), t.at('text', 'רבון העולמים. אתה צויתנו'));   // (רבון העולמים too, after the list)
  i = t.dropSection('מזמור שיר חנוכת הבית');   // [15]
  t.dropSection('קדיש יתום', i);
  t.one(t.at('text', 'אז ישיר משה'), / ה' מלכותה קאם .*?בתוך הים:/, '');   // [17]
  t.dropSection('תהילים קל');   // [18]
  t.one(t.at('text', 'נשמת כל חי'), /מאלף אלפי אלפים/, 'מֵאֶלֶף אֶלֶף אַלְפֵי אֲלָפִים');   // [19]
}

function shabbatShacharit(t, blessings) {
  const { segs } = t;
  morning(t, blessings);
  // [36]
  let i = t.at('text', 'לשלוש רגלים ולשמיני עצרת');
  if (!/^ובכן יהי רצון/.test(bare(segs[i + 1]))) t.fail('רבש"ע');
  t.drop(i, i + 1);
  t.one(t.at('text', 'אין אומרים "אב הרחמים"'), /אבל כשמברכים את החודשים אייר סיון ואב, אומרים/, 'אבל כשמברכים את חודש אב, אומרים');   // [51]
  t.dropSection('אין כאלוהינו');   // [40]
  // [38]
  i = t.at('header', 'מזמור שיר ליום השבת');
  const song = t.at('special', 'ברכי נפשי את יהוה');
  if (song !== i + 3) t.fail('מזמור שיר ליום השבת');
  t.tag(i, i + 2, 'noRh');
  t.before(song, seg('header', 'ברכי נפשי', 'rh'));
  t.dropSection('לדוד', i);   // [41]
  t.dropSection('שיר הכבוד');   // [52]
}

function shabbatMincha(t) {
  const i = t.at('header', 'ברכי נפשי');   // [53]
  if (t.end(i) !== t.segs.length - 1) t.fail('ברכי נפשי');
  t.tag(i, t.end(i), 'barchiNafshi');
}

/** הלל of the last days of פסח is not whole: [37] there too. */
function yomTovShacharit(t, blessings) {
  morning(t, blessings);
  t.before(t.at('text', 'יאמר נא ישראל'), seg('instruction', HALLEL, 'halfHallel'));
}

/** ספירת העומר [47]: the page of the day. */
function omerPage(t) {
  const i = t.at('header', 'לשם יחוד');
  const from = t.at('text', 'הרחמן הוא יחזיר');
  if (from !== i + 4) t.fail('הרחמן');
  t.drop(i, i + 1);
  t.drop(from, t.segs.length - 1);
  t.after(t.segs.length - 1, seg('text', SHEYIBANE_POINTED));
}

function make(chunks, omer, psalm22) {
  const out = {}, all = Object.values(EVERYWHERE);
  const take = id => new Text(id, chunks[id] || (() => { throw new Error('no ' + id); })());
  const put = (id, t) => { out[id.replace(BASE, NAME)] = t.done(); };
  const blessings = (() => { const t = take(`weekday/${BASE}/shacharit`), i = t.at('header', 'ברכות התורה'); return t.segs.slice(i, t.end(i) + 1); })();
  const PRAYERS = {
    [`weekday/${BASE}/shacharit`]: t => weekdayShacharit(t, psalm22),
    [`weekday/${BASE}/mincha`]: weekdayMincha,
    [`weekday/${BASE}/arvit`]: weekdayArvit,
    [`shabbat/${BASE}/maariv`]: shabbatMaariv,
    [`shabbat/${BASE}/shacharit`]: t => shabbatShacharit(t, blessings),
    [`shabbat/${BASE}/mincha`]: shabbatMincha,
    [`yomtov/${BASE}/maariv`]: veshamru,
    [`yomtov/${BASE}/shacharit`]: t => yomTovShacharit(t, blessings),
    [`yomtov/${BASE}/mincha`]: () => {},
  };
  for (const [id, own] of Object.entries(PRAYERS)) {
    const t = take(id);
    own(t);
    amidah(t);
    for (const f of all) f(t);
    // [45] in ובא לציון
    t.every(/(שכינתה|גבורתה)/, vowel('ת', DAGESH, ''), holds('ת', DAGESH));
    put(id, t);
  }
  // סליחות and the other pages: only what changes in every place
  for (const id of Object.keys(chunks)) {
    if (!(new RegExp(`^slichot/${BASE}/|^bahab/${BASE}$|^extras/[a-z_]+/${BASE}$`)).test(id) || id === `extras/kabbalat_shabbat/${BASE}`) continue;
    const t = take(id), n = all.reduce((a, f) => a + f(t), 0);
    if (n || !id.startsWith('extras/')) put(id, t);
  }
  for (const [day, segs] of Object.entries(omer)) {
    const t = new Text(`omer/${BASE}/${day}`, segs);
    omerPage(t);
    out[`omer/${NAME}/${day}`] = t.done();
  }
  return out;
}
/** A verse with te'amim in this rite: [16] there too, or null if nothing changes in it. */
function verse(text) {
  const s = { text };
  return change(s, /(?<![א-ת])[ולבכמש]?זכר(?![א-ת])/, vowel('ז', TSERE, SEGOL), holds('ז', TSERE)) ? s.text : null;
}
module.exports = { NAME, BASE, make, verse };
