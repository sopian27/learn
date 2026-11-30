import java.util.function.LongSupplier;

public class CacheTradeoffDemo {

    static final class PriceDatabase {
        long price = 100_000;
        int hits = 0;

        long read() {
            hits++;
            return price;
        }
    }

    // Clock disuntik dari luar (testability): waktu bisa disimulasikan tanpa sleep.
    static final class CachedPriceService {
        private final PriceDatabase db;
        private final long ttlSeconds;
        private final LongSupplier clock;
        private long cachedPrice;
        private long expiresAt = 0;

        CachedPriceService(PriceDatabase db, long ttlSeconds, LongSupplier clock) {
            this.db = db;
            this.ttlSeconds = ttlSeconds;
            this.clock = clock;
        }

        long price() {
            long now = clock.getAsLong();
            if (now >= expiresAt) {
                cachedPrice = db.read();
                expiresAt = now + ttlSeconds;
            }
            return cachedPrice;
        }
    }

    static void simulate(long ttlSeconds) {
        PriceDatabase db = new PriceDatabase();
        long[] now = {0};
        CachedPriceService service = new CachedPriceService(db, ttlSeconds, () -> now[0]);

        int staleReads = 0;
        // Satu request per detik. Di detik 500 promo jalan dan harga turun.
        for (; now[0] < 1_000; now[0]++) {
            if (now[0] == 500) {
                db.price = 80_000;
            }
            if (service.price() != db.price) {
                staleReads++;
            }
        }
        System.out.printf(
                "TTL %3ds | hit database: %4d | pembeli lihat harga basi: %3d%n",
                ttlSeconds, db.hits, staleReads);
    }

    public static void main(String[] args) {
        System.out.println("1000 request, harga berubah di detik 500");
        for (long ttl : new long[] {0, 60, 600}) {
            simulate(ttl);
        }
    }
}
