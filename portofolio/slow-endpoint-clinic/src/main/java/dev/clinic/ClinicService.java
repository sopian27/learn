package dev.clinic;

import java.util.List;

import org.springframework.stereotype.Service;

import dev.clinic.dto.OrdersDTO;
import dev.clinic.dto.ProductSalesDTO;
import dev.clinic.repository.CategoriesRepository;
import dev.clinic.repository.OrdersRepository;

@Service
public class ClinicService {
    
    private final OrdersRepository ordersRepository;

    private final CategoriesRepository categoriesRepository;

    public ClinicService(OrdersRepository ordersRepository, CategoriesRepository categoriesRepository) {
        this.ordersRepository = ordersRepository;
        this.categoriesRepository = categoriesRepository;
    }

    public List<OrdersDTO> list() {
       return ordersRepository.list();
       
    }

    public List<OrdersDTO> latestOrdersByUserId(int userId) {
        return ordersRepository.findLatestByUserId(userId);
    }

    public List<ProductSalesDTO> getProductSalesByCategoryId(int categoryId) {
        return ordersRepository.getProductSales(categoryId, categoriesRepository.findSubtreeIds(categoryId));
    }

    public List<OrdersDTO> listByCategoryId(int categoryId) {
        return ordersRepository.listByCategoryIds(categoriesRepository.findSubtreeIds(categoryId));
    }
        
}
