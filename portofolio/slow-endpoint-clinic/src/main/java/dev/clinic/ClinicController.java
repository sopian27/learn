package dev.clinic;

import org.springframework.http.ResponseEntity;

import dev.clinic.dto.MonthlyCategoryReportDTO;
import dev.clinic.dto.OrdersDTO;
import dev.clinic.dto.ProductSalesDTO;


@org.springframework.web.bind.annotation.RestController
public class ClinicController {
    

    private final ClinicService clinicService;
    private final ProductSalesService productSalesService;

    public ClinicController(ClinicService clinicService, ProductSalesService productSalesService) {
        this.clinicService = clinicService;
        this.productSalesService = productSalesService;
    }

    @org.springframework.web.bind.annotation.GetMapping("/list")
    public ResponseEntity<java.util.List<OrdersDTO>> list() {
        java.util.List<OrdersDTO> orders = clinicService.list();
        return ResponseEntity.ok(orders);
    }

    @org.springframework.web.bind.annotation.GetMapping("/listnplus1")
    public ResponseEntity<java.util.List<OrdersDTO>> listNplus1() {
        java.util.List<OrdersDTO> orders = clinicService.listNplus1();
        return ResponseEntity.ok(orders);
    }

    @org.springframework.web.bind.annotation.GetMapping("/users/{userId}/orders")
    public ResponseEntity<java.util.List<OrdersDTO>> latestOrdersByUserId(
        @org.springframework.web.bind.annotation.PathVariable int userId) {
        return ResponseEntity.ok(clinicService.latestOrdersByUserId(userId));
    }

    @org.springframework.web.bind.annotation.GetMapping("/sales/{categoryId}")
    public ResponseEntity<java.util.List<ProductSalesDTO>> sales(
        @org.springframework.web.bind.annotation.PathVariable int categoryId) {
        java.util.List<ProductSalesDTO> productSales = 
        clinicService.getProductSalesByCategoryId(categoryId);
        
        return ResponseEntity.ok(productSales);
    }

    @org.springframework.web.bind.annotation.GetMapping("/reports/monthly-by-category")
    public ResponseEntity<java.util.List<MonthlyCategoryReportDTO>> monthlyByCategory() {
        return ResponseEntity.ok(clinicService.monthlyCategoryReport());
    }

    @org.springframework.web.bind.annotation.GetMapping("/list/{categoryId}")
    public ResponseEntity<java.util.List<OrdersDTO>> listByCategoryId(
        @org.springframework.web.bind.annotation.PathVariable int categoryId) {
        java.util.List<OrdersDTO> orders = clinicService.listByCategoryId(categoryId);
        return ResponseEntity.ok(orders);
    }



}
