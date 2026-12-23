// Passages that the corpus writes on one line, though the printed siddurim (Siddur Ashkenaz and
// Siddur Sefard at Sefaria, the ones Otzaria has) begin a new one. An empty line is put between
// the last words of the first and the first words of the second. No word is changed.
// (Everywhere else the corpus has the empty lines itself; the app shows them, see Render.kt.)
'use strict';
const T = require('./teamim/teamim.js');

const RULES = [
  // ויברך דוד (דברי הימים) | אתה הוא ה' לבדך (נחמיה): a section of its own in Siddur Ashkenaz
  { where: /^weekday\/ashkenaz\/shacharit$/, end: 'לשם תפארתך', start: 'אתה הוא יהוה לבדך' },
  // ויהי נעם (the end of psalm 90) | ישב בסתר (psalm 91)
  { where: /^weekday\/(ashkenaz|sfard)\/arvit$/, end: 'ידינו כוננהו', start: 'ישב בסתר עליון' },
  { where: /^extras\/kriat_shema_al_hamita\/(ashkenaz|sfard)$/, end: 'ידינו כוננהו', start: 'ישב בסתר עליון' },
];
const key = s => T.words(s).map(w => w.k).join(' ');

/** Applies the rules to the plugin's chunks, in place; fails if one of them finds nothing. */
function addBreaks(chunks) {
  for (const r of RULES) {
    const e = key(r.end), s = key(r.start), ne = e.split(' ').length, ns = s.split(' ').length;
    for (const [k, segs] of Object.entries(chunks)) {
      if (!r.where.test(k)) continue;
      let n = 0;
      for (const sg of segs) {
        if (sg.kind === 'header' || sg.kind === 'instruction' || !sg.text) continue;
        const w = T.words(sg.text).filter(x => !x.tag);
        for (let j = w.length - ns; j >= ne; j--) {
          if (w.slice(j, j + ns).map(x => x.k).join(' ') !== s || w.slice(j - ne, j).map(x => x.k).join(' ') !== e) continue;
          const gap = sg.text.slice(w[j - 1].to, w[j].from);
          if (gap.includes('\n')) continue;
          sg.text = sg.text.slice(0, w[j - 1].to) + gap.trimEnd() + '\n\n' + sg.text.slice(w[j].from);
          n++;
        }
      }
      if (!n) throw new Error('no place for the break before "' + r.start + '" in ' + k);
    }
  }
}
module.exports = { addBreaks };
