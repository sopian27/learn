package dev.cryptoportfolio;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import dev.cryptoportfolio.dto.PositionResponse;

@WebMvcTest(PortfolioController.class)
class PortfolioControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    PortfolioService service;

    @MockitoBean
    PortfolioReportService reports;

    @MockitoBean
    PortfolioValuationService valuations;

    private static String buy(String quantity) {
        return "{\"symbol\":\"BTC\",\"type\":\"BUY\",\"quantity\":\"" + quantity + "\",\"price\":\"1\"}";
    }

    @Test
    void missingIdempotencyKeyIs400() throws Exception {
        mvc.perform(post("/v1/portfolios/1/transactions").contentType(MediaType.APPLICATION_JSON).content(buy("1")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void nineteenthDecimalIs400() throws Exception {
        mvc.perform(post("/v1/portfolios/1/transactions").header("Idempotency-Key", "k")
                        .contentType(MediaType.APPLICATION_JSON).content(buy("0.0000000000000000001")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void valuationSerializesUnavailableAsNullNotZero() throws Exception {
        when(valuations.valuation(org.mockito.ArgumentMatchers.eq(1L), org.mockito.ArgumentMatchers.any()))
                .thenReturn(new dev.cryptoportfolio.dto.PortfolioValuationResponse("usd", "0", null, false, List.of(
                        new dev.cryptoportfolio.dto.PortfolioValuationResponse.PositionValue("DOGE", "5", null, null,
                                null, dev.cryptoportfolio.dto.PortfolioValuationResponse.Status.UNAVAILABLE))));

        mvc.perform(get("/v1/portfolios/1/valuation"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.complete").value(false))
                .andExpect(jsonPath("$.priceAsOf").doesNotExist())
                .andExpect(jsonPath("$.positions[0].status").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.positions[0].value").doesNotExist());
    }

    @Test
    void decimalsAreSentAsPlainStrings() throws Exception {
        BigDecimal tiny = new BigDecimal("0.000000000000000001");
        when(service.positions(1)).thenReturn(List.of(new PositionResponse("BTC", tiny, tiny)));

        mvc.perform(get("/v1/portfolios/1/positions"))
                .andExpect(jsonPath("$[0].quantity").value("0.000000000000000001"));
    }
}
