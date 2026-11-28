import java.util.HashMap;
import java.util.Map;

// Opsi A: PricingService bertanya ke CustomerService tiap checkout.
// Opsi B: PricingService menyimpan salinan tier yang di-update lewat event.
public class Demo {

    static class CustomerService {
        boolean up = true;
        final Map<String, String> tiers = new HashMap<>();

        String tierOf(String customerId) {
            if (!up) throw new IllegalStateException("customer service down");
            return tiers.get(customerId);
        }
    }

    static int priceFor(String tier) {
        return "GOLD".equals(tier) ? 90_000 : 100_000;
    }

    static int checkoutSync(CustomerService customers, String customerId) {
        return priceFor(customers.tierOf(customerId));
    }

    static int checkoutReplica(Map<String, String> replica, String customerId) {
        return priceFor(replica.get(customerId));
    }

    static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        var customers = new CustomerService();
        var replica = new HashMap<String, String>();
        customers.tiers.put("C-1", "SILVER");
        replica.put("C-1", "SILVER");

        // Konteks 1: tier berubah, event belum sampai.
        customers.tiers.put("C-1", "GOLD");
        int fresh = checkoutSync(customers, "C-1");
        int stale = checkoutReplica(replica, "C-1");
        System.out.println("event telat  -> sync=" + fresh + " replika=" + stale);
        check(fresh == 90_000 && stale == 100_000, "replika harus masih basi");

        replica.put("C-1", "GOLD"); // event akhirnya diproses

        // Konteks 2: CustomerService down.
        customers.up = false;
        boolean syncFailed = false;
        try {
            checkoutSync(customers, "C-1");
        } catch (IllegalStateException e) {
            syncFailed = true;
            System.out.println("service down -> sync gagal: " + e.getMessage());
        }
        int served = checkoutReplica(replica, "C-1");
        System.out.println("service down -> replika=" + served);
        check(syncFailed && served == 90_000, "hanya replika yang tetap melayani");

        // Availability jalur serial, dengan asumsi kegagalan independen.
        double serial = 0.999 * 0.999;
        System.out.printf("serial 99.9%% x 99.9%% = %.4f%%%n", serial * 100);
    }
}
