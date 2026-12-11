import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Demo {

    record OrderLine(String productId, int quantity) {
    }

    static final class Order {
        private static final int MAX_ITEMS = 10;

        private final String id;
        private final List<OrderLine> lines;

        Order(String id, List<OrderLine> lines) {
            this.id = id;
            this.lines = new ArrayList<>(lines);
        }

        void changeQuantity(String productId, int quantity) {
            int otherItems = lines.stream()
                    .filter(line -> !line.productId().equals(productId))
                    .mapToInt(OrderLine::quantity)
                    .sum();
            if (otherItems + quantity > MAX_ITEMS) {
                throw new IllegalStateException("Order " + id + " exceeds " + MAX_ITEMS);
            }
            lines.replaceAll(line -> line.productId().equals(productId)
                    ? new OrderLine(productId, quantity)
                    : line);
        }

        int totalItems() {
            return lines.stream().mapToInt(OrderLine::quantity).sum();
        }
    }

    // One repository per aggregate root. There is deliberately no OrderLineRepository.
    interface OrderRepository {
        Order findById(String id);

        void save(Order order);
    }

    static final class InMemoryOrderRepository implements OrderRepository {
        private final Map<String, List<OrderLine>> orderLineTable = new HashMap<>();

        @Override
        public Order findById(String id) {
            List<OrderLine> rows = orderLineTable.get(id);
            if (rows == null) {
                throw new IllegalArgumentException("Order not found: " + id);
            }
            return new Order(id, rows);
        }

        @Override
        public void save(Order order) {
            orderLineTable.put(order.id, List.copyOf(order.lines));
        }

        // The shortcut from the story: write one row and skip the aggregate.
        void updateLineRow(String orderId, String productId, int quantity) {
            List<OrderLine> rows = new ArrayList<>(orderLineTable.get(orderId));
            rows.replaceAll(row -> row.productId().equals(productId)
                    ? new OrderLine(productId, quantity)
                    : row);
            orderLineTable.put(orderId, rows);
        }
    }

    public static void main(String[] args) {
        InMemoryOrderRepository repository = new InMemoryOrderRepository();
        List<OrderLine> lines = List.of(new OrderLine("kopi", 4), new OrderLine("teh", 4));
        repository.save(new Order("A-1", lines));

        repository.updateLineRow("A-1", "kopi", 9);
        check("row update breaks the 10 item limit",
                repository.findById("A-1").totalItems() == 13);

        repository.save(new Order("A-1", lines));
        Order order = repository.findById("A-1");
        check("aggregate rejects the same change", isRejected(order, "kopi", 9));
        check("rejected change leaves data alone",
                repository.findById("A-1").totalItems() == 8);

        order.changeQuantity("kopi", 6);
        check("change is not stored before save",
                repository.findById("A-1").totalItems() == 8);

        repository.save(order);
        check("save stores the whole aggregate",
                repository.findById("A-1").totalItems() == 10);
    }

    private static boolean isRejected(Order order, String productId, int quantity) {
        try {
            order.changeQuantity(productId, quantity);
            return false;
        } catch (IllegalStateException e) {
            return true;
        }
    }

    private static void check(String name, boolean passed) {
        if (!passed) {
            throw new AssertionError(name);
        }
        System.out.println("OK " + name);
    }
}
