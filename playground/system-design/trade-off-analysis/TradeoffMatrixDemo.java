import java.util.Comparator;
import java.util.List;

public class TradeoffMatrixDemo {

    // Skor 1-5, makin tinggi makin baik. Dua boolean pertama adalah syarat mati.
    record Option(
            String name,
            boolean survivesVendorOutage,
            boolean noLostNotification,
            int operability,
            int deliverySpeed,
            int newConsumers) {

        boolean passesMustHaves() {
            return survivesVendorOutage && noLostNotification;
        }

        int score(Weights w) {
            return operability * w.operability()
                    + deliverySpeed * w.deliverySpeed()
                    + newConsumers * w.newConsumers();
        }
    }

    record Weights(int operability, int deliverySpeed, int newConsumers) {}

    static final List<Option> OPTIONS =
            List.of(
                    new Option("REST sinkron", false, false, 5, 5, 1),
                    new Option("Tabel job + worker", true, true, 5, 3, 2),
                    new Option("Outbox + Kafka", true, true, 2, 5, 5));

    static Option winner(Weights w) {
        return OPTIONS.stream()
                .filter(Option::passesMustHaves)
                .max(Comparator.comparingInt((Option o) -> o.score(w)))
                .orElseThrow();
    }

    static void print(String title, Weights w) {
        System.out.println(title + " " + w);
        for (Option o : OPTIONS) {
            String result = o.passesMustHaves() ? "skor " + o.score(w) : "gugur di syarat mati";
            System.out.printf("  %-20s %s%n", o.name(), result);
        }
        System.out.println("  pemenang: " + winner(w).name());
    }

    public static void main(String[] args) {
        print("Kondisi sekarang", new Weights(3, 2, 1));
        print("Banyak tim mau dengar event order", new Weights(3, 2, 3));
    }
}
