const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const labels = require('../kz-ar-labels.js');

test('uses the screenshot spellings and accepts provider aliases', () => {
  const cases = {
    'Al-Gharafa Sports Club': 'الغرافة', 'Al Nassr': 'النصر',
    'Al Ahli SC': 'الأهلي', 'Shabab Al Ahli': 'شباب الأهلي',
    'Wolverhampton Wanderers FC': 'وولفرهامبتون', 'Queens Park Rangers FC': 'كوينز بارك رينجرز',
    QPR: 'كوينز بارك رينجرز', 'Sheffield Utd': 'شيفيلد يونايتد', Millwall: 'ميلوال',
    'Man City': 'مانشستر سيتي', 'Real Madrid CF': 'ريال مدريد',
    'F.C. Nouadhibou': 'نواذيبو', 'Bodø/Glimt': 'بودو غليمت', 'FC Bayern München': 'بايرن ميونخ',
    'Shaktar': 'شاختار دونيتسك', 'Al-Hilal Omdurman': 'الهلال أم درمان'
  };
  for (const [source, expected] of Object.entries(cases)) {
    assert.equal(labels.team(source, 'ar-SA'), expected, source);
    assert.equal(labels.team(source, 'en'), source);
  }
});

test('prefers explicit Arabic provider labels, handles ambiguous clubs, and preserves original for English', () => {
  assert.equal(labels.team('Al Ahli SC', 'ar', {arabicName:'الأهلي جدة'}), 'الأهلي جدة');
  assert.equal(labels.team('Al Ahli SC', 'ar', {arabicName:'Al Ahli'}), 'الأهلي');
  assert.equal(labels.team('Al Ahli SC', 'ar', {league:'qa'}), 'الأهلي القطري');
  assert.equal(labels.team('Al Nassr', 'en-GB', {arabicName:'النصر'}), 'Al Nassr');
  assert.equal(labels.team('Al Hilal', 'ar', {league:'sd'}), 'الهلال أم درمان');
  assert.equal(labels.team('الهلال', 'ar'), 'الهلال');
  assert.equal(labels.team('العين FC', 'ar'), 'العين');
  assert.equal(labels.team(null, 'ar'), '');
});

test('transliterates unknown teams without hiding qualifiers', () => {
  assert.equal(labels.team('Tottenham U21', 'ar'), 'توتنهام تحت 21');
  assert.equal(labels.team('Brazil Under-20', 'ar'), 'البرازيل تحت 20');
  assert.equal(labels.team('AS Roma (Women)', 'ar'), 'روما للسيدات');
  assert.equal(labels.team('Barcelona B', 'ar'), 'برشلونة الرديف');
  assert.equal(labels.team('Yokohama F. Marinos', 'ar'), 'يوكوهاما إف. مارينوس');
  assert.equal(labels.team('Tokyo Verdy', 'ar'), 'توكيو فيردي');
  for (const name of ['Saint-Nazaire Rangers', 'F.C. Zabrze', 'Riverbank Town FC']) {
    const result = labels.team(name, 'ar');
    assert.match(result, /\p{Script=Arabic}/u);
    assert.doesNotMatch(result, /\p{Script=Latin}/u);
  }
});

test('covers all Latin team names currently shipped across match and standings snapshots', (t) => {
  const names = new Set();
  for (const file of ['fixtures.json', 'sportscore-fixtures.json', 'friendlies.json', 'standings.json']) {
    const data = require('../data/' + file);
    for (const m of data.matches || []) {names.add(m.home); names.add(m.away);}
    for (const rows of Object.values(data.leagues || {}))
      for (const r of rows) names.add(r.team);
  }
  let checked = 0;
  for (const name of names) {
    if (typeof name !== 'string' || !/\p{Script=Latin}/u.test(name)) continue;
    const ar = labels.team(name, 'ar');
    assert.match(ar, /\p{Script=Arabic}/u, name);
    assert.doesNotMatch(ar, /\p{Script=Latin}/u, name);
    assert.equal(labels.team(name, 'en'), name.trim());
    checked++;
  }
  assert.ok(checked > 200, 'expected the fixture and standings coverage to exceed 200 team variants');
  t.diagnostic('Verified ' + checked + ' distinct shipped Latin team labels');
});

test('competition codes, known names, and both search spellings are supported', () => {
  assert.equal(labels.competition('eng2', 'ar'), 'دوري البطولة الإنجليزية');
  assert.equal(labels.competition('AFC Champions League Elite', 'ar'), 'دوري أبطال آسيا للنخبة');
  assert.equal(labels.competition('sa', 'ar', 'Saudi Pro League'), 'الدوري السعودي للمحترفين');
  assert.equal(labels.competition('sa', 'en', 'Saudi Pro League'), 'Saudi Pro League');
  assert.equal(labels.competition('champion', 'ar', 'Japan Premier League').match(/\p{Script=Latin}/u), null);
  assert.deepEqual(labels.searchKeys('Real Madrid', 'ar'), ['Real Madrid', 'ريال مدريد']);
});

test('exposes global API when run as an ordinary browser script', () => {
  const sandbox = {};
  vm.createContext(sandbox);
  vm.runInContext(fs.readFileSync(path.join(__dirname,'../kz-ar-labels.js'), 'utf8'),sandbox);
  assert.equal(sandbox.KoraArabicLabels.team('Arsenal', 'ar'), 'أرسنال');
});
