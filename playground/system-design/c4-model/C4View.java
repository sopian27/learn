import java.util.List;

/** Satu model sistem order, dua level zoom C4. Output-nya Mermaid, bisa ditempel ke file .md. */
public class C4View {

    record Rel(String from, String label, String to) {}

    // Level 1: sistem kita satu kotak, hanya orang dan sistem luar.
    static final List<Rel> CONTEXT =
            List.of(
                    new Rel(
                            "Pelanggan [Person]",
                            "membuat dan membayar order",
                            "Sistem Order [Software System]"),
                    new Rel(
                            "Sistem Order [Software System]",
                            "minta kirim notifikasi",
                            "Vendor Notifikasi [External System]"));

    // Level 2: kotak Sistem Order dibuka jadi aplikasi dan data store.
    static final List<Rel> CONTAINER =
            List.of(
                    new Rel(
                            "Pelanggan [Person]",
                            "membuat dan membayar order, HTTPS",
                            "Order API [Container: Spring Boot]"),
                    new Rel(
                            "Order API [Container: Spring Boot]",
                            "simpan order dan job, JDBC",
                            "Database [Container: PostgreSQL]"),
                    new Rel(
                            "Worker Notifikasi [Container: Spring Boot]",
                            "ambil job, JDBC",
                            "Database [Container: PostgreSQL]"),
                    new Rel(
                            "Worker Notifikasi [Container: Spring Boot]",
                            "minta kirim notifikasi, HTTPS",
                            "Vendor Notifikasi [External System]"));

    static String mermaid(String title, List<Rel> rels) {
        StringBuilder out = new StringBuilder("---\ntitle: " + title + "\n---\nflowchart LR\n");
        for (Rel r : rels) {
            out.append("  ")
                    .append(node(r.from()))
                    .append(" -->|\"")
                    .append(r.label())
                    .append("\"| ")
                    .append(node(r.to()))
                    .append('\n');
        }
        return out.toString();
    }

    private static String node(String name) {
        return name.replaceAll("[^A-Za-z]", "") + "[\"" + name + "\"]";
    }

    public static void main(String[] args) {
        String context = mermaid("System Context - Sistem Order", CONTEXT);
        String container = mermaid("Container - Sistem Order", CONTAINER);
        // Diagram context tidak boleh bocor detail teknologi.
        if (context.contains("PostgreSQL") || context.contains("Spring Boot")) {
            throw new AssertionError("Context diagram berisi detail teknologi");
        }
        System.out.println(context);
        System.out.println(container);
    }
}
