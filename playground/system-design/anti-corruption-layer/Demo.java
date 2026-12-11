import java.math.BigDecimal;
import java.util.Optional;

public class Demo {

    // The legacy shape: cryptic names, everything is a string.
    record LegacyOrderRow(String ordNo, String statCd, String amtStr, String addr1) {}

    // The new Shipping model: it knows nothing about legacy codes.
    record ShippableOrder(String orderId, BigDecimal amount, String address) {}

    interface PaidOrders {
        Optional<ShippableOrder> find(String orderId);
    }

    static class LegacyOrderTranslator {

        private static final String UNPAID = "01";
        private static final String PAID = "03";
        private static final String FRAUD_HOLD = "07";
        private static final String CANCELLED = "09";

        Optional<ShippableOrder> translate(LegacyOrderRow row) {
            return switch (row.statCd()) {
                case PAID -> Optional.of(new ShippableOrder(
                        row.ordNo(), new BigDecimal(row.amtStr().trim()), row.addr1().trim()));
                case UNPAID, FRAUD_HOLD, CANCELLED -> Optional.empty();
                default -> throw new IllegalStateException(
                        "Unknown legacy status " + row.statCd() + " on order " + row.ordNo());
            };
        }
    }

    // What the code looked like before: a legacy code leaked into a business rule.
    static boolean leakyCanShip(LegacyOrderRow row) {
        return !row.statCd().equals("01") && !row.statCd().equals("09");
    }

    public static void main(String[] args) {
        var translator = new LegacyOrderTranslator();
        var paid = new LegacyOrderRow("ORD-1", "03", " 150000 ", "Jl. Melati 1 ");
        var held = new LegacyOrderRow("ORD-2", "07", "9000000", "Jl. Kenanga 2");
        var unknown = new LegacyOrderRow("ORD-3", "99", "50000", "Jl. Mawar 3");

        check("leaky rule ships a fraud-held order", leakyCanShip(held));
        check("translator keeps the held order back", translator.translate(held).isEmpty());

        var expected = new ShippableOrder("ORD-1", new BigDecimal("150000"), "Jl. Melati 1");
        check("paid order arrives clean",
                translator.translate(paid).equals(Optional.of(expected)));

        check("leaky rule silently ships an unknown status", leakyCanShip(unknown));
        check("translator fails loudly on an unknown status", rejects(translator, unknown));

        // The domain depends only on this interface; the legacy lookup stays behind it.
        PaidOrders paidOrders = id -> translator.translate(paid);
        check("domain reads through its own interface", paidOrders.find("ORD-1").isPresent());
    }

    static boolean rejects(LegacyOrderTranslator translator, LegacyOrderRow row) {
        try {
            translator.translate(row);
            return false;
        } catch (IllegalStateException e) {
            return true;
        }
    }

    static void check(String name, boolean passed) {
        if (!passed) {
            throw new AssertionError("FAIL " + name);
        }
        System.out.println("OK " + name);
    }
}
