package dev.clinic.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record MonthlyCategoryReportDTO(
        LocalDate bulan,
        Integer categoryId,
        String categoryName,
        Long jumlahOrder,
        BigDecimal omzet,
        BigDecimal totalPerCategory,
        Long rankCategory) {
}
