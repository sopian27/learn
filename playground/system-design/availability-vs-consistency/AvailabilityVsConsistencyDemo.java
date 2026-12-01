import java.util.Set;
import java.util.TreeSet;

/** Demo: a network partition splits two data centres. What does each side do with a write? */
public class AvailabilityVsConsistencyDemo {

    /** Stock kept AP: each side sells from its own stale copy, so both say yes. */
    static int sellDuringPartitionAp(int stock) {
        int sideA = stock;
        int sideB = stock;
        int sold = 0;
        if (sideA > 0) { sideA--; sold++; }
        if (sideB > 0) { sideB--; sold++; }
        return sold;
    }

    /** Stock kept CP: only the side that can reach a majority of 3 replicas may write. */
    static int sellDuringPartitionCp(int stock) {
        int sold = 0;
        for (int reachableReplicas : new int[] {2, 1}) {
            if (reachableReplicas >= 2 && stock > 0) {
                stock--;
                sold++;
            } else {
                System.out.println("  side with " + reachableReplicas + " replica(s): REJECTED");
            }
        }
        return sold;
    }

    /** Cart kept AP: after the partition heals, merge by union (the idea from the Dynamo paper). */
    static Set<String> mergeCarts(Set<String> left, Set<String> right) {
        Set<String> merged = new TreeSet<>(left);
        merged.addAll(right);
        return merged;
    }

    public static void main(String[] args) {
        System.out.println("== stock = 1, AP ==");
        int soldAp = sellDuringPartitionAp(1);
        System.out.println("sold " + soldAp + " (oversell)");

        System.out.println("== stock = 1, CP ==");
        int soldCp = sellDuringPartitionCp(1);
        System.out.println("sold " + soldCp);

        System.out.println("== cart, AP + merge ==");
        // Both sides start from [book, mouse]. A removes mouse, B adds cable.
        Set<String> cart = mergeCarts(Set.of("book"), Set.of("book", "mouse", "cable"));
        System.out.println("merged " + cart + " (cable kept, removed mouse is back)");

        if (soldAp != 2 || soldCp != 1 || !cart.equals(Set.of("book", "cable", "mouse"))) {
            throw new AssertionError("demo behaviour changed");
        }
    }
}
