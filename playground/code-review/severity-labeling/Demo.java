import java.util.List;
import java.util.regex.Pattern;

/** Merge gate kecil untuk komentar review bergaya Conventional Comments. Jalankan: java Demo.java */
public class Demo {

    enum Verdict { BLOCKING, NON_BLOCKING, UNLABELED }

    // <label> [(decorations)]: <subject>
    private static final Pattern FORMAT = Pattern.compile(
            "^(praise|nitpick|suggestion|issue|todo|question|thought|chore|note)\\s*(?:\\(([^)]*)\\))?:\\s*.+");

    static Verdict classify(String comment) {
        var m = FORMAT.matcher(comment);
        if (!m.matches()) return Verdict.UNLABELED;
        var decorations = m.group(2) == null ? List.<String>of() : List.of(m.group(2).split("\\s*,\\s*"));
        if (decorations.contains("non-blocking")) return Verdict.NON_BLOCKING;
        if (decorations.contains("blocking")) return Verdict.BLOCKING;
        // Default tanpa decoration: ini kesepakatan tim di demo, bukan aturan spec.
        return switch (m.group(1)) {
            case "issue", "todo", "chore" -> Verdict.BLOCKING;
            default -> Verdict.NON_BLOCKING;
        };
    }

    static void report(String title, List<String> comments) {
        System.out.println("== " + title);
        comments.forEach(c -> System.out.printf("  %-13s %s%n", classify(c), c));
        var blocking = comments.stream().filter(c -> classify(c) == Verdict.BLOCKING).count();
        var unlabeled = comments.stream().filter(c -> classify(c) == Verdict.UNLABELED).count();
        System.out.printf("  blocking=%d unlabeled=%d%n%n", blocking, unlabeled);
    }

    public static void main(String[] args) {
        report("Sebelum: semua komentar terlihat sama penting", List.of(
                "rename `amt` jadi `amount`",
                "ini kalau client retry bisa refund dua kali",
                "mending pakai record",
                "import tidak dipakai"));

        report("Sesudah: author tahu mana yang menahan merge", List.of(
                "nitpick: rename `amt` jadi `amount`",
                "issue (blocking): retry dari client bisa refund dua kali, belum ada idempotency key",
                "suggestion (non-blocking): `RefundRequest` cocok jadi record",
                "chore (non-blocking): hapus import yang tidak dipakai",
                "praise: test untuk partial refund jelas banget"));

        check("issue: x", Verdict.BLOCKING);
        check("issue (non-blocking): x", Verdict.NON_BLOCKING);
        check("suggestion (security, blocking): x", Verdict.BLOCKING);
        check("nitpick: x", Verdict.NON_BLOCKING);
        check("tolong benerin", Verdict.UNLABELED);
    }

    private static void check(String comment, Verdict expected) {
        if (classify(comment) != expected) throw new AssertionError(comment + " -> " + classify(comment));
    }
}
