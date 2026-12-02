import java.util.ArrayList;
import java.util.List;

// Lesson 3.3: satu use case, banyak pintu masuk (primary adapter), satu pintu keluar yang bisa diganti (secondary adapter).
public class Demo {

    private static final long MIN_ORDER = 10_000;

    // ---------- SEBELUM: tiap pintu masuk menyalin aturan sendiri ----------
    static class RestControllerBefore {
        private final List<Long> database;

        RestControllerBefore(List<Long> database) { this.database = database; }

        void post(long total) {
            if (total < MIN_ORDER) throw new IllegalArgumentException("minimal " + MIN_ORDER);
            database.add(total);
        }
    }

    static class KafkaConsumerBefore {
        private final List<Long> database;

        KafkaConsumerBefore(List<Long> database) { this.database = database; }

        // lupa menyalin aturan minimal order
        void onMessage(long total) { database.add(total); }
    }

    // ---------- SESUDAH: hexagon ----------
    // Primary port (driving): apa yang ditawarkan aplikasi. Dimiliki domain.
    interface PlaceOrderUseCase {
        void placeOrder(long total);
    }

    // Secondary port (driven): apa yang dibutuhkan aplikasi. Dimiliki domain.
    interface OrderStore {
        void save(long total);
    }

    // Di dalam hexagon: tanpa Spring, tanpa JPA, tanpa HTTP.
    static class PlaceOrderService implements PlaceOrderUseCase {
        private final OrderStore orderStore;

        PlaceOrderService(OrderStore orderStore) { this.orderStore = orderStore; }

        @Override
        public void placeOrder(long total) {
            if (total < MIN_ORDER) throw new IllegalArgumentException("minimal " + MIN_ORDER);
            orderStore.save(total);
        }
    }

    // Primary adapters: menerjemahkan dunia luar ke panggilan use case.
    static class RestAdapter {
        private final PlaceOrderUseCase useCase;

        RestAdapter(PlaceOrderUseCase useCase) { this.useCase = useCase; }

        void post(long total) { useCase.placeOrder(total); }
    }

    static class KafkaAdapter {
        private final PlaceOrderUseCase useCase;

        KafkaAdapter(PlaceOrderUseCase useCase) { this.useCase = useCase; }

        void onMessage(long total) { useCase.placeOrder(total); }
    }

    // Secondary adapter: menerjemahkan kebutuhan domain ke teknologi.
    static class InMemoryOrderStore implements OrderStore {
        final List<Long> saved = new ArrayList<>();

        @Override
        public void save(long total) { saved.add(total); }
    }

    public static void main(String[] args) {
        System.out.println("SEBELUM: aturan disalin per pintu masuk");
        List<Long> database = new ArrayList<>();
        new KafkaConsumerBefore(database).onMessage(500);
        System.out.println("  order 500 lolos lewat Kafka, isi DB: " + database);

        System.out.println("SESUDAH: semua pintu lewat use case yang sama");
        InMemoryOrderStore store = new InMemoryOrderStore();
        PlaceOrderUseCase useCase = new PlaceOrderService(store);
        new RestAdapter(useCase).post(50_000);
        try {
            new KafkaAdapter(useCase).onMessage(500);
        } catch (IllegalArgumentException e) {
            System.out.println("  Kafka ditolak: " + e.getMessage());
        }
        System.out.println("  tersimpan: " + store.saved);
    }
}
