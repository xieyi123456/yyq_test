package com.webox.order;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Optional;

public interface ActiveOrderSlotRepository extends JpaRepository<ActiveOrderSlot, Long> {
    boolean existsByUserIdAndServeDateAndMeal(Long userId, LocalDate serveDate, String meal);
    Optional<ActiveOrderSlot> findByUserIdAndServeDateAndMeal(Long userId, LocalDate serveDate, String meal);
    void deleteByUserIdAndServeDateAndMeal(Long userId, LocalDate serveDate, String meal);
}
