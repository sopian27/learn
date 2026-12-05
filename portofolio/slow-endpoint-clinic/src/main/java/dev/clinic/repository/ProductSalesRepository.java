package dev.clinic.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import dev.clinic.domain.ProductSales;

@Repository
public interface ProductSalesRepository extends JpaRepository<ProductSales, Integer> {

    List<ProductSales> findByCategoryId(Integer categoryId);
    
}