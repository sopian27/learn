import java.util.List;

public class PrSizeDemo {

    record FileChange(String path, int added, int deleted, String concern) {}

    // Generated file tidak dibaca manusia, jadi tidak dihitung sebagai beban review.
    static boolean generated(String path) {
        return path.endsWith(".lock") || path.endsWith("package-lock.json") || path.contains("/generated/");
    }

    static int reviewableLines(List<FileChange> pr) {
        return pr.stream().filter(f -> !generated(f.path())).mapToInt(f -> f.added() + f.deleted()).sum();
    }

    static long concerns(List<FileChange> pr) {
        return pr.stream().filter(f -> !generated(f.path())).map(FileChange::concern).distinct().count();
    }

    // Angka 400 itu titik mulai diskusi tim, bukan hukum alam.
    static String verdict(List<FileChange> pr) {
        if (concerns(pr) > 1) return "PECAH: lebih dari satu tujuan";
        if (reviewableLines(pr) > 400) return "PECAH atau jelaskan: terlalu besar";
        return "OK direview";
    }

    static void report(String name, List<FileChange> pr) {
        System.out.printf("%-22s lines=%-5d concerns=%d  %s%n", name, reviewableLines(pr), concerns(pr), verdict(pr));
    }

    public static void main(String[] args) {
        var rename = new FileChange("src/PaymentService.java", 310, 290, "rename");
        var refund = new FileChange("src/RefundService.java", 120, 15, "refund");
        var refundTest = new FileChange("test/RefundServiceTest.java", 140, 0, "refund");
        var migration = new FileChange("db/V12__refund.sql", 18, 0, "refund");
        var lock = new FileChange("web/package-lock.json", 1400, 900, "deps");

        var giant = List.of(rename, refund, refundTest, migration, lock);

        report("PR raksasa", giant);
        report("PR 1: rename saja", List.of(rename));
        report("PR 2: refund + test", List.of(refund, refundTest, migration));

        if (reviewableLines(giant) != 893) throw new AssertionError("lock file harus diabaikan");
        if (!verdict(List.of(refund, refundTest, migration)).startsWith("OK")) throw new AssertionError("PR refund harus lolos");
        if (!verdict(List.of(rename)).contains("besar")) throw new AssertionError("rename 600 baris harus ditandai");
    }
}
