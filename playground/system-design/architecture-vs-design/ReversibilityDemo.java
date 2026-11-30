import java.util.UUID;
import java.util.function.LongUnaryOperator;

public class ReversibilityDemo {

    // Design: aturan diskon hidup di dalam service. Tidak ada pihak luar yang tahu rumusnya.
    static final LongUnaryOperator FLAT_DISCOUNT = total -> total - 5_000;
    static final LongUnaryOperator PERCENT_DISCOUNT = total -> total * 90 / 100;

    // Architecture: bentuk orderId keluar dari service, dipakai consumer lain.
    // Consumer ini milik tim lain dan menganggap orderId selalu angka.
    static String financeConsumer(String orderId) {
        return "finance mencatat order #" + Long.parseLong(orderId);
    }

    // Consumer yang sejak awal memperlakukan orderId sebagai teks opaque.
    static String opaqueConsumer(String orderId) {
        return "finance mencatat order #" + orderId;
    }

    public static void main(String[] args) {
        System.out.println("== Two-way door: ganti rumus diskon ==");
        System.out.println("flat    : " + FLAT_DISCOUNT.applyAsLong(100_000));
        System.out.println("percent : " + PERCENT_DISCOUNT.applyAsLong(100_000));
        System.out.println("Yang diubah: satu baris. Consumer tidak sadar.\n");

        System.out.println("== One-way door: ganti orderId dari angka ke UUID ==");
        String oldId = "1001";
        String newId = UUID.randomUUID().toString();
        System.out.println(financeConsumer(oldId));
        try {
            financeConsumer(newId);
            throw new IllegalStateException("harusnya consumer lama gagal");
        } catch (NumberFormatException e) {
            System.out.println("consumer lama rusak: " + e.getMessage() + "\n");
        }

        System.out.println("== Kalau kontraknya opaque sejak awal ==");
        System.out.println(opaqueConsumer(oldId));
        System.out.println(opaqueConsumer(newId));
    }
}
