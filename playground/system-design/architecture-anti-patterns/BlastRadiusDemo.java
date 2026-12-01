import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Demo: if one module changes, how many modules might be affected? */
public class BlastRadiusDemo {

    // key depends on every module in its list
    static final Map<String, List<String>> MUD = Map.of(
            "checkout", List.of("voucher", "payment", "report"),
            "voucher", List.of("checkout", "report"),
            "payment", List.of("checkout", "voucher"),
            "report", List.of("payment"));

    static final Map<String, List<String>> LAYERED = Map.of(
            "checkout", List.of("voucher", "payment"),
            "voucher", List.of(),
            "payment", List.of(),
            "report", List.of("checkout"));

    /** All modules that depend on the changed one, directly or through others. */
    static Set<String> affectedBy(Map<String, List<String>> deps, String changed) {
        Set<String> affected = new TreeSet<>();
        boolean grew = true;
        while (grew) {
            grew = false;
            for (var module : deps.entrySet()) {
                boolean touches = module.getValue().stream()
                        .anyMatch(d -> d.equals(changed) || affected.contains(d));
                if (touches && !module.getKey().equals(changed)) {
                    grew |= affected.add(module.getKey());
                }
            }
        }
        return affected;
    }

    public static void main(String[] args) {
        Set<String> mud = affectedBy(MUD, "voucher");
        Set<String> layered = affectedBy(LAYERED, "voucher");

        System.out.println("change voucher, mud:     " + mud);
        System.out.println("change voucher, layered: " + layered);

        if (!mud.equals(Set.of("checkout", "payment", "report"))
                || !layered.equals(Set.of("checkout", "report"))) {
            throw new AssertionError("demo behaviour changed");
        }
    }
}
