package com.webox.cart;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CartRepository extends JpaRepository<CartItem, Long> {
    List<CartItem> findByUserIdOrderByCreatedAtAsc(Long userId);
    Optional<CartItem> findByUserIdAndDishIdAndOptionsJson(Long userId, Long dishId, String optionsJson);
    void deleteByUserId(Long userId);
}
