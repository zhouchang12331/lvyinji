package com.lvyinji.catalog.controller;

import java.util.List;

import com.lvyinji.catalog.dto.CategoryResponse;
import com.lvyinji.catalog.dto.TeamResponse;
import com.lvyinji.catalog.entity.TeamType;
import com.lvyinji.catalog.service.CatalogService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/catalog")
public class CatalogController {
    private final CatalogService catalogService;

    public CatalogController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping("/categories")
    public List<CategoryResponse> listCategories() {
        return catalogService.listCategories();
    }

    @GetMapping("/teams")
    public List<TeamResponse> listTeams(@RequestParam(name = "type", required = false) TeamType type) {
        return catalogService.listTeams(type);
    }
}

