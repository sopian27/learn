import java.util.ArrayList;
import java.util.List;
import java.util.Set;

// Run: java -ea ReviewCultureDemo.java
@SuppressWarnings({"PMD.NoPackage", "PMD.UseUtilityClass"})
public class ReviewCultureDemo {

    record Change(String name, boolean publicApi, boolean movesMoney) {}

    // A small team: nobody holds a formal "readability" certificate.
    static final Set<String> AVAILABLE = Set.of("peer", "owner", "api-reviewer");

    // Copied from a large company: the same approvals for every change.
    static List<String> copied(Change change) {
        return List.of("peer", "owner", "readability");
    }

    // Adapted: one peer by default, extra eyes only where the risk is.
    static List<String> adapted(Change change) {
        List<String> required = new ArrayList<>(List.of("peer"));
        if (change.movesMoney()) {
            required.add("owner");
        }
        if (change.publicApi()) {
            required.add("api-reviewer");
        }
        return required;
    }

    static boolean canMerge(List<String> required) {
        return AVAILABLE.containsAll(required);
    }

    public static void main(String[] args) {
        List<Change> changes =
                List.of(
                        new Change("fix typo in log message", false, false),
                        new Change("change refund calculation", false, true),
                        new Change("rename field in order response", true, false));

        for (Change change : changes) {
            System.out.println(change.name());
            System.out.println(
                    "  copied : " + copied(change) + " mergeable=" + canMerge(copied(change)));
            System.out.println(
                    "  adapted: " + adapted(change) + " mergeable=" + canMerge(adapted(change)));
        }

        assert changes.stream().noneMatch(c -> canMerge(copied(c)));
        assert changes.stream().allMatch(c -> canMerge(adapted(c)));
        assert adapted(changes.get(0)).equals(List.of("peer"));
        assert adapted(changes.get(1)).contains("owner");
        assert adapted(changes.get(2)).contains("api-reviewer");
    }
}
