import java.util.ArrayList;
import java.util.List;

// Lesson 3.1: business rule yang tinggal di service gampang dilewati jalur lain.
public class Demo {

    record OrderRow(long total, String status) {}

    static class OrderRepository {
        final List<OrderRow> rows = new ArrayList<>();
        void save(OrderRow row) { rows.add(row); }
    }

    // SEBELUM: aturan "order minimal 10_000" cuma ada di service checkout.
    static class CheckoutService {
        final OrderRepository repo;
        CheckoutService(OrderRepository repo) { this.repo = repo; }
        void checkout(long total) {
            if (total < 10_000) throw new IllegalArgumentException("minimal 10000");
            repo.save(new OrderRow(total, "NEW"));
        }
    }

    // Jalur kedua, ditulis belakangan: langsung ke repository, aturannya ketinggalan.
    static class BulkImportService {
        final OrderRepository repo;
        BulkImportService(OrderRepository repo) { this.repo = repo; }
        void importOrder(long total) { repo.save(new OrderRow(total, "NEW")); }
    }

    // SESUDAH: aturan menempel di objek domain. Jalur mana pun harus lewat constructor ini.
    record Order(long total) {
        Order {
            if (total < 10_000) throw new IllegalArgumentException("minimal 10000");
        }
    }

    static boolean rejected(Runnable action) {
        try {
            action.run();
            return false;
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    public static void main(String[] args) {
        var repo = new OrderRepository();
        var checkoutRejects = rejected(() -> new CheckoutService(repo).checkout(500));
        var importRejects = rejected(() -> new BulkImportService(repo).importOrder(500));
        System.out.println("SEBELUM  checkout menolak 500? " + checkoutRejects);
        System.out.println("SEBELUM  import   menolak 500? " + importRejects + "  <- bug, data kotor: " + repo.rows);

        var domainRejects = rejected(() -> new Order(500));
        System.out.println("SESUDAH  Order    menolak 500? " + domainRejects);

        if (!checkoutRejects || importRejects || !domainRejects || repo.rows.size() != 1) {
            throw new AssertionError("demo tidak berperilaku sesuai cerita");
        }
    }
}
