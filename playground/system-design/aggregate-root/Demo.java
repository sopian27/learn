import java.util.HashMap;
import java.util.Map;

public class Demo {

    static final int LIMIT = 1_000_000;

    record Order(Map<String, Integer> lines, int version) {

        Order {
            lines = Map.copyOf(lines);
            if (sum(lines) > LIMIT) {
                throw new IllegalStateException("order over limit");
            }
        }

        Order withLine(String sku, int amount) {
            Map<String, Integer> changed = new HashMap<>(lines);
            changed.put(sku, amount);
            return new Order(changed, version);
        }
    }

    static final class OrderRepository {
        private Order stored = new Order(Map.of("keyboard", 600_000), 0);

        Order load() {
            return stored;
        }

        boolean save(Order order) {
            if (order.version() != stored.version()) {
                return false;
            }
            stored = new Order(order.lines(), order.version() + 1);
            return true;
        }
    }

    public static void main(String[] args) {
        Map<String, Integer> table = new HashMap<>(Map.of("keyboard", 600_000));
        boolean yuniAllowed = sum(table) + 300_000 <= LIMIT;
        boolean ajiAllowed = sum(table) + 300_000 <= LIMIT;
        if (yuniAllowed) {
            table.put("mouse", 300_000);
        }
        if (ajiAllowed) {
            table.put("webcam", 300_000);
        }
        check("per-line save breaks the limit", sum(table) == 1_200_000);

        OrderRepository repository = new OrderRepository();
        Order yuni = repository.load();
        Order aji = repository.load();
        check("first save wins", repository.save(yuni.withLine("mouse", 300_000)));
        check("stale save is rejected", !repository.save(aji.withLine("webcam", 300_000)));
        check("retry hits the invariant", isRejected(repository.load(), "webcam", 300_000));
    }

    private static boolean isRejected(Order order, String sku, int amount) {
        try {
            order.withLine(sku, amount);
            return false;
        } catch (IllegalStateException e) {
            return true;
        }
    }

    private static int sum(Map<String, Integer> lines) {
        return lines.values().stream().mapToInt(Integer::intValue).sum();
    }

    private static void check(String name, boolean passed) {
        if (!passed) {
            throw new AssertionError(name);
        }
        System.out.println("OK " + name);
    }
}
