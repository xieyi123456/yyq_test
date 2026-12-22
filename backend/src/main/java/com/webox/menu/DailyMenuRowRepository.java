package com.webox.menu;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface DailyMenuRowRepository extends JpaRepository<DailyMenuRow, Long> {

    List<DailyMenuRow> findByMenuDate(LocalDate date);

    Optional<DailyMenuRow> findByMenuDateAndDishId(LocalDate date, Long dishId);

    /**
     * Atomic conditional decrement - the core anti-oversell guard (PRD 5.1).
     * Single-row UPDATE executed inside the order transaction; a concurrent
     * order that loses the race simply matches 0 rows and is reported back.
     */
    @Modifying
    @Query("UPDATE DailyMenuRow r SET r.stock = r.stock - :qty " +
           "WHERE r.dishId = :dishId AND r.menuDate = :date AND r.stock >= :qty")
    int decrementStock(@Param("dishId") Long dishId, @Param("date") LocalDate date, @Param("qty") int qty);

    @Modifying
    @Query("UPDATE DailyMenuRow r SET r.stock = r.stock + :qty " +
           "WHERE r.dishId = :dishId AND r.menuDate = :date")
    int incrementStock(@Param("dishId") Long dishId, @Param("date") LocalDate date, @Param("qty") int qty);

    @Query("SELECT r FROM DailyMenuRow r WHERE r.menuDate = :date AND r.stock <= 3 ORDER BY r.stock ASC")
    List<DailyMenuRow> findLowStock(@Param("date") LocalDate date);
}
