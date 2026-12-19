package com.lvyinji.customer;

import java.util.List;
import java.util.Map;

import com.lvyinji.store.StoreData;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;



import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/customer")
public class CustomerController {
    public record CartAdd(long skuId, int quantity) {}
    public record CartUpdate(int quantity) {}

    private final CustomerService customers;
    private final StoreData data;

    public CustomerController(CustomerService customers, StoreData data) {
        this.customers = customers;
        this.data = data;
    }

    @GetMapping("/profile")
    public Map<String, Object> profile(Authentication auth) {
        data.requirePermission(auth.getName(), "PROFILE_SELF");
        return customers.profile(data.userId(auth.getName()));
    }

    @PutMapping("/profile")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void saveProfile(Authentication auth, @RequestBody CustomerService.Profile form) {
        data.requirePermission(auth.getName(), "PROFILE_SELF");
        customers.saveProfile(data.userId(auth.getName()), form);
    }


    @GetMapping("/addresses")
    public List<Map<String, Object>> addresses(Authentication auth) {
        return customers.addresses(user(auth));
    }

    @PostMapping("/addresses")
    @ResponseStatus(HttpStatus.CREATED)
    public void createAddress(Authentication auth, @RequestBody CustomerService.Address form) {
        customers.saveAddress(user(auth), null, form);
    }

    @PutMapping("/addresses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void saveAddress(Authentication auth, @PathVariable long id, @RequestBody CustomerService.Address form) {
        customers.saveAddress(user(auth), id, form);
    }

    @DeleteMapping("/addresses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeAddress(Authentication auth, @PathVariable long id) {
        customers.removeAddress(user(auth), id);
    }

    @GetMapping("/cart")
    public List<Map<String, Object>> cart(Authentication auth) {
        return customers.cart(user(auth));
    }

    @PostMapping("/cart")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void addCart(Authentication auth, @RequestBody CartAdd form) {
        customers.addCart(user(auth), form.skuId(), form.quantity());
    }

    @PatchMapping("/cart/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeCart(Authentication auth, @PathVariable long id, @RequestBody CartUpdate form) {
        customers.changeCart(user(auth), id, form.quantity());
    }

    @DeleteMapping("/cart/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeCart(Authentication auth, @PathVariable long id) {
        customers.removeCart(user(auth), id);
    }

    private long user(Authentication auth) {
        data.requirePermission(auth.getName(), "CHECKOUT_SELF");
        return data.userId(auth.getName());
    }
}
