package dev.cryptoportfolio.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import dev.cryptoportfolio.domain.Position;

public interface PositionRepository extends JpaRepository<Position, Long> {

    List<Position> findByPortfolioId(Long portfolioId);

    Optional<Position> findByPortfolioIdAndSymbol(Long portfolioId, String symbol);
}
