package com.lvyinji.catalog.service;

import java.util.List;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lvyinji.catalog.dto.CategoryResponse;
import com.lvyinji.catalog.dto.TeamResponse;
import com.lvyinji.catalog.entity.FootballTeam;
import com.lvyinji.catalog.entity.ProductCategory;
import com.lvyinji.catalog.entity.TeamType;
import com.lvyinji.catalog.mapper.FootballTeamMapper;
import com.lvyinji.catalog.mapper.ProductCategoryMapper;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;

@Service
public class CatalogService {
    private final ProductCategoryMapper categoryMapper;
    private final FootballTeamMapper teamMapper;
    private final CatalogCache cache;

    public CatalogService(ProductCategoryMapper categoryMapper, FootballTeamMapper teamMapper, CatalogCache cache) {
        this.categoryMapper = categoryMapper;
        this.teamMapper = teamMapper;
        this.cache = cache;
    }

    public List<CategoryResponse> listCategories() {
        return cache.get(CatalogCache.CATEGORIES, new TypeReference<>() {}, this::loadCategories);
    }

    private List<CategoryResponse> loadCategories() {
        var query = Wrappers.<ProductCategory>lambdaQuery()
                .orderByAsc(ProductCategory::getSortOrder, ProductCategory::getId);
        return categoryMapper.selectList(query).stream()
                .map(category -> new CategoryResponse(
                        category.getId(), category.getCategoryName(), category.getSortOrder()))
                .toList();
    }

    public List<TeamResponse> listTeams(TeamType type) {
        if (type == null) return cache.get(CatalogCache.TEAMS, new TypeReference<>() {}, () -> loadTeams(null));
        return loadTeams(type);
    }

    private List<TeamResponse> loadTeams(TeamType type) {
        var query = Wrappers.<FootballTeam>lambdaQuery()
                .eq(type != null, FootballTeam::getTeamType, type)
                .orderByAsc(FootballTeam::getTeamType, FootballTeam::getTeamName, FootballTeam::getId);
        return teamMapper.selectList(query).stream()
                .map(team -> new TeamResponse(team.getId(), team.getTeamName(), team.getTeamType()))
                .toList();
    }
}

