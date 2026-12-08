import java.util.List;
import java.util.Map;

public class Demo {

    enum Event { ORDER_PLACED, STOCK_RESERVED, PAYMENT_EXPIRED }

    private static final List<Event> TIMELINE =
            List.of(Event.ORDER_PLACED, Event.STOCK_RESERVED, Event.PAYMENT_EXPIRED);

    public static void main(String[] args) {
        // Value = how the policy for that event changes sellable stock; no entry = nobody decided.
        Map<Event, Integer> happyPathOnly =
                Map.of(Event.ORDER_PLACED, -1, Event.STOCK_RESERVED, 0);
        Map<Event, Integer> afterStorming = Map.of(
                Event.ORDER_PLACED, -1, Event.STOCK_RESERVED, 0, Event.PAYMENT_EXPIRED, 1);

        System.out.println("Papan versi happy path:");
        check(run(happyPathOnly, 1) == 0, "stock stays locked without an expiry policy");

        System.out.println("\nPapan setelah ditanya \"kalau gak dibayar?\":");
        check(run(afterStorming, 1) == 1, "expiry policy releases the stock");
    }

    private static int run(Map<Event, Integer> policies, int stock) {
        int available = stock;
        for (Event event : TIMELINE) {
            System.out.println("  " + event + (policies.containsKey(event) ? "" : "  <-- HOTSPOT"));
            available += policies.getOrDefault(event, 0);
        }
        System.out.println("  Stok yang bisa dijual: " + available);
        return available;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }
}
