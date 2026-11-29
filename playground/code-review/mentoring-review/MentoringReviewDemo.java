import java.util.HashSet;
import java.util.Set;

// Run: java -ea MentoringReviewDemo.java
@SuppressWarnings({"PMD.NoPackage", "PMD.UseUtilityClass"})
public class MentoringReviewDemo {

    static long balance;
    static final Set<String> processed = new HashSet<>();

    // PR 1 and PR 2 as first submitted: a client retry applies the money twice.
    static void refundNaive(String requestId, long amount) {
        balance += amount;
    }

    static void cashbackNaive(String requestId, long amount) {
        balance += amount;
    }

    // After the author learned the question "what if this runs twice?".
    // shortcut: in-memory set, single thread; production needs a UNIQUE constraint in the same DB
    // transaction.
    static void applyOnce(String requestId, long amount) {
        if (processed.add(requestId)) {
            balance += amount;
        }
    }

    interface MoneyOp {
        void apply(String requestId, long amount);
    }

    static long runTwice(MoneyOp op, String requestId) {
        balance = 0;
        op.apply(requestId, 50_000);
        op.apply(requestId, 50_000); // retry after timeout
        return balance;
    }

    public static void main(String[] args) {
        long refundBug = runTwice(MentoringReviewDemo::refundNaive, "refund-1");
        long cashbackBug = runTwice(MentoringReviewDemo::cashbackNaive, "cashback-1");
        long refundFixed = runTwice(MentoringReviewDemo::applyOnce, "refund-2");
        long cashbackFixed = runTwice(MentoringReviewDemo::applyOnce, "cashback-2");

        System.out.println("refund naive   : " + refundBug);
        System.out.println("cashback naive : " + cashbackBug + "  (same mistake, next PR)");
        System.out.println("refund fixed   : " + refundFixed);
        System.out.println("cashback fixed : " + cashbackFixed);

        assert refundBug == 100_000 && cashbackBug == 100_000;
        assert refundFixed == 50_000 && cashbackFixed == 50_000;
    }
}
