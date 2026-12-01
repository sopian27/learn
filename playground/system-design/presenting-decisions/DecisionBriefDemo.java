import java.util.List;

/** Demo: one architecture decision, told to two audiences. */
public class DecisionBriefDemo {

    record Decision(
            String problem, String businessImpact, String cost, String businessRisk, String ask,
            String design, List<String> rejected, String technicalRisk) {}

    static String forStakeholder(Decision d) {
        return """
                Masalah : %s
                Dampak  : %s
                Biaya   : %s
                Risiko  : %s
                Butuh   : %s""".formatted(d.problem(), d.businessImpact(), d.cost(), d.businessRisk(), d.ask());
    }

    static String forEngineer(Decision d) {
        return """
                Masalah : %s
                Desain  : %s
                Ditolak : %s
                Risiko  : %s""".formatted(d.problem(), d.design(), String.join("; ", d.rejected()), d.technicalRisk());
    }

    public static void main(String[] args) {
        // angka dan estimasi di bawah fiktif
        var decision = new Decision(
                "checkout gagal saat flash sale",
                "8 dari 100 pembeli gagal bayar di jam puncak",
                "2 engineer selama 3 minggu",
                "status pesanan bisa tertunda beberapa detik",
                "setuju tunda fitur wishlist 3 minggu",
                "order masuk queue, payment diproses worker dengan idempotency key",
                List.of("tambah instance: bottleneck ada di payment gateway",
                        "retry sinkron: memperparah antrean"),
                "pesan terkirim dua kali, worker wajib idempotent");

        String stakeholder = forStakeholder(decision);
        String engineer = forEngineer(decision);

        System.out.println("--- Untuk stakeholder ---\n" + stakeholder);
        System.out.println("\n--- Untuk engineer ---\n" + engineer);

        boolean leaksJargon = List.of("queue", "worker", "idempot").stream()
                .anyMatch(stakeholder.toLowerCase()::contains);
        if (leaksJargon || !stakeholder.contains(decision.ask()) || !engineer.contains("Ditolak")) {
            throw new AssertionError("demo behaviour changed");
        }
    }
}
