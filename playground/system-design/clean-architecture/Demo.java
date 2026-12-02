import java.util.ArrayList;
import java.util.List;

// Lesson 3.4: dependency rule. Lingkaran dalam tidak tahu lingkaran luar; hasil keluar lewat output boundary.
public class Demo {

    // ---------- SEBELUM: use case tahu bentuk respons HTTP ----------
    record HttpResponse(int status, String body) {}

    static class PlaceOrderBefore {
        HttpResponse execute(long total) {
            if (total < Order.MIN_TOTAL) return new HttpResponse(400, "minimal " + Order.MIN_TOTAL);
            return new HttpResponse(201, "order " + total);
        }
    }

    // ---------- SESUDAH: lingkaran 1, Entity (aturan enterprise) ----------
    static class Order {
        static final long MIN_TOTAL = 10_000;
        private final long total;

        private Order(long total) { this.total = total; }

        static Order create(long total) {
            if (total < MIN_TOTAL) throw new IllegalArgumentException("minimal " + MIN_TOTAL);
            return new Order(total);
        }

        long total() { return total; }
    }

    // ---------- Lingkaran 2, Use case (aturan aplikasi) ----------
    // Input boundary: dipanggil dari luar. Output boundary: dimiliki use case, diimplementasi dari luar.
    interface PlaceOrderInput {
        void execute(long total);
    }

    interface PlaceOrderOutput {
        void success(long total);

        void rejected(String reason);
    }

    static class PlaceOrderInteractor implements PlaceOrderInput {
        private final PlaceOrderOutput output;

        PlaceOrderInteractor(PlaceOrderOutput output) { this.output = output; }

        @Override
        public void execute(long total) {
            try {
                output.success(Order.create(total).total());
            } catch (IllegalArgumentException e) {
                output.rejected(e.getMessage());
            }
        }
    }

    // ---------- Lingkaran 3, Interface adapters: presenter menerjemahkan hasil ke format luar ----------
    static class RestPresenter implements PlaceOrderOutput {
        HttpResponse response;

        @Override
        public void success(long total) { response = new HttpResponse(201, "order " + total); }

        @Override
        public void rejected(String reason) { response = new HttpResponse(400, reason); }
    }

    static class ConsolePresenter implements PlaceOrderOutput {
        final List<String> lines = new ArrayList<>();

        @Override
        public void success(long total) { lines.add("OK: order " + total); }

        @Override
        public void rejected(String reason) { lines.add("DITOLAK: " + reason); }
    }

    public static void main(String[] args) {
        System.out.println("SEBELUM: use case mengembalikan HttpResponse, CLI ikut kenal HTTP");
        System.out.println("  " + new PlaceOrderBefore().execute(500));

        System.out.println("SESUDAH: use case sama, dua presenter berbeda");
        RestPresenter rest = new RestPresenter();
        new PlaceOrderInteractor(rest).execute(500);
        System.out.println("  REST   : " + rest.response);

        ConsolePresenter console = new ConsolePresenter();
        new PlaceOrderInteractor(console).execute(500);
        new PlaceOrderInteractor(console).execute(50_000);
        System.out.println("  Console: " + console.lines);
    }
}
