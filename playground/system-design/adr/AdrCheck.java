import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Cek apakah ADR punya bagian wajib format Michael Nygard. Hanya cek judul bagian, bukan mutu isi.
 */
public class AdrCheck {

    static final List<String> REQUIRED = List.of("Status", "Context", "Decision", "Consequences");

    static List<String> missing(List<String> lines) {
        return REQUIRED.stream().filter(section -> !lines.contains("## " + section)).toList();
    }

    public static void main(String[] args) throws IOException {
        for (String file :
                List.of(
                        "doc/contoh-kurang.md",
                        "doc/adr/0001-tabel-job-untuk-notifikasi-order.md")) {
            List<String> missing = missing(Files.readAllLines(Path.of(file)));
            System.out.println(
                    file + " -> " + (missing.isEmpty() ? "lengkap" : "kurang " + missing));
        }
    }
}
