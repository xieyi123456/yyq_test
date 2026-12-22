package com.webox.order;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {

    List<Order> findByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<Order> findByIdempotencyKey(String key);

    Optional<Order> findByUserIdAndServeDateAndMealAndStatusIn(Long userId, LocalDate date, String meal, List<String> statuses);

    Optional<Order> findByIdAndUserId(Long id, Long userId);

    @Query("SELECT DISTINCT o.deliveryAddress FROM Order o WHERE o.userId = :uid")
    List<String> findDistinctAddresses(@Param("uid") Long uid);

    // ---- dashboard aggregations (Console, PRD 5.3) ----
    // Written as plain JPQL; parameters are always bound (no injection surface).

    @Query("SELECT COUNT(o) FROM Order o WHERE o.serveDate = :d AND o.status <> 'Cancelled'")
    long countByServeDate(@Param("d") LocalDate d);

    @Query("SELECT COALESCE(SUM(o.totalPriceCents),0) FROM Order o WHERE o.serveDate = :d AND o.status <> 'Cancelled'")
    int revenueByServeDate(@Param("d") LocalDate d);

    @Query("SELECT o.status, COUNT(o) FROM Order o WHERE o.serveDate = :d GROUP BY o.status")
    List<Object[]> countByStatusByServeDate(@Param("d") LocalDate d);

    @Query("SELECT o.meal, COUNT(o) FROM Order o WHERE o.serveDate = :d AND o.status <> 'Cancelled' GROUP BY o.meal")
    List<Object[]> countByMealByServeDate(@Param("d") LocalDate d);

    @Query("""
        SELECT i.dishName, SUM(i.quantity) FROM OrderItem i JOIN i.order o
        WHERE o.status <> 'Cancelled' AND o.serveDate BETWEEN :from AND :to
        GROUP BY i.dishName ORDER BY SUM(i.quantity) DESC
        """)
    List<Object[]> topDishes(@Param("from") LocalDate from, @Param("to") LocalDate to,
                             org.springframework.data.domain.Pageable pageable);

    @Query("""
        SELECT o.serveDate, COUNT(o), COALESCE(SUM(o.totalPriceCents),0) FROM Order o
        WHERE o.serveDate BETWEEN :from AND :to AND o.status <> 'Cancelled'
        GROUP BY o.serveDate ORDER BY o.serveDate
        """)
    List<Object[]> dailyTrend(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
