import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Lesson 3.5: untuk CRUD tanpa aturan, lapisan penuh cuma menambah salinan data. Aturan padat baru membuat lapisan itu terbayar.
public class Demo {

    private static final long MIN_TOTAL = 10_000;

    // Hitung berapa kali data disalin ke objek baru di sepanjang jalur satu request.
    static int copies = 0;

    record Request(String name) {}
    record Command(String name) {}
    record Category(String name) {}
    record Row(String name) {}

    // ---------- CRUD sederhana, versi lapisan penuh: 4 hop mapping untuk 1 field ----------
    static class FullCeremonyCategory {
        private final Map<String, Row> table = new HashMap<>();

        void create(Request request) {
            Command command = new Command(request.name()); copies++;
            Category category = new Category(command.name()); copies++;
            Row row = new Row(category.name()); copies++;
            table.put(row.name(), row);
        }
    }

    // ---------- CRUD sederhana, versi tipis: satu record dipakai di semua lapisan ----------
    static class ThinCategory {
        private final Map<String, Category> table = new HashMap<>();

        void create(Category category) { table.put(category.name(), category); }
    }

    // ---------- Aturan padat: di sini pemisahan domain terbayar ----------
    static class Order {
        private final long total;

        private Order(long total) { this.total = total; }

        static Order create(long total) {
            if (total < MIN_TOTAL) throw new IllegalArgumentException("minimal " + MIN_TOTAL);
            return new Order(total);
        }

        long total() { return total; }
    }

    public static void main(String[] args) {
        new FullCeremonyCategory().create(new Request("buku"));
        System.out.println("CRUD lapisan penuh : " + copies + " salinan data untuk 1 field, 0 aturan bisnis");

        new ThinCategory().create(new Category("buku"));
        System.out.println("CRUD tipis         : 0 salinan tambahan, 0 aturan bisnis");

        List<String> hasil = new ArrayList<>();
        for (long total : new long[] {500, 50_000}) {
            try {
                hasil.add("OK " + Order.create(total).total());
            } catch (IllegalArgumentException e) {
                hasil.add("DITOLAK " + e.getMessage());
            }
        }
        System.out.println("Aturan padat       : entity murni menjaga aturan di satu tempat " + hasil);
    }
}
