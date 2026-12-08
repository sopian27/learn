package dev.cryptoportfolio.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import dev.cryptoportfolio.domain.Portfolio;

public interface PortfolioRepository extends JpaRepository<Portfolio, Long> {
}
