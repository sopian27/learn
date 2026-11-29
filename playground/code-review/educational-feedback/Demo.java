import java.util.HashMap;
import java.util.Map;

/** Callback pembayaran: swallow, "cuma tambah log", lalu fix. Jalankan: java Demo.java */
public class Demo {

    enum Status { PENDING, PAID }

    static final class Ledger {
        final Map<String, Long> entries = new HashMap<>(); // key orderId, jadi aman diulang
        boolean down = true;

        void post(String orderId, long amount) {
            if (down) throw new IllegalStateException("ledger timeout");
            entries.put(orderId, amount);
        }
    }

    static final class Order {
        final String id = "ORD-7";
        Status status = Status.PENDING;
    }

    static void swallow(Order order, Ledger ledger) {
        try {
            ledger.post(order.id, 50_000);
        } catch (Exception e) {
        }
        order.status = Status.PAID;
    }

    static void logOnly(Order order, Ledger ledger) {
        try {
            ledger.post(order.id, 50_000);
        } catch (Exception e) {
            System.out.println("  ERROR " + e.getMessage());
        }
        order.status = Status.PAID;
    }

    // Exception naik ke caller: callback dijawab gagal, provider kirim ulang (asumsi demo).
    static void fixed(Order order, Ledger ledger) {
        ledger.post(order.id, 50_000);
        order.status = Status.PAID;
    }

    public static void main(String[] args) {
        run("1. swallow", Demo::swallow, Status.PAID, 0);
        run("2. cuma tambah log", Demo::logOnly, Status.PAID, 0);
        run("3. fix", Demo::fixed, Status.PENDING, 0);

        var order = new Order();
        var ledger = new Ledger();
        ledger.down = false; // redelivery setelah ledger pulih, dikirim dua kali
        fixed(order, ledger);
        fixed(order, ledger);
        print("4. redelivery", order, ledger);
        check(order, ledger, Status.PAID, 1);
    }

    interface Handler { void handle(Order order, Ledger ledger); }

    private static void run(String title, Handler handler, Status status, int entries) {
        var order = new Order();
        var ledger = new Ledger();
        System.out.println(title);
        try {
            handler.handle(order, ledger);
        } catch (IllegalStateException e) {
            System.out.println("  callback gagal: " + e.getMessage());
        }
        print("  hasil", order, ledger);
        check(order, ledger, status, entries);
    }

    private static void print(String title, Order order, Ledger ledger) {
        System.out.println(title + ": status=" + order.status + " ledgerEntries=" + ledger.entries.size());
    }

    private static void check(Order order, Ledger ledger, Status status, int entries) {
        if (order.status != status || ledger.entries.size() != entries) {
            throw new AssertionError(order.status + " " + ledger.entries);
        }
    }
}
