package com.lvyinji.admin;

import java.util.List;
import java.util.Map;

import com.lvyinji.account.service.AccountService;
import com.lvyinji.catalog.service.CatalogCache;
import com.lvyinji.store.Input;
import com.lvyinji.store.StoreData;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminService {
    public record Category(String name, int sortOrder) {}
    public record Team(String name, String type) {}
    public record AccountInput(String username, String password, String role) {}
    public record AccountUpdate(String role, boolean enabled) {}
    public record Permissions(List<String> codes) {}

    private final StoreData data;
    private final PasswordEncoder encoder;
    private final AccountService accounts;
    private final CatalogCache cache;

    public AdminService(StoreData data, PasswordEncoder encoder, AccountService accounts, CatalogCache cache) {
        this.data = data;
        this.encoder = encoder;
        this.accounts = accounts;
        this.cache = cache;
    }

    @Transactional
    public void category(Long id, Category form) {
        String name = Input.required(form.name(), 60, "分类名称");
        if (form.sortOrder() < 0) {
            throw Input.bad("排序值不能为负数");
        }
        if (id == null) {
            data.update("INSERT INTO PRODUCT_CATEGORY (CATEGORY_NAME,SORT_ORDER) VALUES (?,?)", name, form.sortOrder());
        } else {
            data.update("UPDATE PRODUCT_CATEGORY SET CATEGORY_NAME=?,SORT_ORDER=? WHERE ID=?", name, form.sortOrder(), id);
            evictProductDetails(data.rows("SELECT ID FROM PRODUCT WHERE CATEGORY_ID=?", id));
        }
        cache.evictAfterCommit(CatalogCache.CATEGORIES, CatalogCache.HOME);
    }

    @Transactional
    public void removeCategory(long id) {
        if (data.count("SELECT COUNT(*) FROM PRODUCT WHERE CATEGORY_ID=?", id) > 0) {
            throw Input.conflict("分类下还有商品资料");
        }
        data.update("DELETE FROM PRODUCT_CATEGORY WHERE ID=?", id);
        cache.evictAfterCommit(CatalogCache.CATEGORIES);
    }

    @Transactional
    public void team(Long id, Team form) {
        String name = Input.required(form.name(), 60, "球队名称");
        if (form.type() == null || !List.of("CLUB", "NATIONAL").contains(form.type())) {
            throw Input.bad("球队类型无效");
        }
        if (id == null) {
            data.update("INSERT INTO FOOTBALL_TEAM (TEAM_NAME,TEAM_TYPE) VALUES (?,?)", name, form.type());
        } else {
            data.update("UPDATE FOOTBALL_TEAM SET TEAM_NAME=?,TEAM_TYPE=? WHERE ID=?", name, form.type(), id);
            evictProductDetails(data.rows("SELECT ID FROM PRODUCT WHERE TEAM_ID=?", id));
        }
        cache.evictAfterCommit(CatalogCache.TEAMS, CatalogCache.HOME);
    }

    @Transactional
    public void removeTeam(long id) {
        if (data.count("SELECT COUNT(*) FROM PRODUCT WHERE TEAM_ID=?", id) > 0) {
            throw Input.conflict("该球队还有关联商品");
        }
        data.update("DELETE FROM FOOTBALL_TEAM WHERE ID=?", id);
        cache.evictAfterCommit(CatalogCache.TEAMS);
    }

    private void evictProductDetails(List<Map<String, Object>> products) {
        String[] keys = products.stream()
                .map(product -> CatalogCache.product(StoreData.number(product, "id")))
                .toArray(String[]::new);
        if (keys.length > 0) cache.evictAfterCommit(keys);
    }

    public Map<String, Object> users(String keyword, boolean customers, int page, int size) {
        String where = " FROM SYS_USER U JOIN SYS_ROLE R ON R.ID=U.ROLE_ID WHERE "
                + (customers ? "R.ROLE_CODE='CUSTOMER'" : "1=1");
        String pattern = "%" + (keyword == null ? "" : Input.optional(keyword, 60, "关键词")) + "%";
        if (keyword == null || keyword.isBlank()) {
            pattern = "%";
        }
        where += " AND (U.USERNAME LIKE ? OR U.NICKNAME LIKE ? OR U.MOBILE LIKE ?)";
        long total = data.count("SELECT COUNT(*)" + where, pattern, pattern, pattern);
        return Map.of("total", total, "items", data.rows("""
                SELECT U.ID,U.USERNAME,U.NICKNAME,U.MOBILE,U.ENABLED,U.CREATED_AT,R.ROLE_CODE
                """ + where + " ORDER BY U.ID DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                pattern, pattern, pattern, Input.offset(page, size), size));
    }

    @Transactional
    public void createAccount(AccountInput input) {
        String username = accounts.requireUsername(input.username());
        String password = accounts.requirePassword(input.password());
        if (password.codePointCount(0, password.length()) < 8) {
            throw Input.bad("密码至少需要 8 个字符");
        }
        if (input.role() == null || !List.of("ADMIN", "SUPER_ADMIN").contains(input.role())) {
            throw Input.bad("请选择管理员角色");
        }
        addUser(username, encoder.encode(password), input.role());
    }

    public void addUser(String username, String hash, String role) {
        long roleId = StoreData.number(data.require("SELECT ID FROM SYS_ROLE WHERE ROLE_CODE=?", "角色未初始化", role), "id");
        data.update("INSERT INTO SYS_USER (USERNAME,PASSWORD_HASH,ROLE_ID) VALUES (?,?,?)", username, hash, roleId);
    }

    @Transactional
    public void updateAccount(String caller, long id, AccountUpdate form) {
        var superRole = data.require("SELECT ID FROM SYS_ROLE WHERE ROLE_CODE='SUPER_ADMIN' FOR UPDATE", "角色未初始化");
        var role = data.require("SELECT ID FROM SYS_ROLE WHERE ROLE_CODE=?", "角色不存在", form.role());
        var old = data.require("""
                SELECT U.USERNAME,U.ENABLED,R.ROLE_CODE FROM SYS_USER U JOIN SYS_ROLE R ON R.ID=U.ROLE_ID WHERE U.ID=?
                """, "账号不存在", id);
        if (caller.equals(old.get("username")) && (!form.enabled() || !"SUPER_ADMIN".equals(form.role()))) {
            throw Input.conflict("当前超级管理员不可停用本人或降低本人权限");
        }
        if ("SUPER_ADMIN".equals(old.get("roleCode")) && (!form.enabled() || !"SUPER_ADMIN".equals(form.role()))
                && data.count("SELECT COUNT(*) FROM SYS_USER WHERE ENABLED=1 AND ROLE_ID=? AND ID<>?",
                superRole.get("id"), id) == 0) {
            throw Input.conflict("至少保留一名启用的超级管理员");
        }
        int flag = form.enabled() ? 1 : 0;
        if (!form.role().equals(old.get("roleCode")) || StoreData.number(old, "enabled") != flag) {
            data.update("UPDATE SYS_USER SET ROLE_ID=?,ENABLED=?,AUTH_VERSION=AUTH_VERSION+1 WHERE ID=?",
                    role.get("id"), flag, id);
        }
    }

    public Map<String, Object> roles() {
        return Map.of("roles", data.rows("SELECT ID,ROLE_CODE,ROLE_NAME FROM SYS_ROLE ORDER BY ID"),
                "permissions", data.rows("SELECT PERMISSION_CODE,PERMISSION_NAME FROM SYS_PERMISSION ORDER BY ID"),
                "grants", data.rows("""
                        SELECT RP.ROLE_ID,P.PERMISSION_CODE FROM SYS_ROLE_PERMISSION RP
                        JOIN SYS_PERMISSION P ON P.ID=RP.PERMISSION_ID ORDER BY RP.ROLE_ID,P.PERMISSION_CODE
                        """));
    }

    @Transactional
    public void savePermissions(long roleId, Permissions permissions) {
        var role = data.require("SELECT ROLE_CODE FROM SYS_ROLE WHERE ID=? FOR UPDATE", "角色不存在", roleId);
        if ("SUPER_ADMIN".equals(role.get("roleCode"))) {
            throw Input.conflict("超级管理员须保留全部权限");
        }
        if (permissions.codes() == null) {
            throw Input.bad("请选择权限");
        }
        data.update("DELETE FROM SYS_ROLE_PERMISSION WHERE ROLE_ID=?", roleId);
        for (String code : permissions.codes().stream().distinct().toList()) {
            if (("CUSTOMER".equals(role.get("roleCode")) && !List.of("PROFILE_SELF", "CHECKOUT_SELF", "CATALOG_READ").contains(code))
                    || data.update("""
                    INSERT INTO SYS_ROLE_PERMISSION (ROLE_ID,PERMISSION_ID)
                    SELECT ?,ID FROM SYS_PERMISSION WHERE PERMISSION_CODE=?
                    """, roleId, code) != 1) {
                throw Input.bad("角色权限设置无效");
            }
        }
        accounts.evictRolePermissionsAfterCommit((String) role.get("roleCode"));
    }
}
