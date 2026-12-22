package com.webox.order;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {
    List<OrderItem> findByOrderId(Long orderId);

    /** Dish names ordered by this user in the last N days (AI recommendation input, PRD 5.2). */
    @Query("SELECT DISTINCT i.dishName FROM OrderItem i JOIN i.order o " +
           "WHERE o.userId = :uid AND o.serveDate >= :from AND o.status <> 'Cancelled'")
    List<String> recentDishNames(@Param("uid") Long uid, @Param("from") LocalDate from);
}
