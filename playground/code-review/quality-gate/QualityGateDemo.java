import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

// Dua aturan lesson 8.3: gate menahan merge, SLA membatasi waktu respons pertama.
public class QualityGateDemo {

    record Pr(String name, boolean testsPass, int newSeriousIssues, double newCodeCoverage, int approvals) {}

    static List<String> blockers(Pr pr) {
        var reasons = new ArrayList<String>();
        if (!pr.testsPass()) reasons.add("test merah");
        if (pr.newSeriousIssues() > 0) reasons.add("temuan serius baru");
        if (pr.newCodeCoverage() < 80) reasons.add("coverage kode baru < 80%");
        if (pr.approvals() < 1) reasons.add("belum ada approval");
        return reasons;
    }

    // shortcut: batas = jam yang sama di hari kerja berikutnya, hari libur nasional diabaikan;
    // pakai kalender kerja tim kalau mau dipakai sungguhan.
    static boolean overSla(LocalDateTime requested, LocalDateTime firstResponse) {
        var deadline = requested.plusDays(1);
        while (deadline.getDayOfWeek() == DayOfWeek.SATURDAY || deadline.getDayOfWeek() == DayOfWeek.SUNDAY) {
            deadline = deadline.plusDays(1);
        }
        return firstResponse.isAfter(deadline);
    }

    public static void main(String[] args) {
        var hotfix = new Pr("hotfix pembayaran", false, 0, 85, 0);
        var clean = new Pr("hotfix + test callback dobel", true, 0, 90, 1);
        for (var pr : List.of(hotfix, clean)) {
            System.out.println(pr.name() + " -> " + (blockers(pr).isEmpty() ? "boleh merge" : "ditahan " + blockers(pr)));
        }

        var friday = LocalDateTime.of(2026, 11, 27, 16, 0);
        var monday = LocalDateTime.of(2026, 11, 30, 10, 0);
        var tuesday = LocalDateTime.of(2026, 12, 1, 10, 0);
        System.out.println("dibalas Senin pagi, lewat SLA? " + overSla(friday, monday));
        System.out.println("dibalas Selasa pagi, lewat SLA? " + overSla(friday, tuesday));

        check(blockers(hotfix).equals(List.of("test merah", "belum ada approval")), "hotfix harus ditahan");
        check(blockers(clean).isEmpty(), "PR bersih harus lolos");
        check(!overSla(friday, monday), "akhir pekan tidak dihitung");
        check(overSla(friday, tuesday), "Selasa sudah lewat");
    }

    static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
