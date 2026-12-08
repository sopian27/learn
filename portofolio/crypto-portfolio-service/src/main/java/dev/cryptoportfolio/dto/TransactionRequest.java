package dev.cryptoportfolio.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

import dev.cryptoportfolio.constant.TransactionType;

public record TransactionRequest(
        @NotBlank @Size(max = 20) String symbol,
        @NotNull TransactionType type,
        @NotNull @Positive @Digits(integer = 20, fraction = 18) BigDecimal quantity,
        @NotNull @Positive @Digits(integer = 20, fraction = 18) BigDecimal price) {
}
