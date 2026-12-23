// Makes app/src/main/assets/psalms.txt, the text of ספר תהילים with te'amim. Run by hand; the result is kept in git.
//   node tools/data/psalms.js <file>
// <file>: "Tanach with Ta'amei Hamikra.json" of Psalms, from Sefaria's public export (public domain; the Leningrad
// Codex by tanach.us): https://storage.googleapis.com/sefaria-export/json/Tanakh/Writings/Psalms/Hebrew/
// A line is a verse, and an empty line stands between two chapters.
'use strict';
const fs = require('fs'), path = require('path');
const book = JSON.parse(fs.readFileSync(process.argv[2], 'utf8'));
if (!/public domain/i.test(book.license || '')) throw new Error('not the public domain text: ' + book.license);
const chapters = book.text.map((c) => c.map((v) => v.replace(/<[^>]*>/g, '').replace(/&(nbsp|thinsp);/g, ' ').replace(/\s+/g, ' ').trim()));
if (chapters.length !== 150 || chapters.some((c) => !c.length || c.some((v) => !v))) throw new Error('not 150 whole chapters');
if (chapters[118].length !== 176) throw new Error('קיט has 176 verses, not ' + chapters[118].length);
const out = path.join(__dirname, '../../app/src/main/assets/psalms.txt');
fs.writeFileSync(out, chapters.map((c) => c.join('\n')).join('\n\n') + '\n');
console.log(chapters.length, 'chapters,', chapters.flat().length, 'verses');
