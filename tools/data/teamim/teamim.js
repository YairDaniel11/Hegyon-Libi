// Finds whole verses of the Tanakh inside the prayer texts and gives them with their te'amim.
//
// The words of a prayer are compared with the words of the Tanakh letter by letter, without
// nikud, te'amim and punctuation; ו and י inside a word may be there or not (full or short
// spelling). Only a verse that is there whole, word for word, is replaced, with the verse as it
// is in the source file (tanakh.txt). Nothing is written, completed or guessed: a verse that is
// not found stays as the prayer has it, and so does a verse whose te'amim are not certain,
// because the same words are more than one verse and nothing next to it tells which.
'use strict';
const fs = require('fs');

const FINAL = { 'ך': 'כ', 'ם': 'מ', 'ן': 'נ', 'ף': 'פ', 'ץ': 'צ' };
const isMark = c => (c >= '\u0591' && c <= '\u05BD') || c === '\u05BF' || c === '\u05C1' || c === '\u05C2' || c === '\u05C4' || c === '\u05C5' || c === '\u05C7' || c === '\u034F';
const isLetter = c => c >= 'א' && c <= 'ת';

/** The words of a text: letters only, and where each begins and ends in it. */
function words(text) {
  const out = [];
  let i = 0;
  while (i < text.length) {
    if (text[i] === '<') { const e = text.indexOf('>', i); if (e > 0) { out.push({ tag: true, from: i, to: e + 1 }); i = e + 1; continue; } }
    if (!isLetter(text[i])) { i++; continue; }
    const from = i;
    let s = '';
    while (i < text.length && (isLetter(text[i]) || isMark(text[i]))) { if (isLetter(text[i])) s += FINAL[text[i]] || text[i]; i++; }
    // הללו יה is written as one word or as two
    const p = out[out.length - 1];
    if (s === 'יה' && p && p.s === 'הללו' && /^[\s\u05BE-]*$/.test(text.slice(p.to, from))) {
      p.s = 'הללויה'; p.k = loose(p.s); p.to = i; p.t = text.slice(p.from, i);
      continue;
    }
    out.push({ s, k: loose(s), t: text.slice(from, i), from, to: i });
  }
  return out;
}
/** The word without ו and י inside it (the first and last letters always count: זכרני, זכרנו). */
function loose(s) {
  if (s === 'יהוה' || s === 'יי') return 'יהוה';
  return s.length < 3 ? s : s[0] + s.slice(1, -1).replace(/[וי]/g, '') + s[s.length - 1];
}

/** tanakh.txt: "book|chapter|verse<TAB>text", in order. */
function load(file) {
  const verses = [], first = new Map();
  let prev = null;
  for (const l of fs.readFileSync(file, 'utf8').split('\n')) {
    if (!l || l[0] === '#') continue;
    const [ref, text] = l.split('\t');
    const [book, ch, v] = ref.split('|');
    const w = words(text);
    const it = { id: verses.length, ref, book, ch: +ch, v: +v, text, w, prev: null, next: null };
    if (prev && prev.book === book && ((prev.ch === it.ch && prev.v === it.v - 1) || (it.v === 1 && prev.ch === it.ch - 1))) { it.prev = prev; prev.next = it; }
    prev = it;
    verses.push(it);
    const k = w.slice(0, 2).map(x => x.k).join(' ');
    if (!first.has(k)) first.set(k, []);
    first.get(k).push(it);
  }
  return { verses, first };
}

// the letters and te'amim alone (without the meteg, which is not one of them)
const bare = t => t.replace(/[^\u0591-\u05AEא-ת]/g, '');
// a word's letters and vowels alone, so words that sound the same are the same
const sound = t => t.replace(/[\u0591-\u05AF\u05BD]/g, '').replace(/[^\u05B0-\u05C7א-ת]/g, '');

/**
 * The verses inside [text]: [{ from, to, verse }], in order, without overlaps.
 * [skipped] gets the places left as they are because the verse is not certain.
 */
