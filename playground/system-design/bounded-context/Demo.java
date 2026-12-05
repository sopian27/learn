import java.util.List;

// Lesson 4.2: "customer aktif" beda arti di Sales dan Support. Satu model bersama bikin
// perubahan satu tim merusak aturan tim lain.
public class Demo {

    // ---------- SEBELUM: satu Customer, satu flag active, dipakai dua tim ----------
    static class SharedCustomer {
        final String id;
        boolean active = true;

        SharedCustomer(String id) {
            this.id = id;
        }
    }

    // ---------- SESUDAH: tiap context punya model sendiri, yang dibagi cuma identitas ----------
    // shortcut: context disimulasikan sebagai class dalam satu file; di project nyata pisahkan
    // per package atau module supaya compiler ikut menjaga batasnya.
    record CustomerId(String value) { }

    static class Sales {
        // Sales: "aktif" = kontraknya masih berjalan, layak ditawari upgrade.
        record Customer(CustomerId id, boolean hasRunningContract) {
            boolean isEligibleForUpgradeOffer() {
                return hasRunningContract;
            }
        }
    }

    static class Support {
        // Support: yang penting jatah support-nya, bukan kontrak penjualan.
        record Customer(CustomerId id, boolean hasSupportEntitlement) {
            boolean canOpenTicket() {
                return hasSupportEntitlement;
            }

            Customer endEntitlement() {
                return new Customer(id, false);
            }
        }
    }

    public static void main(String[] args) {
        System.out.println("--- Sebelum: satu flag active ---");
        SharedCustomer shared = new SharedCustomer("C-7");
        shared.active = false; // Support: jatah support habis
        List<SharedCustomer> upgradeTargets = List.of(shared).stream()
                .filter(customer -> customer.active) // Sales: kontrak masih jalan?
                .toList();
        System.out.println("Target upgrade Sales: " + upgradeTargets.size()
                + " (C-7 hilang padahal kontraknya masih jalan)");
        check(upgradeTargets.isEmpty());

        System.out.println("--- Sesudah: dua context ---");
        CustomerId id = new CustomerId("C-7");
        Sales.Customer salesView = new Sales.Customer(id, true);
        Support.Customer supportView = new Support.Customer(id, true).endEntitlement();
        System.out.println("Boleh buka tiket? " + supportView.canOpenTicket());
        System.out.println("Ditawari upgrade? " + salesView.isEligibleForUpgradeOffer());
        check(!supportView.canOpenTicket());
        check(salesView.isEligibleForUpgradeOffer());
    }

    private static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError("Perilaku demo tidak sesuai lesson");
        }
    }
}
