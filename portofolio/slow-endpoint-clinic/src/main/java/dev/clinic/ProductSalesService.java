package dev.clinic;

import java.util.List;

import org.springframework.stereotype.Service;

import dev.clinic.domain.ProductSales;
import dev.clinic.dto.ProductSalesDTO;
import dev.clinic.repository.CategoriesRepository;
import dev.clinic.repository.ProductSalesRepository;

@Service
public class ProductSalesService {
    
    private final ProductSalesRepository productSalesRepository;
    private final CategoriesRepository categoriesRepository;

    public ProductSalesService(ProductSalesRepository productSalesRepository, 
        CategoriesRepository categoriesRepository) {
        this.productSalesRepository = productSalesRepository;
        this.categoriesRepository = categoriesRepository;
    }
        
        
}
