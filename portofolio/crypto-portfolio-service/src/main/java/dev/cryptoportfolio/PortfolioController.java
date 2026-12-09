package dev.cryptoportfolio;

import java.time.Instant;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import dev.cryptoportfolio.dto.CreatePortfolioRequest;
import dev.cryptoportfolio.dto.PortfolioResponse;
import dev.cryptoportfolio.dto.PortfolioValuationResponse;
import dev.cryptoportfolio.dto.PositionResponse;
import dev.cryptoportfolio.dto.TransactionHistoryRow;
import dev.cryptoportfolio.dto.TransactionRequest;
import dev.cryptoportfolio.dto.TransactionResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/v1/portfolios")
public class PortfolioController {

    private final PortfolioService service;

    private final PortfolioReportService reports;

    private final PortfolioValuationService valuations;

    public PortfolioController(PortfolioService service, PortfolioReportService reports,
            PortfolioValuationService valuations) {
        this.service = service;
        this.reports = reports;
        this.valuations = valuations;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PortfolioResponse create(@Valid @RequestBody CreatePortfolioRequest request) {
        return service.create(request);
    }

    @PostMapping("/{id}/transactions")
    @ResponseStatus(HttpStatus.CREATED)
    public TransactionResponse record(
            @PathVariable long id,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String idempotencyKey,
            @Valid @RequestBody TransactionRequest request) {
        return service.record(id, idempotencyKey, request);
    }

    @GetMapping("/{id}/positions")
    public List<PositionResponse> positions(@PathVariable long id) {
        return service.positions(id);
    }

    @GetMapping("/{id}/valuation")
    public PortfolioValuationResponse valuation(@PathVariable long id) {
        return valuations.valuation(id, Instant.now());
    }

    @GetMapping("/{id}/report/history")
    public List<TransactionHistoryRow> history(
            @PathVariable long id,
            @RequestParam(defaultValue = "100") @Min(1) @Max(500) int limit) {
        return reports.history(id, limit);
    }
}
