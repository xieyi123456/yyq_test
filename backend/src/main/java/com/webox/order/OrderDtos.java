package com.webox.order;

import com.webox.menu.MenuDtos.Sel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public class OrderDtos {

    /** Checkout submits the current cart plus delivery details. */
    public record PlaceReq(@NotNull LocalDate serveDate,
                           @NotBlank @Size(max = 10) String meal,
                           @NotBlank @Size(max = 200, message = "Address must be at most 200 characters") String deliveryAddress,
                           @NotBlank @Size(max = 64) String idempotencyKey) {}

    public record InsufficientItem(Long dishId, String name, int requested, int remaining) {}

    public record OrderItemView(Long id, Long dishId, String dishName, List<Sel> options,
                                int unitPriceCents, int quantity, int lineTotalCents) {}

    public record OrderView(Long id, String orderNo, String status, LocalDate serveDate, String meal,
                            String deliveryAddress, int totalCents, String createdAt, List<OrderItemView> items) {}

    public record SlotRes(String date, String meal, String lunchCutoff, String dinnerCutoff) {}

    public record ActiveRes(Long orderId, String status, String orderNo) {}
}
