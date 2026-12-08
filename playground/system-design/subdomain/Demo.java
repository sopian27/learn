import java.util.List;

public class Demo {

    enum Subdomain { CORE, SUPPORTING, GENERIC }

    record Capability(String name, boolean winsCustomers, boolean marketSolutionFits, int days) {

        Subdomain classify() {
            if (winsCustomers) {
                return Subdomain.CORE;
            }
            return marketSolutionFits ? Subdomain.GENERIC : Subdomain.SUPPORTING;
        }
    }

    public static void main(String[] args) {
        List<Capability> sprintPlan = List.of(
                new Capability("Mesin pengiriman email", false, true, 30),
                new Capability("Login", false, true, 15),
                new Capability("Admin katalog", false, false, 10),
                new Capability("Aturan promo", true, false, 5));

        for (Capability capability : sprintPlan) {
            System.out.printf("%-24s %-11s %2d hari%n",
                    capability.name(), capability.classify(), capability.days());
        }

        int total = sprintPlan.stream().mapToInt(Capability::days).sum();
        for (Subdomain type : Subdomain.values()) {
            int days = sprintPlan.stream()
                    .filter(capability -> capability.classify() == type)
                    .mapToInt(Capability::days)
                    .sum();
            System.out.printf("%s: %d%% effort%n", type, days * 100 / total);
        }

        check(sprintPlan.get(0).classify() == Subdomain.GENERIC);
        check(sprintPlan.get(2).classify() == Subdomain.SUPPORTING);
        check(sprintPlan.get(3).classify() == Subdomain.CORE);
    }

    // shortcut: two yes/no questions only, add cost and risk scoring for a real portfolio decision
    private static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError();
        }
    }
}
