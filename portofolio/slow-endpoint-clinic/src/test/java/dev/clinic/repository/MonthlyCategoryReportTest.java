package dev.clinic.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import dev.clinic.dto.MonthlyCategoryRow;

// target=1: hanya V1 (skema). V2 menyuntik 1 juta baris acak, tidak cocok untuk fixture deterministik.
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = "spring.flyway.target=1")
@Testcontainers
class MonthlyCategoryReportTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    OrdersRepository ordersRepository;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void fixture() {
        jdbc.update("INSERT INTO users (id, name) VALUES (1, 'u')");
        jdbc.update("INSERT INTO categories (id, name) VALUES (1, 'A'), (2, 'B'), (3, 'C')");
        // Agustus: A dan B sama-sama 100000 (kembar), C 50000.
        // September: tidak ada kembar, C 70000 mengalahkan A 30000.
        insertOrder(1, 100000, "2026-08-05");
        insertOrder(2, 60000, "2026-08-10");
        insertOrder(2, 40000, "2026-08-20");
        insertOrder(3, 50000, "2026-08-15");
        insertOrder(1, 30000, "2026-09-02");
        insertOrder(3, 70000, "2026-09-03");
    }

    private void insertOrder(int categoryId, int total, String date) {
        jdbc.update("INSERT INTO orders (user_id, total, category_id, created_at) VALUES (1, ?, ?, ?::timestamp)",
                total, categoryId, date);
    }

    private Map<String, Long> rankByCategory(List<MonthlyCategoryRow> rows, LocalDate bulan) {
        return rows.stream()
                .filter(r -> r.getBulan().equals(bulan))
                .collect(Collectors.toMap(MonthlyCategoryRow::getCategoryName, MonthlyCategoryRow::getRankCategory));
    }

    @Test
    void omzet_kembar_dapat_rank_sama_lalu_rank_berikutnya_melompat() {
        List<MonthlyCategoryRow> rows = ordersRepository.monthlyCategoryReport();

        assertThat(rankByCategory(rows, LocalDate.of(2026, 8, 1)))
                .containsEntry("A", 1L)
                .containsEntry("B", 1L)
                .containsEntry("C", 3L);
    }

    @Test
    void bulan_tanpa_kembar_dirangking_berurutan() {
        List<MonthlyCategoryRow> rows = ordersRepository.monthlyCategoryReport();

        assertThat(rankByCategory(rows, LocalDate.of(2026, 9, 1)))
                .containsEntry("C", 1L)
                .containsEntry("A", 2L);
    }

    @Test
    void baris_terurut_per_bulan_dan_rank_naik_dalam_bulan() {
        List<MonthlyCategoryRow> rows = ordersRepository.monthlyCategoryReport();

        assertThat(rows).hasSize(5);
        assertThat(rows).extracting(MonthlyCategoryRow::getBulan).isSorted();
        assertThat(rows.subList(0, 3)).extracting(MonthlyCategoryRow::getRankCategory).containsExactly(1L, 1L, 3L);
        assertThat(rows.subList(0, 3)).extracting(MonthlyCategoryRow::getCategoryName).containsExactly("A", "B", "C");
        assertThat(rows.subList(3, 5)).extracting(MonthlyCategoryRow::getRankCategory).containsExactly(1L, 2L);
    }

    @Test
    void jumlah_order_dan_omzet_per_bulan_per_category() {
        MonthlyCategoryRow b = row(ordersRepository.monthlyCategoryReport(), "B", LocalDate.of(2026, 8, 1));

        assertThat(b.getJumlahOrder()).isEqualTo(2L);
        assertThat(b.getOmzet()).isEqualByComparingTo("100000");
    }

    @Test
    void total_per_category_menjumlah_lintas_bulan() {
        // A: 100000 (Agu) + 30000 (Sep), nilai sama di kedua baris A
        List<MonthlyCategoryRow> rows = ordersRepository.monthlyCategoryReport();

        assertThat(row(rows, "A", LocalDate.of(2026, 8, 1)).getTotalPerCategory()).isEqualByComparingTo("130000");
        assertThat(row(rows, "A", LocalDate.of(2026, 9, 1)).getTotalPerCategory()).isEqualByComparingTo("130000");
    }

    private MonthlyCategoryRow row(List<MonthlyCategoryRow> rows, String category, LocalDate bulan) {
        return rows.stream()
                .filter(r -> r.getCategoryName().equals(category) && r.getBulan().equals(bulan))
                .findFirst().orElseThrow();
    }
}
