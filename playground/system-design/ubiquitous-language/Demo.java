import java.util.List;

// Lesson 4.1: kata "close" dipakai tim berbeda dengan arti berbeda, jadi laporan refund salah. Bahasa business jadi nama kode menutup celahnya.
public class Demo {

    // ---------- SEBELUM: satu kata "close" dipakai untuk semua ujung order ----------
    static class LegacyOrder {
        final String id;
        final boolean paid;
        int status = 0; // 0 = open, 9 = closed

        LegacyOrder(String id, boolean paid) {
            this.id = id;
            this.paid = paid;
        }

        void close() {
            status = 9;
        }
    }

    // Finance: "closed + paid = pelanggan batal setelah bayar, wajib refund". Padahal order yang selesai dikirim juga closed.
    static boolean legacyNeedsRefund(LegacyOrder order) {
        return order.status == 9 && order.paid;
    }

    // ---------- SESUDAH: nama sama dengan kata yang diucapkan business ----------
    enum OrderState { OPEN, CANCELLED, EXPIRED, FULFILLED }

    static class Order {
        final String id;
        final boolean paid;
        private OrderState state = OrderState.OPEN;

        Order(String id, boolean paid) {
            this.id = id;
            this.paid = paid;
        }

        // "Pelanggan membatalkan pesanan"
        void cancel() {
            state = OrderState.CANCELLED;
        }

        // "Pesanan kedaluwarsa karena tidak dibayar"
        void expire() {
            state = OrderState.EXPIRED;
        }

        // "Pesanan terpenuhi (sudah sampai)"
        void fulfill() {
            state = OrderState.FULFILLED;
        }

        // Aturan business ditulis dengan kata business: refund hanya untuk pesanan dibatalkan yang sudah dibayar.
        boolean needsRefund() {
            return state == OrderState.CANCELLED && paid;
        }
    }

    public static void main(String[] args) {
        System.out.println("--- Sebelum: semua ujung order bernama close() ---");
        LegacyOrder cancelledAfterPay = new LegacyOrder("A-1", true);
        LegacyOrder delivered = new LegacyOrder("A-2", true);
        cancelledAfterPay.close();
        delivered.close();
        for (LegacyOrder o : List.of(cancelledAfterPay, delivered)) {
            System.out.println(o.id + " butuh refund? " + legacyNeedsRefund(o));
        }
        System.out.println("A-2 sudah sampai tapi ikut di-refund: bug komunikasi, bukan bug logika.");

        System.out.println("--- Sesudah: cancel / expire / fulfill ---");
        Order a1 = new Order("A-1", true);
        Order a2 = new Order("A-2", true);
        Order a3 = new Order("A-3", false);
        a1.cancel();
        a2.fulfill();
        a3.expire();
        for (Order o : List.of(a1, a2, a3)) {
            System.out.println(o.id + " butuh refund? " + o.needsRefund());
        }
    }
}
