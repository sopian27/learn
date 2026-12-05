package dev.clinic.dto;

import java.math.BigDecimal;

public class ProductSalesDTO {
    private String productName;
    private BigDecimal totalSales;

    public ProductSalesDTO(String productName, BigDecimal totalSales) {
        this.productName = productName;
        this.totalSales = totalSales;
    }

    public String getProductName() {
        return productName;
    }

    public void setProductName(String productName) {
        this.productName = productName;
    }

    public BigDecimal getTotalSales() {
        return totalSales;
    }

    public void setTotalSales(BigDecimal totalSales) {
        this.totalSales = totalSales;
    }
}
