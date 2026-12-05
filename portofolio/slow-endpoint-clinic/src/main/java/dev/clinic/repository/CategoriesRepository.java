package dev.clinic.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

import dev.clinic.domain.Categories;

@Repository
public interface CategoriesRepository extends JpaRepository<Categories, Integer> {

    // id kategori itu sendiri + semua turunannya, berapa pun levelnya
    @Query(value = """
            WITH RECURSIVE subtree AS (
                SELECT id FROM categories WHERE id = :categoryId
                UNION ALL
                SELECT c.id FROM categories c JOIN subtree s ON c.parent_id = s.id
            )
            SELECT id FROM subtree
            """, nativeQuery = true)
    List<Integer> findSubtreeIds(@Param("categoryId") int categoryId);

}