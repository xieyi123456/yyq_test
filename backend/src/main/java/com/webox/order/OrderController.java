package com.webox.order;

import com.webox.auth.AuthController;
import com.webox.order.OrderDtos.ActiveRes;
import com.webox.order.OrderDtos.OrderView;
import com.webox.order.OrderDtos.PlaceReq;
import com.webox.order.OrderDtos.SlotRes;
import com.webox.order.OrderRules.Slot;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;
    private final com.webox.order.OrderRepository orders;

    /** Nearest still-orderable slot (drives the checkout default, PRD 4.2). */
    @GetMapping("/slot")
    public SlotRes slot() {
        Slot s = OrderRules.nextAvailableSlot(LocalDate.now(), LocalTime.now());
        return new SlotRes(s.date().toString(), s.meal(), "10:00", "15:00");
    }

    @GetMapping("/active")
    public ActiveRes active(@RequestParam String date, @RequestParam String meal) {
        ActiveRes res = orderService.active(AuthController.currentUserId(), LocalDate.parse(date), meal);
        return res == null ? new ActiveRes(null, null, null) : res;
    }

    @GetMapping("/addresses")
    public List<String> addresses() {
        return orders.findDistinctAddresses(AuthController.currentUserId());
    }

    @PostMapping
    public OrderView place(@Valid @RequestBody PlaceReq req) {
        return orderService.place(req);
    }

    @GetMapping
    public List<OrderView> list() {
        return orderService.list(AuthController.currentUserId());
    }

    @GetMapping("/{id}")
    public OrderView detail(@PathVariable Long id) {
        return orderService.detail(AuthController.currentUserId(), id);
    }

    @PostMapping("/{id}/cancel")
    public OrderView cancel(@PathVariable Long id) {
        return orderService.cancel(id);
    }
}
