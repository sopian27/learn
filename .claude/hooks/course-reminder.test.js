const test = require('node:test');
const assert = require('node:assert');
const { parseActiveCourses, daysSince, staleCourses } = require('./course-reminder.js');

const ROADMAP = [
  '# Course Aktif',
  '',
  '* **Mastering Claude — dari 0 sampai Expert** — `courses/mc/roadmap.md` — Status: **Selesai (2026-08-16)** — 8/8 module',
  '* **Character Development — Rendah Hati** — `courses/cd/roadmap.md` — Status: In Progress [progres-terakhir: 2026-09-12]',
  '* **Tanpa Penanda** — Status: In Progress',
  '',
  '# Course Disetujui — Siap Dimulai',
  '',
  '* **Course Lain** — Status: Not Started [progres-terakhir: 2026-01-01]',
].join('\n');

test('parse: ambil course dari bagian Course Aktif saja, nama sebelum " — "', () => {
  const names = parseActiveCourses(ROADMAP).map((c) => c.name);
  assert.deepStrictEqual(names, ['Mastering Claude', 'Character Development', 'Tanpa Penanda']);
});

test('parse: finished true bila baris memuat "Status: **Selesai"', () => {
  const [mc, cd] = parseActiveCourses(ROADMAP);
  assert.strictEqual(mc.finished, true);
  assert.strictEqual(cd.finished, false);
});

test('parse: baca penanda progres-terakhir, null bila tidak ada', () => {
  const [, cd, none] = parseActiveCourses(ROADMAP);
  assert.strictEqual(cd.lastProgress, '2026-09-12');
  assert.strictEqual(none.lastProgress, null);
});

test('parse: tahan CRLF', () => {
  const crlf = ROADMAP.replace(/\n/g, '\r\n');
  assert.deepStrictEqual(parseActiveCourses(crlf), parseActiveCourses(ROADMAP));
});

test('parse: penanda dengan tanggal tidak valid dianggap null', () => {
  const bad = '# Course Aktif\n* **X** [progres-terakhir: 2026-13-45]\n';
  assert.strictEqual(parseActiveCourses(bad)[0].lastProgress, null);
});

test('daysSince: hitung selisih hari', () => {
  assert.strictEqual(daysSince('2026-12-04', '2026-12-12'), 8);
  assert.strictEqual(daysSince('2026-12-05', '2026-12-12'), 7);
});

test('daysSince: tanggal masa depan dan tidak valid = null', () => {
  assert.strictEqual(daysSince('2026-12-13', '2026-12-12'), null);
  assert.strictEqual(daysSince('2026-13-45', '2026-12-12'), null);
});

test('stale: 7 hari tidak masuk, 8 hari masuk', () => {
  const mk = (lastProgress) => [{ name: 'A', finished: false, lastProgress }];
  assert.deepStrictEqual(staleCourses(mk('2026-12-05'), '2026-12-12'), []);
  assert.deepStrictEqual(staleCourses(mk('2026-12-04'), '2026-12-12'), [{ name: 'A', days: 8 }]);
});

test('stale: finished diabaikan, lastProgress null masuk dengan days null', () => {
  const courses = [
    { name: 'Done', finished: true, lastProgress: '2026-01-01' },
    { name: 'Unknown', finished: false, lastProgress: null },
  ];
  assert.deepStrictEqual(staleCourses(courses, '2026-12-12'), [{ name: 'Unknown', days: null }]);
});

test('stale: tanggal masa depan diperlakukan sebagai belum tercatat', () => {
  const courses = [{ name: 'F', finished: false, lastProgress: '2026-12-20' }];
  assert.deepStrictEqual(staleCourses(courses, '2026-12-12'), [{ name: 'F', days: null }]);
});

const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { pickQuote, dayOfYear } = require('./course-reminder.js');

function tmpDir() {
  return fs.mkdtempSync(path.join(os.tmpdir(), 'reminder-'));
}
function note(dir, name, body) {
  fs.writeFileSync(path.join(dir, name), body);
}

test('dayOfYear: 2026-12-12 = 346', () => {
  assert.strictEqual(dayOfYear('2026-12-12'), 346);
});

test('quote: folder tidak ada dan folder kosong = null', () => {
  assert.strictEqual(pickQuote(path.join(tmpDir(), 'nope'), 1), null);
  assert.strictEqual(pickQuote(tmpDir(), 1), null);
});

test('quote: ambil baris > "..." pertama tanpa penanda', () => {
  const dir = tmpDir();
  note(dir, 'a.md', '---\ndate: x\n---\n\n# Judul\n\n> "Contoh kutipan."\n\n**Sumber:** y\n');
  assert.strictEqual(pickQuote(dir, 1), 'Contoh kutipan.');
});

test('quote: deterministik, urut nama file, indeks dayOfYear % jumlah', () => {
  const dir = tmpDir();
  ['a', 'b', 'c'].forEach((n) => note(dir, `${n}.md`, `> "kutipan ${n}"\n`));
  assert.strictEqual(pickQuote(dir, 1), 'kutipan b');
  assert.strictEqual(pickQuote(dir, 4), 'kutipan b');
  assert.strictEqual(pickQuote(dir, 3), 'kutipan a');
});

test('quote: file tanpa baris kutipan dilewati, indeks dari file valid saja', () => {
  const dir = tmpDir();
  note(dir, 'a.md', 'tidak ada kutipan di sini\n');
  note(dir, 'b.md', '> "satu"\n');
  note(dir, 'c.md', '> "dua"\n');
  assert.strictEqual(pickQuote(dir, 0), 'satu');
  assert.strictEqual(pickQuote(dir, 1), 'dua');
});

test('quote: semua file tanpa kutipan = null', () => {
  const dir = tmpDir();
  note(dir, 'a.md', 'kosong\n');
  assert.strictEqual(pickQuote(dir, 1), null);
});
