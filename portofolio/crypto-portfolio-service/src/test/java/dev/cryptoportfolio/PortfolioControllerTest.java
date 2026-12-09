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
    void decimalsAreSentAsPlainStrings() throws Exception {
        BigDecimal tiny = new BigDecimal("0.000000000000000001");
        when(service.positions(1)).thenReturn(List.of(new PositionResponse("BTC", tiny, tiny)));

        mvc.perform(get("/v1/portfolios/1/positions"))
                .andExpect(jsonPath("$[0].quantity").value("0.000000000000000001"));
    }
}
