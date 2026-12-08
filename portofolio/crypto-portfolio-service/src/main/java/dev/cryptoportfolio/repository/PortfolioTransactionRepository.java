package dev.cryptoportfolio.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import dev.cryptoportfolio.domain.PortfolioTransaction;

public interface PortfolioTransactionRepository extends JpaRepository<PortfolioTransaction, Long> {

    Optional<PortfolioTransaction> findByPortfolioIdAndIdempotencyKey(Long portfolioId, String idempotencyKey);
}
