import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class Demo {

    record OrderPaid(UUID eventId, String orderId, int amount) {
    }

    static final class Order {
        private final String id;
        private final int amount;
        private final List<OrderPaid> events = new ArrayList<>();
        private boolean paid;

        Order(String id, int amount) {
            this.id = id;
            this.amount = amount;
        }

        void pay() {
            if (paid) {
                throw new IllegalStateException("order already paid: " + id);
            }
            paid = true;
            events.add(new OrderPaid(UUID.randomUUID(), id, amount));
        }

        List<OrderPaid> pullEvents() {
            List<OrderPaid> pulled = List.copyOf(events);
            events.clear();
            return pulled;
        }
    }

    // Stands in for one database: both sets change in the same "transaction".
    static final class Database {
        final Set<String> paidOrders = new HashSet<>();
        final List<OrderPaid> outbox = new ArrayList<>();

        void commit(Order order) {
            paidOrders.add(order.id);
            outbox.addAll(order.pullEvents());
        }
    }

    static final class LoyaltyService {
        private final Set<UUID> handled = new HashSet<>();
        int points;
        boolean down;

        void on(OrderPaid event) {
            if (down) {
                throw new IllegalStateException("loyalty is down");
            }
            if (handled.add(event.eventId())) {
                points += event.amount() / 10_000;
            }
        }
    }

    public static void main(String[] args) {
        LoyaltyService loyalty = new LoyaltyService();
        loyalty.down = true;

        Database coupled = new Database();
        check("direct call lets loyalty block payment", !payWithDirectCall(coupled, loyalty));

        Database database = new Database();
        Order order = new Order("ORD-1", 500_000);
        order.pay();
        database.commit(order);
        check("payment commits while loyalty is down", database.paidOrders.contains("ORD-1"));
        check("event waits in the outbox", !relay(database, loyalty) && database.outbox.size() == 1);

        loyalty.down = false;
        OrderPaid event = database.outbox.get(0);
        check("retry delivers it", relay(database, loyalty) && loyalty.points == 50);

        loyalty.on(event);
        check("duplicate delivery adds nothing", loyalty.points == 50);
    }

    private static boolean payWithDirectCall(Database database, LoyaltyService loyalty) {
        Order order = new Order("ORD-0", 500_000);
        order.pay();
        try {
            loyalty.on(order.pullEvents().get(0));
        } catch (IllegalStateException e) {
            return false;
        }
        database.commit(order);
        return true;
    }

    private static boolean relay(Database database, LoyaltyService loyalty) {
        try {
            database.outbox.forEach(loyalty::on);
        } catch (IllegalStateException e) {
            return false;
        }
        database.outbox.clear();
        return true;
    }

    private static void check(String name, boolean passed) {
        if (!passed) {
            throw new AssertionError(name);
        }
        System.out.println("OK " + name);
    }
}
