import java.math.BigDecimal;

// Tiga bug di method *Buggy sengaja ditulis supaya ditandai static analyzer.
public class RefundAnalysisDemo {

    // SpotBugs: return value diabaikan (BigDecimal immutable).
    static BigDecimal netBuggy(BigDecimal amount, BigDecimal fee) {
        amount.subtract(fee);
        return amount;
    }

    static BigDecimal netFixed(BigDecimal amount, BigDecimal fee) {
        return amount.subtract(fee);
    }

    // SpotBugs/PMD: String dibandingkan pakai ==.
    static boolean refundableBuggy(String status) {
        return status == "PAID";
    }

    static boolean refundableFixed(String status) {
        return "PAID".equals(status);
    }

    // PMD/Checkstyle: catch kosong menelan kegagalan.
    static boolean sendBuggy(Runnable gateway) {
        try {
            gateway.run();
        } catch (RuntimeException e) {
        }
        return true;
    }

    static boolean sendFixed(Runnable gateway) {
        try {
            gateway.run();
            return true;
        } catch (RuntimeException e) {
            System.err.println("refund gagal: " + e.getMessage());
            return false;
        }
    }

    public static void main(String[] args) {
        var amount = new BigDecimal("100000");
        var fee = new BigDecimal("2500");
        var statusFromDb = new String("PAID"); // objek baru, seperti string hasil query
        Runnable down = () -> { throw new IllegalStateException("gateway down"); };

        System.out.println("net     buggy=" + netBuggy(amount, fee) + " fixed=" + netFixed(amount, fee));
        System.out.println("paid?   buggy=" + refundableBuggy(statusFromDb) + " fixed=" + refundableFixed(statusFromDb));
        System.out.println("sukses? buggy=" + sendBuggy(down) + " fixed=" + sendFixed(down));

        check(netBuggy(amount, fee).equals(amount), "bug 1 harus tereproduksi");
        check(netFixed(amount, fee).equals(new BigDecimal("97500")), "fee harus terpotong");
        check(!refundableBuggy(statusFromDb) && refundableFixed(statusFromDb), "bug 2");
        check(sendBuggy(down) && !sendFixed(down), "bug 3");
    }

    static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
