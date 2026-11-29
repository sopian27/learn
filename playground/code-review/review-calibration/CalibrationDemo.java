import java.util.List;

// Run: java -ea CalibrationDemo.java
@SuppressWarnings({"PMD.NoPackage", "PMD.UseUtilityClass"})
public class CalibrationDemo {

    enum Severity {
        BLOCKING,
        SUGGESTION,
        NIT
    }

    record Finding(String name, Severity aji, Severity rahmi, Severity hafidz) {
        boolean agreed() {
            return aji == rahmi && rahmi == hafidz;
        }
    }

    static final Severity B = Severity.BLOCKING;
    static final Severity S = Severity.SUGGESTION;
    static final Severity N = Severity.NIT;

    // Same PR, each reviewer labels alone, before any written definition.
    static final List<Finding> BEFORE =
            List.of(
                    new Finding("transfer without idempotency key", B, B, B),
                    new Finding("N+1 query on order history", S, B, N),
                    new Finding("phone number written to log", N, B, S),
                    new Finding("variable named 'data2'", N, S, B),
                    new Finding("missing test for failed payment", S, B, S));

    // A new PR with the same kinds of defects, after the team wrote its definitions.
    static final List<Finding> AFTER =
            List.of(
                    new Finding("refund without idempotency key", B, B, B),
                    new Finding("N+1 query on invoice list", S, S, S),
                    new Finding("email written to log", B, B, B),
                    new Finding("variable named 'tmp'", N, N, N),
                    new Finding("missing test for failed refund", B, B, S));

    static long agreedCount(List<Finding> findings) {
        return findings.stream().filter(Finding::agreed).count();
    }

    static void report(String title, List<Finding> findings) {
        System.out.println(
                title + ": " + agreedCount(findings) + "/" + findings.size() + " agreed");
        findings.stream()
                .filter(f -> !f.agreed())
                .forEach(f ->
                        System.out.println(
                                "  discuss: "
                                        + f.name()
                                        + " -> "
                                        + f.aji()
                                        + " / "
                                        + f.rahmi()
                                        + " / "
                                        + f.hafidz()));
    }

    public static void main(String[] args) {
        report("before calibration", BEFORE);
        report("after calibration ", AFTER);

        assert agreedCount(BEFORE) == 1;
        assert agreedCount(AFTER) == 4;
    }
}
