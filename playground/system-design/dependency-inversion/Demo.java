// Lesson 3.2: domain yang memiliki interface-nya sendiri bisa dites dan ganti vendor tanpa disentuh.
public class Demo {

    // ---------- SEBELUM: domain bergantung ke detail ----------
    static class StripeClient {
        void charge(long amount) {
            throw new IllegalStateException("tidak ada jaringan ke Stripe");
        }
    }

    static class CheckoutBefore {
        private final StripeClient stripeClient;

        CheckoutBefore(StripeClient stripeClient) { this.stripeClient = stripeClient; }

        void checkout(long total) { stripeClient.charge(total); }
    }

    // ---------- SESUDAH: domain punya port, infrastruktur yang menyesuaikan ----------
    // Bagian "domain" (di proyek nyata: package order.domain)
    interface PaymentPort {
        void pay(long amount);
    }

    static class CheckoutAfter {
        private final PaymentPort paymentPort;

        CheckoutAfter(PaymentPort paymentPort) { this.paymentPort = paymentPort; }

        void checkout(long total) {
            if (total < 10_000) throw new IllegalArgumentException("minimal 10000");
            paymentPort.pay(total);
        }
    }

    // Bagian "infrastruktur" (di proyek nyata: package order.infra). Panah import menunjuk ke domain.
    static class StripeAdapter implements PaymentPort {
        private final StripeClient client = new StripeClient();

        @Override
        public void pay(long amount) { client.charge(amount); }
    }

    static class XenditAdapter implements PaymentPort {
        @Override
        public void pay(long amount) { System.out.println("  Xendit charge " + amount); }
    }

    static class FakePayment implements PaymentPort {
        long paid;

        @Override
        public void pay(long amount) { paid = amount; }
    }

    public static void main(String[] args) {
        System.out.println("SEBELUM: test checkout butuh Stripe asli");
        try {
            new CheckoutBefore(new StripeClient()).checkout(50_000);
        } catch (IllegalStateException e) {
            System.out.println("  gagal: " + e.getMessage());
        }

        System.out.println("SESUDAH: test domain pakai fake, tanpa jaringan");
        FakePayment fake = new FakePayment();
        new CheckoutAfter(fake).checkout(50_000);
        System.out.println("  tercatat bayar: " + fake.paid);

        System.out.println("SESUDAH: ganti vendor, CheckoutAfter tidak diubah");
        new CheckoutAfter(new XenditAdapter()).checkout(50_000);
    }
}
