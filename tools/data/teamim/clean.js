// The Tanakh as Sefaria exports it ("Miqra according to the Masorah") -> plain verses.
'use strict';
/** One verse: the qere only, without notes, section marks and markup. */
function clean(raw) {
  let s = String(raw);
  s = s.replace(/<sup class="footnote-marker">[\s\S]*?<\/sup>/g, '').replace(/<i class="footnote">[\s\S]*?<\/i>/g, '');
  s = s.replace(/<span class="mam-spi-[a-z]+">[\s\S]*?<\/span>/g, '');
  s = s.replace(/<span class="mam-kq">\s*<span class="mam-kq-k">[\s\S]*?<\/span>\s*<span class="mam-kq-q">\[?([\s\S]*?)\]?<\/span>\s*<\/span>/g, '$1');
  s = s.replace(/<span class="mam-kq">\s*<span class="mam-kq-q">\[?([\s\S]*?)\]?<\/span>\s*<span class="mam-kq-k">[\s\S]*?<\/span>\s*<\/span>/g, '$1');
  s = s.replace(/&thinsp;|&nbsp;/g, ' ').replace(/<br\s*\/?>/g, ' ').replace(/<[^>]+>/g, '');
  // signs that need special fonts, written as every siddur has them:
  // kamatz katan -> kamatz, holam haser for vav -> holam, and the joiner that has no shape
  s = s.replace(/\u05C7/g, '\u05B8').replace(/\u05BA/g, '\u05B9').replace(/\u034F/g, '');
  s = s.replace(/\s*׀\s*/g, ' ׀ ').replace(/׃/g, ':').replace(/\s+/g, ' ').trim();
  return s;
}
module.exports = { clean };
