package com.webox.menu;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface DishRepository extends JpaRepository<Dish, Long> {

    /**
     * JPQL with bound parameters - no string concatenation, immune to SQL injection (PRD 3.2 / A.2).
     */
    @Query("""
        SELECT d FROM Dish d
        WHERE d.active = true
          AND (:q IS NULL OR LOWER(d.name) LIKE LOWER(CONCAT('%', :q, '%')) OR LOWER(d.description) LIKE LOWER(CONCAT('%', :q, '%')))
          AND (:categories IS NULL OR d.category IN :categories)
        """)
    Page<Dish> searchActive(@Param("q") String q,
                            @Param("categories") List<String> categories,
                            Pageable pageable);

    Page<Dish> findAllByOrderByIdDesc(Pageable pageable);

    long countByActiveTrue();

    List<Dish> findByActiveTrue();
}
