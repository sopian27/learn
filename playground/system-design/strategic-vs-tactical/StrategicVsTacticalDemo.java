import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Demo: reading another team's table directly turns a tactical rename into a cross-team break. */
public class StrategicVsTacticalDemo {

    /** The "table": one row, keyed by column name, owned by the Order team. */
    static Map<String, Object> orderRow(String amountColumn) {
        Map<String, Object> row = new HashMap<>();
        row.put("id", "ORD-1");
        row.put(amountColumn, 150_000L);
        return row;
    }

    // Bug: Reporting depends on the Order team's column name.
    static long reportFromTable(List<Map<String, Object>> table) {
        return table.stream().mapToLong(row -> (Long) row.get("total")).sum();
    }

    // Fix: the Order team publishes a contract and maps its own columns to it.
    record OrderSummary(String orderId, long totalRupiah) {}

    static OrderSummary toSummary(Map<String, Object> row, String amountColumn) {
        return new OrderSummary((String) row.get("id"), (Long) row.get(amountColumn));
    }

    static long reportFromContract(List<OrderSummary> orders) {
        return orders.stream().mapToLong(OrderSummary::totalRupiah).sum();
    }

    public static void main(String[] args) {
        System.out.println("Direct read, before rename: " + reportFromTable(List.of(orderRow("total"))));
        try {
            reportFromTable(List.of(orderRow("grand_total")));
            throw new AssertionError("direct read should break after rename");
        } catch (NullPointerException e) {
            System.out.println("Direct read, after rename: BROKEN (NullPointerException)");
        }

        long viaContract = reportFromContract(
                List.of(toSummary(orderRow("grand_total"), "grand_total")));
        if (viaContract != 150_000L) {
            throw new AssertionError("contract should survive the rename");
        }
        System.out.println("Via contract, after rename: " + viaContract);
    }
}
