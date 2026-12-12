const fs = require('node:fs');
const path = require('node:path');

const MS_PER_DAY = 86400000;

function parseIsoDate(iso) {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(iso);
  if (!m) return null;
  const [y, mo, d] = [Number(m[1]), Number(m[2]), Number(m[3])];
  const ms = Date.UTC(y, mo - 1, d);
  const back = new Date(ms);
  // Date.UTC meluap diam-diam (bulan 13 jadi tahun depan); round-trip menangkapnya.
  if (back.getUTCFullYear() !== y || back.getUTCMonth() !== mo - 1 || back.getUTCDate() !== d) return null;
  return ms;
}

function daysSince(isoDate, today) {
  const from = parseIsoDate(isoDate);
  const to = parseIsoDate(today);
  if (from === null || to === null || from > to) return null;
  return Math.round((to - from) / MS_PER_DAY);
}

function parseActiveCourses(roadmapText) {
  const lines = roadmapText.replace(/\r\n/g, '\n').split('\n');
  const start = lines.findIndex((l) => /^# Course Aktif\b/.test(l));
  if (start === -1) return [];
  const courses = [];
  for (let i = start + 1; i < lines.length && !/^# /.test(lines[i]); i++) {
    const bold = /^\* \*\*(.+?)\*\*/.exec(lines[i]);
    if (!bold) continue;
    const marker = /\[progres-terakhir: (\d{4}-\d{2}-\d{2})\]/.exec(lines[i]);
    courses.push({
      name: bold[1].split(' — ')[0],
      finished: /Status:\s*\**\s*(Selesai|Paused)/i.test(lines[i]),
      lastProgress: marker && parseIsoDate(marker[1]) !== null ? marker[1] : null,
    });
  }
  return courses;
}

function staleCourses(courses, today, threshold = 7) {
  const stale = [];
  for (const c of courses) {
    if (c.finished) continue;
    const days = c.lastProgress === null ? null : daysSince(c.lastProgress, today);
    if (days === null || days > threshold) stale.push({ name: c.name, days });
  }
  return stale;
}

function dayOfYear(isoDate) {
  const ms = parseIsoDate(isoDate);
  const year = new Date(ms).getUTCFullYear();
  return Math.round((ms - Date.UTC(year, 0, 0)) / MS_PER_DAY);
}

function pickQuote(quotesDir, day) {
  let files;
  try {
    files = fs.readdirSync(quotesDir).filter((f) => f.endsWith('.md')).sort();
  } catch {
    return null;
  }
  const quotes = [];
  for (const f of files) {
    try {
      const m = /^> "(.+)"\s*$/m.exec(fs.readFileSync(path.join(quotesDir, f), 'utf8'));
      if (m) quotes.push(m[1]);
    } catch {
      // file tak terbaca dilewati; satu catatan rusak tidak boleh mematikan pengingat
    }
  }
  return quotes.length === 0 ? null : quotes[day % quotes.length];
}

function readLastShown(statePath) {
  try {
    return JSON.parse(fs.readFileSync(statePath, 'utf8')).lastShown ?? null;
  } catch {
    return null;
  }
}

function run({ roadmapPath, quotesDir, statePath, today }) {
  if (readLastShown(statePath) === today) return '';

  let roadmap;
  try {
    roadmap = fs.readFileSync(roadmapPath, 'utf8');
  } catch {
    return `Pengingat course: roadmap tidak bisa dibaca (${roadmapPath}).`;
  }
  if (!/^# Course Aktif\b/m.test(roadmap)) {
    return 'Pengingat course: bagian "Course Aktif" tidak ditemukan di roadmap.';
  }

  const stale = staleCourses(parseActiveCourses(roadmap), today);
  if (stale.length === 0) return '';

  const quote = pickQuote(quotesDir, dayOfYear(today));
  const quotePart = quote ? ` "${quote}"` : '';
  const text = stale
    .map((c) =>
      c.days === null
        ? `${c.name}: tanggal progres belum tercatat`
        : `${c.name}: ${c.days} hari tanpa progres.${quotePart} Lanjut, atau pause kalau memang perlu.`
    )
    .join('\n');

  // State hanya ditulis saat ada yang ditampilkan, supaya hari bersih tidak mengunci pengingat besok.
  try {
    fs.writeFileSync(statePath, JSON.stringify({ lastShown: today }));
  } catch {
    // kunci tak tertulis (EPERM/EBUSY/direktori): pengingat boleh berulang hari ini, lebih baik daripada diam selamanya
  }
  return text;
}

function localToday() {
  const d = new Date();
  const pad = (n) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

if (require.main === module) {
  const root = path.resolve(__dirname, '..', '..');
  // DIAGNOSTIK SEMENTARA: hapus setelah masalah "pengingat tidak muncul" selesai.
  fs.appendFileSync(
    path.join(root, '.claude', 'reminder-debug.log'),
    `${new Date().toISOString()} cwd=${process.cwd()} proj=${process.env.CLAUDE_PROJECT_DIR} node=${process.version}\n`
  );
  const out = run({
    roadmapPath: path.join(root, 'progress', 'roadmap.md'),
    quotesDir: 'C:\\Users\\eluon\\OneDrive\\Documents\\Obsidian Vault\\quotes',
    statePath: path.join(root, '.claude', 'reminder-state.json'),
    today: localToday(),
  });
  if (out) process.stdout.write(out + '\n');
}

module.exports = { parseActiveCourses, daysSince, staleCourses, dayOfYear, pickQuote, run };
