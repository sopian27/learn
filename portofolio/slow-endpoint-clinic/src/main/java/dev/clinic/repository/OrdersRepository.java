package dev.clinic.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import dev.clinic.domain.Orders;
import dev.clinic.dto.OrdersDTO;
import dev.clinic.dto.ProductSalesDTO;

@Repository
public interface OrdersRepository extends JpaRepository<Orders, Integer> {

    @Query("SELECT new dev.clinic.dto.OrdersDTO(o.id, u.name, o.total, o.createdAt) FROM Orders o JOIN Users u ON o.userId = u.id order by o.createdAt DESC limit 100")
    List<OrdersDTO> list();

    @Query("SELECT o FROM Orders o order by o.createdAt DESC limit 100")
    List<Orders> findLatest100();

    @Query("SELECT new dev.clinic.dto.ProductSalesDTO(c.name, SUM(o.total)) FROM Orders o JOIN Categories c ON c.id = :categoryId WHERE o.categoryId IN :subtreeIds GROUP BY c.name")
    List<ProductSalesDTO> getProductSales(@Param("categoryId") int categoryId, @Param("subtreeIds") List<Integer> subtreeIds);


    @Query("SELECT new dev.clinic.dto.OrdersDTO(o.id, u.name, o.total, o.createdAt) FROM Orders o JOIN Users u ON o.userId = u.id WHERE o.categoryId IN :categoryIds")
    List<OrdersDTO> listByCategoryIds(@Param("categoryIds") List<Integer> categoryIds);

    @Query("SELECT new dev.clinic.dto.OrdersDTO(o.id, u.name, o.total, o.createdAt) FROM Orders o JOIN Users u ON o.userId = u.id WHERE o.userId = :userId ORDER BY o.createdAt DESC LIMIT 10")
    List<OrdersDTO> findLatestByUserId(@Param("userId") int userId);

}