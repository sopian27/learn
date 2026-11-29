import java.util.ArrayList;
import java.util.List;

/** PR dari senior tetap perlu dicek: sisa pembagian cicilan hilang. Jalankan: java Demo.java */
public class Demo {

    // Versi PR: terlihat rapi, tapi sisa pembagian dibuang.
    static List<Long> split(long total, int months) {
        var parts = new ArrayList<Long>();
        for (int i = 0; i < months; i++) parts.add(total / months);
        return parts;
    }

    // Fix: sisa dibagikan satu rupiah per cicilan, mulai dari yang pertama.
    static List<Long> splitExact(long total, int months) {
        var parts = new ArrayList<Long>();
        for (int i = 0; i < months; i++) parts.add(total / months + (i < total % months ? 1 : 0));
        return parts;
    }

    public static void main(String[] args) {
        report("1. versi PR, angka habis dibagi", split(90_000, 3), 90_000);
        report("2. versi PR, ada sisa", split(100_000, 3), 99_999);
        report("3. fix, ada sisa", splitExact(100_000, 3), 100_000);
    }

    private static void report(String title, List<Long> parts, long expectedSum) {
        long sum = parts.stream().mapToLong(Long::longValue).sum();
        System.out.println(title + ": " + parts + " jumlah=" + sum);
        if (sum != expectedSum) throw new AssertionError(title + " jumlah=" + sum);
    }
}
