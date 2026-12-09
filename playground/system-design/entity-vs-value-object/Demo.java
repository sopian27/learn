import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Objects;
import java.util.UUID;

public class Demo {

    public static void main(String[] args) {
        var broken = new HashSet<BrokenCustomer>();
        var brokenCustomer = new BrokenCustomer(UUID.randomUUID(), "septi@old.example");
        broken.add(brokenCustomer);
        brokenCustomer.email = "septi@new.example";
        check("bug: customer lost in set after email change", !broken.contains(brokenCustomer));

        var customers = new HashSet<Customer>();
        var customer = new Customer(UUID.randomUUID(), "septi@old.example");
        customers.add(customer);
        customer.changeEmail("septi@new.example");
        check("fix: customer still found, identity is the id", customers.contains(customer));

        check("BigDecimal.equals treats 10 and 10.00 as different",
                !new BigDecimal("10").equals(new BigDecimal("10.00")));
        check("fix: Money normalizes scale",
                Money.rupiah("10").equals(Money.rupiah("10.00")));
    }

    private static void check(String label, boolean passed) {
        if (!passed) {
            throw new AssertionError(label);
        }
        System.out.println("OK  " + label);
    }

    private static final class BrokenCustomer {
        private final UUID id;
        private String email;

        private BrokenCustomer(UUID id, String email) {
            this.id = id;
            this.email = email;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof BrokenCustomer that
                    && id.equals(that.id)
                    && email.equals(that.email);
        }

        @Override
        public int hashCode() {
            return Objects.hash(id, email);
        }
    }

    private static final class Customer {
        private final UUID id;
        private String email;

        private Customer(UUID id, String email) {
            this.id = id;
            this.email = email;
        }

        private void changeEmail(String newEmail) {
            this.email = newEmail;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Customer that && id.equals(that.id);
        }

        @Override
        public int hashCode() {
            return id.hashCode();
        }
    }

    private record Money(BigDecimal amount, String currency) {
        private Money {
            // Rupiah is kept at 2 decimals; UNNECESSARY rejects input that would need rounding.
            amount = amount.setScale(2, java.math.RoundingMode.UNNECESSARY);
        }

        private static Money rupiah(String amount) {
            return new Money(new BigDecimal(amount), "IDR");
        }
    }
}
