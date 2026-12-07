package dev.clinic;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.clinic.domain.Orders;
import dev.clinic.domain.Users;
import dev.clinic.dto.MonthlyCategoryReportDTO;
import dev.clinic.dto.OrdersDTO;
import dev.clinic.dto.ProductSalesDTO;
import dev.clinic.repository.CategoriesRepository;
import dev.clinic.repository.OrdersRepository;
import dev.clinic.repository.UsersRepository;

@Service
public class ClinicService {
    
    private final OrdersRepository ordersRepository;

    private final CategoriesRepository categoriesRepository;
    private final UsersRepository usersRepository;

    public ClinicService(OrdersRepository ordersRepository, CategoriesRepository categoriesRepository, UsersRepository usersRepository) {
        this.ordersRepository = ordersRepository;
        this.categoriesRepository = categoriesRepository;
        this.usersRepository = usersRepository;
    }

    public List<OrdersDTO> list() {
       return ordersRepository.list();
       
    }

    @Transactional(readOnly = true)
    public List<OrdersDTO> listNplus1() {
        List<Orders> orders = ordersRepository.findLatest100();
        List<OrdersDTO> ordersDTOs = new java.util.ArrayList<>();
         for (Orders order : orders) {
                Users user = usersRepository.findById(order.getUserId()).orElseThrow();
                OrdersDTO ordersDTO = new OrdersDTO(order.getId(), user.getName(), order.getTotal(), order.getCreatedAt());
                ordersDTOs.add(ordersDTO);
                
          }
          return ordersDTOs;
       
    }

    public List<OrdersDTO> latestOrdersByUserId(int userId) {
        return ordersRepository.findLatestByUserId(userId);
    }

    public List<ProductSalesDTO> getProductSalesByCategoryId(int categoryId) {
        return ordersRepository.getProductSales(categoryId, categoriesRepository.findSubtreeIds(categoryId));
    }

    public List<MonthlyCategoryReportDTO> monthlyCategoryReport() {
        return ordersRepository.monthlyCategoryReport().stream()
                .map(r -> new MonthlyCategoryReportDTO(r.getBulan(), r.getCategoryId(), r.getCategoryName(),
                        r.getJumlahOrder(), r.getOmzet(), r.getTotalPerCategory(), r.getRankCategory()))
                .toList();
    }

    public List<OrdersDTO> listByCategoryId(int categoryId) {
        return ordersRepository.listByCategoryIds(categoriesRepository.findSubtreeIds(categoryId));
    }
        
}
