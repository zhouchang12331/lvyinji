package com.lvyinji.admin;

import java.util.List;
import java.util.Map;

import com.lvyinji.catalog.service.ProductService;
import com.lvyinji.store.Input;
import com.lvyinji.store.StoreData;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    public record Stock(int quantity, String reason) {}

    private final ProductService products;
    private final AdminService admin;
    private final StoreData data;

    public AdminController(ProductService products, AdminService admin, StoreData data) {
        this.products = products;
        this.admin = admin;
        this.data = data;
    }

    @GetMapping("/products")
    public Map<String, Object> products(Authentication auth, @RequestParam(required=false) String keyword,
            @RequestParam(required=false) Long categoryId, @RequestParam(defaultValue="1") int page,
            @RequestParam(defaultValue="20") int size) {
        allow(auth, "CATALOG_MANAGE");
        return products.list(true, keyword, categoryId, null, null, null, null, null, page, size);
    }

    @GetMapping("/products/{id}")
    public Map<String, Object> product(Authentication auth, @PathVariable long id) {
        allow(auth, "CATALOG_MANAGE");
        return products.detail(id, true);
    }

    @PostMapping("/products")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> addProduct(Authentication auth, @RequestBody ProductService.ProductInput form) {
        allow(auth, "CATALOG_MANAGE");
        return Map.of("id", products.save(null, form));
    }

    @PutMapping("/products/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void saveProduct(Authentication auth, @PathVariable long id, @RequestBody ProductService.ProductInput form) {
        allow(auth, "CATALOG_MANAGE");
        products.save(id, form);
    }

    @DeleteMapping("/products/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeProduct(Authentication auth, @PathVariable long id) {
        allow(auth, "CATALOG_MANAGE");
        products.remove(id);
    }

    @PostMapping("/products/{id}/skus")
    @ResponseStatus(HttpStatus.CREATED)
    public void addSku(Authentication auth, @PathVariable long id, @RequestBody ProductService.SkuInput form) {
        allow(auth, "CATALOG_MANAGE");
        products.saveSku(id, null, form);
    }

    @PutMapping("/products/{id}/skus/{skuId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void saveSku(Authentication auth, @PathVariable long id, @PathVariable long skuId,
                        @RequestBody ProductService.SkuInput form) {
        allow(auth, "CATALOG_MANAGE");
        products.saveSku(id, skuId, form);
    }

    @PutMapping("/stock/{skuId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void stock(Authentication auth, @PathVariable long skuId, @RequestBody Stock form) {
        allow(auth, "STOCK_MANAGE");
        products.setStock(skuId, form.quantity(), form.reason(), data.userId(auth.getName()));
    }

    @GetMapping("/stock/{skuId}/logs")
    public List<Map<String, Object>> logs(Authentication auth, @PathVariable long skuId,
                                           @RequestParam(defaultValue="1") int page) {
        allow(auth, "STOCK_MANAGE");
        return data.rows("""
                SELECT L.ID,L.QTY_BEFORE,L.QTY_AFTER,L.QTY_DELTA,L.CHANGE_SOURCE,L.CHANGE_REASON,
                       L.CREATED_AT,U.USERNAME,O.ORDER_NO FROM STOCK_LOG L
                LEFT JOIN SYS_USER U ON U.ID=L.OPERATOR_ID LEFT JOIN SALES_ORDER O ON O.ID=L.ORDER_ID
                WHERE L.SKU_ID=? ORDER BY L.ID DESC OFFSET ? ROWS FETCH NEXT 30 ROWS ONLY
                """, skuId, Input.offset(page, 30));
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public void category(Authentication auth, @RequestBody AdminService.Category form) {
        allow(auth, "CATALOG_MANAGE");
        admin.category(null, form);
    }

    @PutMapping("/categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void category(Authentication auth, @PathVariable long id, @RequestBody AdminService.Category form) {
        allow(auth, "CATALOG_MANAGE");
        admin.category(id, form);
    }

    @DeleteMapping("/categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeCategory(Authentication auth, @PathVariable long id) {
        allow(auth, "CATALOG_MANAGE");
        admin.removeCategory(id);
    }

    @PostMapping("/teams")
    @ResponseStatus(HttpStatus.CREATED)
    public void team(Authentication auth, @RequestBody AdminService.Team form) {
        allow(auth, "CATALOG_MANAGE");
        admin.team(null, form);
    }

    @PutMapping("/teams/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void team(Authentication auth, @PathVariable long id, @RequestBody AdminService.Team form) {
        allow(auth, "CATALOG_MANAGE");
        admin.team(id, form);
    }

    @DeleteMapping("/teams/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeTeam(Authentication auth, @PathVariable long id) {
        allow(auth, "CATALOG_MANAGE");
        admin.removeTeam(id);
    }

    @GetMapping("/customers")
    public Map<String, Object> customers(Authentication auth, @RequestParam(required=false) String keyword,
            @RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="20") int size) {
        allow(auth, "CUSTOMER_READ");
        return admin.users(keyword, true, page, size);
    }

    @GetMapping("/accounts")
    public Map<String, Object> accounts(Authentication auth, @RequestParam(required=false) String keyword,
            @RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="20") int size) {
        allow(auth, "ACCOUNT_MANAGE");
        return admin.users(keyword, false, page, size);
    }

    @PostMapping("/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    public void account(Authentication auth, @RequestBody AdminService.AccountInput form) {
        allow(auth, "ACCOUNT_MANAGE");
        admin.createAccount(form);
    }

    @PutMapping("/accounts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void account(Authentication auth, @PathVariable long id, @RequestBody AdminService.AccountUpdate form) {
        allow(auth, "ACCOUNT_MANAGE");
        admin.updateAccount(auth.getName(), id, form);
    }

    @GetMapping("/roles")
    public Map<String, Object> roles(Authentication auth) {
        allow(auth, "ROLE_MANAGE");
        return admin.roles();
    }

    @PutMapping("/roles/{id}/permissions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void savePermissions(Authentication auth, @PathVariable long id, @RequestBody AdminService.Permissions form) {
        allow(auth, "ROLE_MANAGE");
        admin.savePermissions(id, form);
    }

    private void allow(Authentication auth, String permission) {
        data.requirePermission(auth.getName(), permission);
    }
}

