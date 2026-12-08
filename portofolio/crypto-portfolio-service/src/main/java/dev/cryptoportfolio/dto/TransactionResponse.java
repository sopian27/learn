package dev.cryptoportfolio.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;

import dev.cryptoportfolio.constant.TransactionType;

public record TransactionResponse(
        long id,
        String symbol,
        TransactionType type,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal quantity,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal price) {
}
