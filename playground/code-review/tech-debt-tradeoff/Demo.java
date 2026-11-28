import java.util.Map;

// Jalan pintas: aturan biaya partner ditulis ulang di tiap tempat yang butuh.
public class Demo {

    static int chargeShortcut(String partner, int amount) {
        if (partner.equals("ALFA")) return amount + 2_000;
        if (partner.equals("BETA")) return amount + 3_000;
        return amount;
    }

    // BETA ditambahkan di charge, tetapi lupa ditambahkan di sini.
    static int refundShortcut(String partner, int charged) {
        if (partner.equals("ALFA")) return charged - 2_000;
        return charged;
    }

    // Setelah utang dibayar: satu sumber aturan.
    static final Map<String, Integer> FEES = Map.of("ALFA", 2_000, "BETA", 3_000);

    static int fee(String partner) {
        Integer fee = FEES.get(partner);
        if (fee == null) throw new IllegalArgumentException("partner tak dikenal: " + partner);
        return fee;
    }

    // Hari kerja kumulatif setelah sejumlah partner tambahan. Angkanya ilustrasi.
    static int cost(int upfront, int perPartner, int partners) {
        return upfront + perPartner * partners;
    }

    static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        int refundOld = refundShortcut("BETA", chargeShortcut("BETA", 100_000));
        System.out.println("jalan pintas -> refund BETA=" + refundOld + " (harusnya 100000)");
        check(refundOld == 103_000, "bug harus muncul");

        int refundNew = 100_000 + fee("BETA") - fee("BETA");
        System.out.println("satu sumber  -> refund BETA=" + refundNew);
        check(refundNew == 100_000, "refund harus kembali ke nilai awal");

        for (int partners = 0; partners <= 5; partners++) {
            System.out.printf("partner tambahan=%d pintas=%d hari rapi=%d hari%n",
                    partners, cost(2, 2, partners), cost(5, 1, partners));
        }
        check(cost(2, 2, 2) < cost(5, 1, 2), "di 2 partner jalan pintas masih lebih murah");
        check(cost(2, 2, 3) == cost(5, 1, 3), "impas di 3 partner");
        check(cost(2, 2, 4) > cost(5, 1, 4), "setelah itu jalan pintas lebih mahal");
    }
}
