package com.webox.cart;

import com.webox.cart.CartDtos.AddReq;
import com.webox.cart.CartDtos.CartView;
import com.webox.cart.CartDtos.UpdateQtyReq;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * The add endpoint returns either the refreshed cart or an AllergenConfirm
 * payload ({requireConfirm:true, allergens:[...]}) that the client turns into
 * the "Add anyway?" dialog (PRD 4.1).
 */
@RestController
@RequestMapping("/api/cart")
@RequiredArgsConstructor
public class CartController {

    private final CartService cartService;

    @GetMapping
    public CartView view() {
        return cartService.view(AuthControllerHolder.currentUserId());
    }

    @PostMapping("/items")
    public ResponseEntity<Object> add(@Valid @RequestBody AddReq req) {
        Object result = cartService.add(req);
        boolean confirm = result instanceof CartDtos.AllergenConfirm;
        return ResponseEntity.status(confirm ? 200 : 201).body(result);
    }

    @PatchMapping("/items/{id}")
    public CartView update(@PathVariable Long id, @Valid @RequestBody UpdateQtyReq req) {
        return cartService.updateQuantity(id, req.quantity());
    }

    @DeleteMapping("/items/{id}")
    public CartView remove(@PathVariable Long id) {
        return cartService.remove(id);
    }

    @DeleteMapping
    public CartView clear() {
        return cartService.clear();
    }

    /** Tiny helper so controllers share the same current-user lookup. */
    static final class AuthControllerHolder {
        static Long currentUserId() { return com.webox.auth.AuthController.currentUserId(); }
    }
}
