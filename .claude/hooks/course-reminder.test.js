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

const { run } = require('./course-reminder.js');

function fixture({ roadmap, quotes = ['> "Kutipan uji."\n'], state } = {}) {
  const dir = tmpDir();
  const quotesDir = path.join(dir, 'quotes');
  fs.mkdirSync(quotesDir);
  quotes.forEach((q, i) => note(quotesDir, `q${i}.md`, q));
  const roadmapPath = path.join(dir, 'roadmap.md');
  if (roadmap !== undefined) fs.writeFileSync(roadmapPath, roadmap);
  const statePath = path.join(dir, 'state.json');
  if (state !== undefined) fs.writeFileSync(statePath, state);
  return { roadmapPath, quotesDir, statePath };
}
const STALE = '# Course Aktif\n* **Course A** — Status: In Progress [progres-terakhir: 2026-12-04]\n';

test('run: tidak ada course stagnan = "" dan state tidak ditulis', () => {
  const f = fixture({ roadmap: '# Course Aktif\n* **A** [progres-terakhir: 2026-12-10]\n' });
  assert.strictEqual(run({ ...f, today: '2026-12-12' }), '');
  assert.strictEqual(fs.existsSync(f.statePath), false);
});

test('run: course 8 hari = satu baris sesuai format, state lastShown = today', () => {
  const f = fixture({ roadmap: STALE });
  assert.strictEqual(
    run({ ...f, today: '2026-12-12' }),
    'Course A: 8 hari tanpa progres. "Kutipan uji." Lanjut, atau pause kalau memang perlu.'
  );
  assert.deepStrictEqual(JSON.parse(fs.readFileSync(f.statePath, 'utf8')), { lastShown: '2026-12-12' });
});

test('run: panggilan kedua di hari yang sama = ""', () => {
  const f = fixture({ roadmap: STALE });
  run({ ...f, today: '2026-12-12' });
  assert.strictEqual(run({ ...f, today: '2026-12-12' }), '');
});

test('run: state kemarin, hari baru = pengingat tampil lagi', () => {
  const f = fixture({ roadmap: STALE, state: '{"lastShown":"2026-12-11"}' });
  assert.match(run({ ...f, today: '2026-12-12' }), /^Course A: 8 hari/);
});

test('run: state bukan JSON valid = pengingat tetap tampil, state ditimpa JSON valid', () => {
  const f = fixture({ roadmap: STALE, state: '{rusak' });
  assert.match(run({ ...f, today: '2026-12-12' }), /^Course A: 8 hari/);
  assert.deepStrictEqual(JSON.parse(fs.readFileSync(f.statePath, 'utf8')), { lastShown: '2026-12-12' });
});

test('run: field hilang = "<Course>: tanggal progres belum tercatat"', () => {
  const f = fixture({ roadmap: '# Course Aktif\n* **B** — Status: In Progress\n' });
  assert.strictEqual(run({ ...f, today: '2026-12-12' }), 'B: tanggal progres belum tercatat');
});

test('run: quotes kosong = baris tanpa bagian kutipan', () => {
  const f = fixture({ roadmap: STALE, quotes: [] });
  assert.strictEqual(
    run({ ...f, today: '2026-12-12' }),
    'Course A: 8 hari tanpa progres. Lanjut, atau pause kalau memang perlu.'
  );
});

test('run: roadmap tidak ada = satu baris peringatan, tidak melempar, state tidak ditulis', () => {
  const f = fixture({});
  const out = run({ ...f, today: '2026-12-12' });
  assert.match(out, /^Pengingat course: .*roadmap/);
  assert.strictEqual(out.includes('\n'), false);
  assert.strictEqual(fs.existsSync(f.statePath), false);
});

test('run: roadmap tanpa bagian Course Aktif = satu baris peringatan', () => {
  const f = fixture({ roadmap: '# Lain\n* **X**\n' });
  assert.match(run({ ...f, today: '2026-12-12' }), /^Pengingat course: .*Course Aktif/);
});

test('run: course finished tidak muncul', () => {
  const f = fixture({ roadmap: '# Course Aktif\n* **Done** — Status: **Selesai (2026-08-16)**\n' });
  assert.strictEqual(run({ ...f, today: '2026-12-12' }), '');
});

test('run: state tidak bisa ditulis (path = direktori) = pengingat tetap dikembalikan, tidak melempar', () => {
  const f = fixture({ roadmap: STALE });
  fs.mkdirSync(f.statePath);
  assert.match(run({ ...f, today: '2026-12-12' }), /^Course A: 8 hari/);
});

test('parse: Status Paused ditandai finished, dengan atau tanpa bold', () => {
  const text = '# Course Aktif\n* **P1** — Status: Paused (2026-12-15)\n* **P2** — Status: **Paused**\n';
  assert.deepStrictEqual(parseActiveCourses(text).map((c) => c.finished), [true, true]);
});
