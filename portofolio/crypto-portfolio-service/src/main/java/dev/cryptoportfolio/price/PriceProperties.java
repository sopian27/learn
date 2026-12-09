package dev.cryptoportfolio.price;

import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("prices")
public record PriceProperties(String baseUrl, String vsCurrency, Map<String, String> coins) {}
