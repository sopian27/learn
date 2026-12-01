import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Demo: two architecture rules written as code, so a violation fails instead of hiding in a slide. */
public class FitnessFunctionDemo {

    /** Maintainability rule: domain must not depend on infrastructure. Returns the violations. */
    static List<String> layerViolations(Map<String, List<String>> dependencies) {
        List<String> violations = new ArrayList<>();
        dependencies.forEach((from, targets) -> {
            for (String to : targets) {
                if (from.startsWith("domain.") && to.startsWith("infrastructure.")) {
                    violations.add(from + " -> " + to);
                }
            }
        });
        return violations;
    }

    /** Performance rule input: p95 by nearest rank. */
    static long p95(long[] latenciesMs) {
        long[] sorted = latenciesMs.clone();
        Arrays.sort(sorted);
        return sorted[(int) Math.ceil(sorted.length * 0.95) - 1];
    }

    static void report(String rule, boolean passed, String detail) {
        System.out.println((passed ? "PASS " : "FAIL ") + rule + " : " + detail);
    }

    static void check(String build, Map<String, List<String>> dependencies, long[] latenciesMs) {
        System.out.println("== " + build + " ==");
        List<String> violations = layerViolations(dependencies);
        report("domain-isolation", violations.isEmpty(), violations.toString());
        long p95 = p95(latenciesMs);
        report("checkout-p95<=300ms", p95 <= 300, p95 + "ms");
    }

    public static void main(String[] args) {
        // Looks fine in review: one extra import, and the average latency is still under 300ms.
        var shortcut = Map.of("domain.Order", List.of("infrastructure.OrderJpaRepository"));
        long[] slowTail = {100, 110, 120, 130, 140, 150, 160, 170, 900, 950};

        var fixed = Map.of(
                "domain.Order", List.of("domain.OrderRepository"),
                "infrastructure.OrderJpaRepository", List.of("domain.OrderRepository"));
        long[] healthy = {100, 110, 120, 130, 140, 150, 160, 170, 200, 240};

        check("build with shortcut", shortcut, slowTail);
        check("build after fix", fixed, healthy);

        if (layerViolations(shortcut).size() != 1 || p95(slowTail) <= 300) {
            throw new AssertionError("shortcut build must violate both rules");
        }
        if (!layerViolations(fixed).isEmpty() || p95(healthy) > 300) {
            throw new AssertionError("fixed build must pass both rules");
        }
    }
}
