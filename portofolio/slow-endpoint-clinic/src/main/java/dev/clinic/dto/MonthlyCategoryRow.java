package dev.clinic.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

// Interface, bukan class/record: native query tidak punya "SELECT new ...", jadi Spring Data
// membaca hasil sebagai Tuple lalu membuat proxy yang getter-nya dicocokkan lewat alias kolom.
// Class/record butuh constructor expression yang hanya didukung JPQL.
public interface MonthlyCategoryRow {
    LocalDate getBulan();
    Integer getCategoryId();
    String getCategoryName();
    Long getJumlahOrder();
    BigDecimal getOmzet();
    BigDecimal getTotalPerCategory();
    Long getRankCategory();
}
