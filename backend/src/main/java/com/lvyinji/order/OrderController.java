package com.lvyinji.order;

import java.time.LocalDate;
import java.util.Map;

import com.lvyinji.store.StoreData;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
public class OrderController {
    public record Cancellation(String reason) {}

    private final OrderService orders;
    private final StoreData data;

    public OrderController(OrderService orders, StoreData data) {
        this.orders = orders;
        this.data = data;
    }

    @PostMapping("/api/customer/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> checkout(Authentication auth, @RequestBody OrderService.Checkout form) {
        return orders.checkout(customer(auth), form);
    }

    @GetMapping("/api/customer/orders")
    public Map<String, Object> myOrders(Authentication auth, @RequestParam(required=false) String status,
            @RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="10") int size) {
        return orders.list(customer(auth), null, null, status, null, null, null, page, size);
    }

    @GetMapping("/api/customer/orders/{id}")
    public Map<String, Object> mine(Authentication auth, @PathVariable long id) {
        return orders.detail(id, customer(auth));
    }

    @PostMapping("/api/customer/orders/{id}/payments")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void pay(Authentication auth, @PathVariable long id) {
        orders.pay(id, customer(auth));
    }

    @PostMapping("/api/customer/orders/{id}/cancellations")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(Authentication auth, @PathVariable long id, @RequestBody Cancellation form) {
        orders.requestCancel(id, customer(auth), form.reason());
    }

    @PostMapping("/api/customer/orders/{id}/receipt")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void complete(Authentication auth, @PathVariable long id) {
        orders.complete(id, customer(auth));
    }

    @GetMapping("/api/admin/orders")
    public Map<String, Object> orders(Authentication auth, @RequestParam(required=false) String number,
            @RequestParam(required=false) String buyer, @RequestParam(required=false) String status,
            @RequestParam(required=false) String payment, @RequestParam(required=false) LocalDate from,
            @RequestParam(required=false) LocalDate to, @RequestParam(defaultValue="1") int page,
            @RequestParam(defaultValue="10") int size) {
        admin(auth);
        return orders.list(null, number, buyer, status, payment, from, to, page, size);
    }

    @GetMapping("/api/admin/orders/{id}")
    public Map<String, Object> detail(Authentication auth, @PathVariable long id) {
        admin(auth);
        return orders.detail(id, null);
    }

    @PostMapping("/api/admin/orders/{id}/shipment")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void ship(Authentication auth, @PathVariable long id, @RequestBody OrderService.Shipment form) {
        admin(auth);
        orders.ship(id, form);
    }

    @PutMapping("/api/admin/orders/{id}/cancellations/{requestId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void review(Authentication auth, @PathVariable long id, @PathVariable long requestId,
            @RequestBody OrderService.Review form) {
        admin(auth);
        orders.review(id, requestId, data.userId(auth.getName()), form);
    }

    private long customer(Authentication auth) {
        data.requirePermission(auth.getName(), "CHECKOUT_SELF");
        return data.userId(auth.getName());
    }

    private void admin(Authentication auth) {
        data.requirePermission(auth.getName(), "ORDER_MANAGE");
    }
}

