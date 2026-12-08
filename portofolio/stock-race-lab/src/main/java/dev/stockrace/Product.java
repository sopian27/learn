package dev.stockrace;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Transient;

import org.springframework.data.domain.Persistable;

import jakarta.persistence.Version;

@Entity
public class Product implements Persistable<Long> {

    @Id
    private Long id;

    private int stock;

    // With a client-assigned id, save() would otherwise merge and silently overwrite an existing row.
    @Transient
    private boolean isNew = true;  
      
    @Version
    private Long version;

    protected Product() {
    }

    public Product(Long id, int stock) {
        this.id = id;
        this.stock = stock;
    }

    @Override
    public Long getId() {
        return id;
    }

    public int getStock() {
        return stock;
    }

    public void decreaseStock(int quantity) {
        stock -= quantity;
    }

    @Override
    @JsonIgnore
    public boolean isNew() {
        return isNew;
    }

    @PostLoad
    @PostPersist
    private void markNotNew() {
        isNew = false;
    }
}
