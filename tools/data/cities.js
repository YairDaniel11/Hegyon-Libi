// Makes the table of cities in zmanim/Cities.kt from GeoNames (geonames.org, CC BY 4.0): place, height and time zone.
//   npm pack cities-with-1000 && tar xzf cities-with-1000-*.tgz && node tools/data/cities.js package/cities1000.txt
// (or cities1000.txt of https://download.geonames.org/export/dump/). It prints the table.
// Two cities are not in that file; their place is from their Wikipedia articles, and the height of אלעד is an estimate.
// Height is used for sunrise and sunset in ארץ ישראל only, so it is 0 abroad, and 0 below the sea.
'use strict';
const fs = require('fs');
const CITIES = {
  281184: 'jerusalem ירושלים', 295514: 'bnei_brak בני ברק', 293397: 'tel_aviv תל אביב', 293918: 'petah_tikva פתח תקווה',
  8199378: 'modiin_illit מודיעין עילית', 295432: 'beit_shemesh בית שמש', 294801: 'haifa חיפה', 294071: 'netanya נתניה',
  293807: 'raanana רעננה', 293725: 'rehovot רחובות', 295629: 'ashdod אשדוד', 295620: 'ashkelon אשקלון',
  293842: 'kiryat_gat קרית גת', 294068: 'netivot נתיבות', 295530: 'beer_sheva באר שבע', 293100: 'safed צפת', 293322: 'tiberias טבריה',
  5128581: 'new_york ניו יורק', 5100280: 'lakewood לייקווד', 5127315: 'monsey מונסי', 4164138: 'miami מיאמי', 4887398: 'chicago שיקגו',
  5368361: "los_angeles לוס אנג'לס", 6077243: 'montreal מונטריאול', 6167865: 'toronto טורונטו', 2643743: 'london לונדון',
  2643123: "manchester מנצ'סטר", 2803138: 'antwerp אנטוורפן', 2988507: 'paris פריז', 524901: 'moscow מוסקבה',
  993800: 'johannesburg יוהנסבורג', 3435910: 'buenos_aires בואנוס איירס', 2158177: 'melbourne מלבורן',
};
const HERE = 'Asia/Jerusalem';
const rows = [
  ['elad', 'אלעד', 32.0522, 34.9511, 150, HERE],
  ['beitar_illit', 'ביתר עילית', 31.6978, 35.1156, 700, HERE],
];
for (const line of fs.readFileSync(process.argv[2], 'utf8').split('\n')) {
  const c = line.split('\t');
  if (!CITIES[c[0]]) continue;
  const [, id, name] = CITIES[c[0]].match(/^(\S+) (.*)$/);
  const zone = c[17];
  rows.push([id, name, +c[4], +c[5], zone === HERE ? Math.max(0, +c[16]) : 0, zone]);
}
if (rows.length !== Object.keys(CITIES).length + 2) throw new Error('a city is missing: ' + rows.length);
// ירושלים, then ארץ ישראל and then the world, each by the alef-bet
const rank = (r) => (r[0] === 'jerusalem' ? 0 : r[5] === HERE ? 1 : 2);
rows.sort((a, b) => rank(a) - rank(b) || a[1].localeCompare(b[1], 'he'));
for (const r of rows) console.log([r[1], r[0], r[2].toFixed(4), r[3].toFixed(4), r[4], r[5]].join(' | '));
