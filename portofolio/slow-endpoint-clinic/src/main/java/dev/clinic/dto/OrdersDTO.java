package dev.clinic.dto;

import java.math.BigDecimal;
public class OrdersDTO {

    private int id;
    private String userName;
    private BigDecimal total;
    private java.sql.Timestamp createdAt;

    public OrdersDTO(int id, String userName, BigDecimal total, java.sql.Timestamp createdAt) {
        this.id = id;
        this.userName = userName;
        this.total = total;
        this.createdAt = createdAt;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getUserName() {
        return userName;
    }

    public void setUserName(String userName) {
        this.userName = userName;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public void setTotal(BigDecimal total) {
        this.total = total;
    }

    public java.sql.Timestamp getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(java.sql.Timestamp createdAt) {
        this.createdAt = createdAt;
    }
}

