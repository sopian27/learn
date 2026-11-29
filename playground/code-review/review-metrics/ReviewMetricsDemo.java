import java.util.Arrays;
import java.util.List;

// Dua metrik lesson 8.4: turnaround (median/p90, bukan rata-rata) dan defect escape rate.
public class ReviewMetricsDemo {

    record Pr(String title, int hoursToFirstResponse) {}

    // Nearest-rank percentile.
    static int percentile(List<Pr> prs, int p) {
        int[] hours = prs.stream().mapToInt(Pr::hoursToFirstResponse).sorted().toArray();
        return hours[(int) Math.ceil(p / 100.0 * hours.length) - 1];
    }

    static double average(List<Pr> prs) {
        return prs.stream().mapToInt(Pr::hoursToFirstResponse).average().orElse(0);
    }

    // escaped = bug yang baru ketahuan di production; caught = ketahuan di review/test.
    static double escapeRate(int escaped, int caught) {
        int total = escaped + caught;
        return total == 0 ? 0 : 100.0 * escaped / total;
    }

    public static void main(String[] args) {
        var hours = new int[] {1, 2, 2, 3, 3, 4, 4, 5, 48, 72};
        var prs = Arrays.stream(hours).mapToObj(h -> new Pr("PR " + h + " jam", h)).toList();

        System.out.println("rata-rata = " + average(prs) + " jam");
        System.out.println("median    = " + percentile(prs, 50) + " jam");
        System.out.println("p90       = " + percentile(prs, 90) + " jam");
        System.out.println("escape rate = " + escapeRate(3, 17) + "%");

        check(average(prs) == 14.4, "rata-rata ketarik dua PR lama");
        check(percentile(prs, 50) == 3, "median");
        check(percentile(prs, 90) == 48, "p90 memperlihatkan ekornya");
        check(escapeRate(3, 17) == 15.0, "3 dari 20");
        check(escapeRate(0, 0) == 0, "tanpa data tidak boleh bagi nol");
    }

    static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
