// Producer menambah nilai status baru. Dua consumer lama bereaksi berbeda.
public class Demo {

    // Enum versi lama yang masih dipakai Loyalty.
    enum LoyaltyStatus { PAID, CANCELLED }

    static LoyaltyStatus loyaltyParse(String status) {
        return LoyaltyStatus.valueOf(status);
    }

    // Finance versi lama: apa pun selain CANCELLED dianggap lunas.
    static int financeRevenueOld(String status, int total) {
        return "CANCELLED".equals(status) ? 0 : total;
    }

    // Finance setelah diperbaiki: status tak dikenal tidak ditebak.
    static int financeRevenueFixed(String status, int total, int paid) {
        return switch (status) {
            case "PAID" -> total;
            case "PARTIALLY_PAID" -> paid;
            case "CANCELLED" -> 0;
            default -> throw new IllegalArgumentException("status tak dikenal: " + status);
        };
    }

    static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        String status = "PARTIALLY_PAID";

        boolean loyaltyFailed = false;
        try {
            loyaltyParse(status);
        } catch (IllegalArgumentException e) {
            loyaltyFailed = true;
            System.out.println("loyalty lama  -> gagal baca: " + status);
        }
        check(loyaltyFailed, "loyalty lama harus gagal");

        int wrong = financeRevenueOld(status, 100_000);
        System.out.println("finance lama  -> pendapatan=" + wrong + " (tanpa error)");
        check(wrong == 100_000, "finance lama harus salah hitung");

        int right = financeRevenueFixed(status, 100_000, 40_000);
        System.out.println("finance baru  -> pendapatan=" + right);
        check(right == 40_000, "finance baru harus hitung yang dibayar saja");
    }
}
