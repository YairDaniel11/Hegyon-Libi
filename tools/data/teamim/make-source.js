// Makes the two source files of teamim.js. Run by hand when the prayer texts change; the
// results are kept in git, so a build needs no download and always has the same text.
//
//   node tools/data/teamim/make-source.js <dir> <texts dir>
//
// <dir>: files of Sefaria's public export (https://github.com/Sefaria/Sefaria-Export):
//   mam__<Book>.json   Tanakh/<part>/<Book>/Hebrew/Miqra according to the Masorah.json
//   siddur-edot.json   Liturgy/Siddur/Siddur Edot HaMizrach/Hebrew/merged.json
// <texts dir>: app/build/siddur/data/texts, made by tools/prepare.sh
//
// tanakh.txt: every verse whose words are found in the prayers, as in the source.
// siddur-edot.txt: the verses that the siddur itself prints with te'amim (only their places:
//   no text is taken from it).
'use strict';
const fs = require('fs'), path = require('path');
const { clean } = require('./clean.js');
const T = require('./teamim.js');
const [DIR, TEXTS] = process.argv.slice(2);
const BOOKS = [['Genesis', 'בראשית'], ['Exodus', 'שמות'], ['Leviticus', 'ויקרא'], ['Numbers', 'במדבר'], ['Deuteronomy', 'דברים'],
  ['Joshua', 'יהושע'], ['Judges', 'שופטים'], ['I Samuel', 'שמואל א'], ['II Samuel', 'שמואל ב'], ['I Kings', 'מלכים א'], ['II Kings', 'מלכים ב'],
  ['Isaiah', 'ישעיהו'], ['Jeremiah', 'ירמיהו'], ['Ezekiel', 'יחזקאל'], ['Hosea', 'הושע'], ['Joel', 'יואל'], ['Amos', 'עמוס'], ['Obadiah', 'עובדיה'],
  ['Jonah', 'יונה'], ['Micah', 'מיכה'], ['Nahum', 'נחום'], ['Habakkuk', 'חבקוק'], ['Zephaniah', 'צפניה'], ['Haggai', 'חגי'], ['Zechariah', 'זכריה'],
  ['Malachi', 'מלאכי'], ['Psalms', 'תהלים'], ['Proverbs', 'משלי'], ['Job', 'איוב'], ['Song of Songs', 'שיר השירים'], ['Ruth', 'רות'],
  ['Lamentations', 'איכה'], ['Ecclesiastes', 'קהלת'], ['Esther', 'אסתר'], ['Daniel', 'דניאל'], ['Ezra', 'עזרא'], ['Nehemiah', 'נחמיה'],
  ['I Chronicles', 'דברי הימים א'], ['II Chronicles', 'דברי הימים ב']];
const all = [];
for (const [en, he] of BOOKS) {
  const j = JSON.parse(fs.readFileSync(path.join(DIR, `mam__${en}.json`), 'utf8'));
  if (j.versionTitle !== 'Miqra according to the Masorah') throw new Error('not the expected edition: ' + en);
  j.text.forEach((c, i) => c.forEach((v, k) => all.push(`${he}|${i + 1}|${k + 1}\t${clean(v)}`)));
}
const tmp = path.join(__dirname, 'all.tmp');
fs.writeFileSync(tmp, all.join('\n') + '\n');
const lib = T.load(tmp);
fs.unlinkSync(tmp);

const used = new Set();
(function walk(d) {
  for (const f of fs.readdirSync(d).sort()) {
    const p = path.join(d, f);
    if (fs.statSync(p).isDirectory()) { walk(p); continue; }
    for (const l of fs.readFileSync(p, 'utf8').split('\n')) {
      const t = l.split('\t')[1];
      if (t && l[0] !== 'h' && l[0] !== 'i') T.find(lib, t.replace(/\u2028/g, '\n'), null, used);
    }
  }
})(TEXTS);
const lines = all.filter(l => used.has(l.split('\t')[0]));
const odd = lines.filter(l => /[^\u0591-\u05EA :]/.test(l.split('\t')[1]));
if (odd.length) throw new Error('signs that are not expected:\n' + odd.join('\n'));
fs.writeFileSync(path.join(__dirname, 'tanakh.txt'),
  '# מקרא על פי המסורה (Miqra according to the Masorah), he.wikisource.org, CC BY-SA, from Sefaria-Export.\n' +
  '# Only the verses that are in the prayers. Changes: the qere without the ketiv, no notes or section marks.\n' +
  '# Made by make-source.js: do not edit by hand.\n' + lines.join('\n') + '\n');

const inSiddur = new Set();
(function walk(o) {
  if (typeof o === 'string') {
    const t = o.replace(/<br\s*\/?>/g, '\n').replace(/<[^>]+>/g, '').replace(/&nbsp;|&thinsp;/g, ' ');
    for (const f of T.find(lib, t)) {
      const s = t.slice(f.from, f.to);
      if ((s.match(/[\u0591-\u05AE]/g) || []).length >= f.words.length / 2) inSiddur.add(f.verse.ref);
    }
  } else if (o && typeof o === 'object') Object.values(o).forEach(walk);
})(JSON.parse(fs.readFileSync(path.join(DIR, 'siddur-edot.json'), 'utf8')).text);
const refs = lines.map(l => l.split('\t')[0]).filter(r => inSiddur.has(r));
fs.writeFileSync(path.join(__dirname, 'siddur-edot.txt'),
  '# Verses printed with te\'amim in "Siddur Edot HaMizrach" (Sefaria, the siddur that Otzaria has).\n' +
  '# Made by make-source.js: do not edit by hand.\n' + refs.join('\n') + '\n');
console.log(`${lines.length} verses, ${refs.length} of them with te'amim in the siddur`);
