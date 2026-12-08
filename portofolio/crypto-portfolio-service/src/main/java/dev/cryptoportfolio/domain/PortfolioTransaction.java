package dev.cryptoportfolio.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

import java.math.BigDecimal;

import dev.cryptoportfolio.constant.TransactionType;

@Entity
public class PortfolioTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "portfolio_id")
    private Long portfolioId;

    private String symbol;

    @Enumerated(EnumType.STRING)
    private TransactionType type;

    private BigDecimal quantity;

    private BigDecimal price;

    @Column(name = "idempotency_key")
    private String idempotencyKey;

    protected PortfolioTransaction() {
    }

    public PortfolioTransaction(Long portfolioId, String symbol, TransactionType type,
            BigDecimal quantity, BigDecimal price, String idempotencyKey) {
        this.portfolioId = portfolioId;
        this.symbol = symbol;
        this.type = type;
        this.quantity = quantity;
        this.price = price;
        this.idempotencyKey = idempotencyKey;
    }

    public Long getId() {
        return id;
    }

    public String getSymbol() {
        return symbol;
    }

    public TransactionType getType() {
        return type;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public BigDecimal getPrice() {
        return price;
    }
}
