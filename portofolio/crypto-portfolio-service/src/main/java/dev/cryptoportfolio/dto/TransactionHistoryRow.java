package dev.cryptoportfolio.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record TransactionHistoryRow(
        long id,
        String symbol,
        String type,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal quantity,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal price,
        OffsetDateTime createdAt,
        long symbolSeq,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal runningQuantity,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal runningNetCash) {
}
