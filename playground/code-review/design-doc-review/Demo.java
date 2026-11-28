import java.util.ArrayList;
import java.util.List;

// RFC v1: simpan Order, lalu publish event (dual write).
// RFC v2: Order dan outbox disimpan satu transaksi, relay publish belakangan.
public class Demo {

    static class Broker {
        boolean up = true;
        final List<String> events = new ArrayList<>();

        void publish(String orderId) {
            if (!up) throw new IllegalStateException("broker down");
            events.add(orderId);
        }
    }

    static final List<String> orders = new ArrayList<>();
    static final List<String> outbox = new ArrayList<>();

    static void placeOrderV1(String id, Broker broker) {
        orders.add(id);      // commit DB
        broker.publish(id);  // gagal di sini = Order ada, event hilang
    }

    static void placeOrderV2(String id) {
        orders.add(id);      // anggap dua baris ini
        outbox.add(id);      // satu transaksi DB
    }

    static void relay(Broker broker) {
        // hapus setelah publish sukses: at-least-once, consumer wajib idempotent
        while (broker.up && !outbox.isEmpty()) {
            broker.publish(outbox.get(0));
            outbox.remove(0);
        }
    }

    static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        var broker = new Broker();
        broker.up = false;
        try {
            placeOrderV1("ORD-1", broker);
        } catch (IllegalStateException e) {
            System.out.println("v1 error: " + e.getMessage());
        }
        broker.up = true;
        System.out.println("v1 orders=" + orders + " events=" + broker.events);
        check(orders.size() == 1 && broker.events.isEmpty(), "v1 harus kehilangan event");

        orders.clear();
        broker.up = false;
        placeOrderV2("ORD-2");
        relay(broker);
        System.out.println("v2 broker down, outbox=" + outbox);
        broker.up = true;
        relay(broker);
        System.out.println("v2 orders=" + orders + " events=" + broker.events);
        check(broker.events.equals(List.of("ORD-2")) && outbox.isEmpty(), "v2 harus terkirim");
    }
}
