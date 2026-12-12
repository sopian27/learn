import java.util.HashMap;
import java.util.Map;

public class ClassicMonolithDemo {

    private static final String SKU = "KOPI-250G";
    private static final int INITIAL_STOCK = 10;

    public static void main(String[] args) {
        runMonolith();
        runSplitServices();
    }

    private static void runMonolith() {
        Database db = new Database();
        try {
            db.inTransaction(() -> {
                db.stock.merge(SKU, -1, Integer::sum);
                db.orders.put("ORD-1", SKU);
                recordPayment(db.payments, "ORD-1");
            });
        } catch (IllegalStateException e) {
            System.out.println("Monolith gagal: " + e.getMessage());
        }
        print("Monolith (1 database)", db.stock.get(SKU), db.orders.size(), db.payments.size());
        check(db.stock.get(SKU) == INITIAL_STOCK && db.orders.isEmpty() && db.payments.isEmpty(),
                "harus rollback semua, tapi stok=" + db.stock.get(SKU) + ", order=" + db.orders.size()
                        + ", payment=" + db.payments.size());
    }

    private static void runSplitServices() {
        Database inventoryDb = new Database();
        Database orderDb = new Database();
        Database paymentDb = new Database();
        try {
            inventoryDb.inTransaction(() -> inventoryDb.stock.merge(SKU, -1, Integer::sum));
            orderDb.inTransaction(() -> orderDb.orders.put("ORD-1", SKU));
            paymentDb.inTransaction(() -> recordPayment(paymentDb.payments, "ORD-1"));
        } catch (IllegalStateException e) {
            System.out.println("Split gagal: " + e.getMessage());
        }
        int stock = inventoryDb.stock.get(SKU);
        print("Split (3 database)", stock, orderDb.orders.size(), paymentDb.payments.size());
        check(stock == INITIAL_STOCK - 1 && orderDb.orders.size() == 1 && paymentDb.payments.isEmpty(),
                "harus setengah jadi, tapi stok=" + stock + ", order=" + orderDb.orders.size()
                        + ", payment=" + paymentDb.payments.size());
    }

    private static void recordPayment(Map<String, String> payments, String orderId) {
        payments.put(orderId, "PENDING");
        throw new IllegalStateException("payment timeout untuk " + orderId);
    }

    private static void print(String label, int stock, int orders, int payments) {
        System.out.printf("%s -> stok=%d, order=%d, payment=%d%n%n",
                label, stock, orders, payments);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /** Simulasi transaksi: snapshot sebelum jalan, kembalikan kalau ada exception. */
    private static final class Database {
        private final Map<String, Integer> stock = new HashMap<>(Map.of(SKU, INITIAL_STOCK));
        private final Map<String, String> orders = new HashMap<>();
        private final Map<String, String> payments = new HashMap<>();

        private void inTransaction(Runnable work) {
            Map<String, Integer> stockBefore = new HashMap<>(stock);
            Map<String, String> ordersBefore = new HashMap<>(orders);
            Map<String, String> paymentsBefore = new HashMap<>(payments);
            try {
                work.run();
            } catch (RuntimeException e) {
                restore(stock, stockBefore);
                restore(orders, ordersBefore);
                restore(payments, paymentsBefore);
                throw e;
            }
        }

        private static <V> void restore(Map<String, V> target, Map<String, V> snapshot) {
            target.clear();
            target.putAll(snapshot);
        }
    }
}
