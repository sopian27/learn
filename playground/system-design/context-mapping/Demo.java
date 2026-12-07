import java.util.List;

// Lesson 4.3: Sales (downstream) membaca data dari Billing lama (upstream). Tanpa Anti-Corruption
// Layer, kode status milik Billing menyebar ke Sales dan diam-diam salah saat Billing berubah.
public class Demo {

    // Model milik Billing. Sales tidak mengatur formatnya.
    record LegacyBillingRecord(String custNo, String stat, String balCents) { }

    // ---------- SEBELUM: Sales memakai bahasa Billing langsung ----------
    static boolean canOfferUpgradeConformist(LegacyBillingRecord record) {
        return "A".equals(record.stat());
    }

    // ---------- SESUDAH: satu pintu terjemahan di tepi Sales ----------
    record CustomerId(String value) { }

    enum PaymentStanding { GOOD, IN_GRACE_PERIOD, SUSPENDED }

    record SalesAccount(CustomerId id, PaymentStanding standing, long outstandingCents) {
        boolean canOfferUpgrade() {
            return standing != PaymentStanding.SUSPENDED;
        }
    }

    static class BillingAcl {
        // shortcut: satu class statis; di project nyata taruh di adapter package milik Sales.
        SalesAccount toSales(LegacyBillingRecord record) {
            PaymentStanding standing = switch (record.stat()) {
                case "A" -> PaymentStanding.GOOD;
                case "G" -> PaymentStanding.IN_GRACE_PERIOD;
                case "S", "X" -> PaymentStanding.SUSPENDED;
                default -> throw new IllegalArgumentException(
                        "Kode status Billing tidak dikenal: " + record.stat());
            };
            return new SalesAccount(new CustomerId(record.custNo()), standing,
                    Long.parseLong(record.balCents()));
        }
    }

    public static void main(String[] args) {
        // Billing menambah kode baru "G" (masa tenggang). Pelanggan masih layak ditawari upgrade.
        List<LegacyBillingRecord> feed = List.of(
                new LegacyBillingRecord("C-7", "A", "0"),
                new LegacyBillingRecord("C-9", "G", "150000"));

        System.out.println("--- Sebelum: Sales conform ke kode Billing ---");
        long offeredBefore = feed.stream().filter(Demo::canOfferUpgradeConformist).count();
        System.out.println("Ditawari upgrade: " + offeredBefore
                + " dari 2 (C-9 hilang diam-diam)");
        check(offeredBefore == 1);

        System.out.println("--- Sesudah: lewat ACL ---");
        BillingAcl acl = new BillingAcl();
        long offeredAfter = feed.stream()
                .map(acl::toSales)
                .filter(SalesAccount::canOfferUpgrade)
                .count();
        System.out.println("Ditawari upgrade: " + offeredAfter + " dari 2");
        check(offeredAfter == 2);

        try {
            acl.toSales(new LegacyBillingRecord("C-1", "Z", "0"));
            check(false);
        } catch (IllegalArgumentException e) {
            System.out.println("Kode baru yang belum dipetakan gagal keras: " + e.getMessage());
        }
    }

    private static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError("Perilaku demo tidak sesuai lesson");
        }
    }
}