function find(lib, text, skipped, candidates) {
  const w = words(text);
  // at[i] = the verses that are whole from word i
  const at = w.map((x, i) => {
    if (x.tag || i + 1 >= w.length || w[i + 1].tag) return null;
    const c = lib.first.get(x.k + ' ' + w[i + 1].k);
    if (!c) return null;
    const ok = c.filter(v => v.w.length >= 3 && i + v.w.length <= w.length && v.w.every((y, j) => !w[i + j].tag && w[i + j].k === y.k));
    if (candidates) for (const v of ok) candidates.add(v.ref);
    return ok.length ? ok : null;
  });
  // how much of the verse's spelling and nikud is that of the text (0 to 1)
  const like = (v, i) => v.w.reduce((a, y, j) => a + (y.s === w[i + j].s ? 0.5 : 0) +
    (sound(y.t) === sound(text.slice(w[i + j].from, w[i + j].to)) ? 0.5 : 0), 0) / v.w.length;
  // the best way to cover the text: the most words, and verses that follow each other
  const n = w.length;
  const memo = new Map();
  function go(i, before) {
    while (i < n && !at[i]) { i++; before = null; }
    if (i >= n) return { score: 0, list: null };
    const key = i + '|' + (before ? before.ref : '');
    const m = memo.get(key);
    if (m) return m;
    let r = go(i + 1, null);
    for (const v of at[i]) {
      const next = go(i + v.w.length, v);
      const score = v.w.length * 10 + like(v, i) + (before && before.next === v ? 5 : 0) + next.score;
      if (score > r.score + 1e-9) r = { score, list: { i, v, next: next.list } };
    }
    memo.set(key, r);
    return r;
  }
  // the same words can be more than one verse, with other te'amim: certain if the verse before
  // or after it is its neighbour, or in its chapter, or if only it has the nikud of the text
  function certain(p, a, b) {
    const others = at[p.i].filter(v => v !== p.v && v.w.length === p.v.w.length && bare(v.text) !== bare(p.v.text));
    if (!others.length) return true;
    if (a && a.i + a.v.w.length === p.i && a.v.next === p.v) return true;
    if (b && p.i + p.v.w.length === b.i && p.v.next === b.v) return true;
    const near = x => x && (Math.abs(x.i - p.i) < 60);
    const same = v => [a, b].some(x => near(x) && x.v.book === v.book && x.v.ch === v.ch);
    if (same(p.v) && !others.some(same)) return true;
    return others.every(v => like(v, p.i) < like(p.v, p.i) - 0.04);
  }
  const out = [];
  const picked = [];
  for (let l = go(0, null).list; l; l = l.next) picked.push(l);
  picked.forEach((p, q) => {
    const from = w[p.i].from, last = w[p.i + p.v.w.length - 1];
    if (!certain(p, picked[q - 1], picked[q + 1])) {
      if (skipped) skipped.push({ text: text.slice(from, last.to), refs: at[p.i].map(v => v.ref) });
      return;
    }
    out.push({ from, to: last.to, verse: p.v, words: w.slice(p.i, p.i + p.v.w.length) });
  });
  return out;
}

/**
 * What to change in [text]: [{ from, to, verse, vf, vt }], the characters from..to become the
 * characters vf..vt of the verse. A verse with a line break inside it in the prayer is given in
 * parts, so that the break stays.
 */
function patches(lib, text, keep) {
  const out = [];
  for (const f of find(lib, text)) {
    // te'amim that the prayer has already stay as they are
    if (/[\u0591-\u05AE]/.test(text.slice(f.from, f.to)) || (keep && !keep(f))) continue;
    // the verse has its own end mark; the prayer's punctuation after it goes
    let to = f.to;
    while (to < text.length && /[:.,;׃]/.test(text[to])) to++;
    const vt = f.verse.text, vw = f.verse.w;
    let from = f.from, vf = 0;
    for (let j = 0; j + 1 < f.words.length; j++) {
      if (!/\n/.test(text.slice(f.words[j].to, f.words[j + 1].from))) continue;
      if (vt.slice(vw[j].to, vw[j + 1].from).includes('\u05BE')) continue;   // never break at a makaf
      out.push({ from, to: f.words[j].to, verse: f.verse, vf, vt: vt.slice(0, vw[j + 1].from).trimEnd().length });
      from = f.words[j + 1].from; vf = vw[j + 1].from;
    }
    out.push({ from, to, verse: f.verse, vf, vt: vt.length });
  }
  return out;
}

/** [text] after [ps]. */
function patch(text, ps) {
  let out = '', at = 0;
  for (const p of ps) { out += text.slice(at, p.from) + p.verse.text.slice(p.vf, p.vt); at = p.to; }
  return out + text.slice(at);
}

module.exports = { load, find, patches, patch, words, loose };
