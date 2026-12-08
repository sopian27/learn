package dev.cryptoportfolio.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Version;
import java.math.BigDecimal;

@Entity
public class Position {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "portfolio_id")
    private Long portfolioId;

    private String symbol;

    private BigDecimal quantity = BigDecimal.ZERO;

    @Column(name = "total_cost")
    private BigDecimal totalCost = BigDecimal.ZERO;

    @Version
    private long version;

    protected Position() {
    }

    public Position(Long portfolioId, String symbol) {
        this.portfolioId = portfolioId;
        this.symbol = symbol;
    }

    public void update(BigDecimal quantity, BigDecimal totalCost) {
        this.quantity = quantity;
        this.totalCost = totalCost;
    }

    public String getSymbol() {
        return symbol;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public BigDecimal getTotalCost() {
        return totalCost;
    }
}
