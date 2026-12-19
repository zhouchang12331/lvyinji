package com.lvyinji.catalog.controller;

import java.math.BigDecimal;
import java.util.Map;

import com.lvyinji.catalog.service.ProductService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ProductController {
    private final ProductService products;

    public ProductController(ProductService products) {
        this.products = products;
    }

    @GetMapping("/api/catalog/products")
    public Map<String, Object> list(@RequestParam(required=false) String keyword,
            @RequestParam(required=false) Long categoryId, @RequestParam(required=false) Long teamId,
            @RequestParam(required=false) String teamType, @RequestParam(required=false) BigDecimal min,
            @RequestParam(required=false) BigDecimal max, @RequestParam(required=false) String sort,
            @RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="12") int size) {
        if ((keyword == null || keyword.isBlank()) && categoryId == null && teamId == null
                && (teamType == null || teamType.isBlank()) && min == null && max == null
                && (sort == null || "newest".equals(sort)) && page == 1 && size == 12) {
            return products.home();
        }
        return products.list(false, keyword, categoryId, teamId, teamType, min, max, sort, page, size);
    }

    @GetMapping("/api/catalog/products/{id}")
    public Map<String, Object> detail(@PathVariable long id) {
        return products.detail(id, false);
    }
}

