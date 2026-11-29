import java.util.List;
import java.util.Set;

// Run: java -ea StandardRolloutDemo.java
@SuppressWarnings({"PMD.NoPackage", "PMD.UseUtilityClass"})
public class StandardRolloutDemo {

    enum Mode {
        WARN,
        BLOCK_NEW,
        BLOCK_ALL
    }

    record Violation(String rule, String location) {}

    // Violations that already existed on the day the rule was announced.
    static final Set<Violation> BASELINE =
            Set.of(
                    new Violation("no-pii-in-log", "OrderService.create"),
                    new Violation("no-pii-in-log", "RefundService.refund"));

    // The old debt is still there, and one PR adds a new violation.
    static final List<Violation> PULL_REQUEST =
            List.of(
                    new Violation("no-pii-in-log", "OrderService.create"),
                    new Violation("no-pii-in-log", "RefundService.refund"),
                    new Violation("no-pii-in-log", "CashbackService.grant"));

    static List<Violation> blocking(Mode mode, List<Violation> found) {
        return switch (mode) {
            case WARN -> List.of();
            case BLOCK_NEW -> found.stream().filter(v -> !BASELINE.contains(v)).toList();
            case BLOCK_ALL -> found;
        };
    }

    public static void main(String[] args) {
        for (Mode mode : Mode.values()) {
            List<Violation> blocked = blocking(mode, PULL_REQUEST);
            System.out.println(
                    mode
                            + ": "
                            + (blocked.isEmpty() ? "PASS" : "FAIL")
                            + ", blocking "
                            + blocked.size()
                            + " of "
                            + PULL_REQUEST.size()
                            + " violations");
            blocked.forEach(v -> System.out.println("  " + v.location()));
        }

        assert blocking(Mode.WARN, PULL_REQUEST).isEmpty();
        assert blocking(Mode.BLOCK_NEW, PULL_REQUEST).size() == 1;
        assert blocking(Mode.BLOCK_ALL, PULL_REQUEST).size() == 3;
    }
}
