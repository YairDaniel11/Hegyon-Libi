// Marks of the corpus that are no words and say nothing to the reader: empty brackets ("[][]" at
// the head of ברכת המזון), lines of "=====", the ornament ❖ and a lone ◌. They are taken out here,
// before anything is computed from the texts, so the places of the verses fit what is shown.
// The marks that the app fills with words (":=:=" for the sick, "::::" for the Omer) stay.
// No letter, vowel, te'am or punctuation is changed.
'use strict';
const LETTER = /[\p{L}\p{N}]/u;
const FILLED = /:=:=|:{3,}/;
/** ":-:-" stands where the verses of the day's offerings belong (מוסף of סוכות): the corpus lacks them. */
const LACKS = /^\s*:-:-\s*$/;
const NOTE = '(פסוקי הקרבנות של היום חסרים כאן במקור)';

/** Cleans the plugin's chunks, in place; returns how many segments were changed and dropped. */
function cleanMarks(chunks) {
  let changed = 0, dropped = 0;
  for (const segs of Object.values(chunks)) {
    if (!Array.isArray(segs)) continue;
    for (let i = segs.length - 1; i >= 0; i--) {
      const s = segs[i], t = String(s.text == null ? '' : s.text);
      if (LACKS.test(t)) { s.kind = 'instruction'; s.text = NOTE; changed++; continue; }
      let n = t.replace(/\[\s*\]|\(\s*\)|[\u2756\u25CC]/g, '');
      if (/^[ \t]*={3,}[ \t]*$/m.test(n)) n = n.split('\n').filter(l => !/^[ \t\r]*={3,}[ \t\r]*$/.test(l)).join('\n').replace(/\s+$/, '');
      if (!LETTER.test(n) && !FILLED.test(n) && t.trim()) { segs.splice(i, 1); dropped++; continue; }
      if (n !== t) { s.text = n; changed++; }
    }
  }
  return [changed, dropped];
}
module.exports = { cleanMarks };
