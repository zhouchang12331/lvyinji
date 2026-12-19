package com.lvyinji.catalog.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.lvyinji.store.Input;
import com.lvyinji.store.StoreData;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.type.TypeReference;

@Service
public class ProductService {
    private static final TypeReference<Map<String, Object>> PRODUCT_JSON = new TypeReference<>() {};
    private static final String PRODUCT_VIEW = """
            SELECT P.ID,P.PRODUCT_NO,P.PRODUCT_NAME,P.CATEGORY_ID,C.CATEGORY_NAME,
                   P.TEAM_ID,T.TEAM_NAME,T.TEAM_TYPE,P.MAIN_IMAGE_URL,P.SALE_STATUS,
                   (SELECT MIN(S.UNIT_PRICE) FROM PRODUCT_SKU S WHERE S.PRODUCT_ID=P.ID AND S.ENABLED=1) START_PRICE
            FROM PRODUCT P JOIN PRODUCT_CATEGORY C ON C.ID=P.CATEGORY_ID
            LEFT JOIN FOOTBALL_TEAM T ON T.ID=P.TEAM_ID
            """;

    public record ProductInput(String number, String name, long categoryId, Long teamId, String description,
                               String imageUrl, String status, List<String> images) {
    }

    public record SkuInput(String name, BigDecimal price, Integer initialStock, Boolean enabled) {
    }

    private final StoreData data;
    private final CatalogCache cache;

    public ProductService(StoreData data, CatalogCache cache) {
        this.data = data;
        this.cache = cache;
    }

    public Map<String, Object> home() {
        return cache.get(CatalogCache.HOME, PRODUCT_JSON,
                () -> list(false, null, null, null, null, null, null, null, 1, 12));
    }

    public Map<String, Object> list(boolean admin, String keyword, Long categoryId, Long teamId, String teamType,
                                    BigDecimal min, BigDecimal max, String sort, int page, int size) {
        var where = new StringBuilder(" WHERE P.IS_DELETED=0");
        var args = new ArrayList<>();
        if (!admin) {
            where.append(" AND P.SALE_STATUS='ON_SALE'");
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(P.PRODUCT_NAME) LIKE LOWER(?) OR LOWER(P.PRODUCT_NO) LIKE LOWER(?))");
            String pattern = "%" + Input.required(keyword, 120, "关键词") + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (categoryId != null) {
            where.append(" AND P.CATEGORY_ID=?");
            args.add(categoryId);
        }
        if (teamId != null) {
            where.append(" AND P.TEAM_ID=?");
            args.add(teamId);
        }
        if (teamType != null && !teamType.isBlank()) {
            if (!List.of("CLUB", "NATIONAL").contains(teamType)) {
                throw Input.bad("球队类型无效");
            }
            where.append(" AND T.TEAM_TYPE=?");
            args.add(teamType);
        }
        if (min != null || max != null) {
            if (min != null && min.signum() < 0 || max != null && max.signum() < 0
                    || min != null && max != null && min.compareTo(max) > 0) {
                throw Input.bad("价格区间无效");
            }
            where.append(" AND EXISTS (SELECT 1 FROM PRODUCT_SKU S WHERE S.PRODUCT_ID=P.ID AND S.ENABLED=1");
            if (min != null) {
                where.append(" AND S.UNIT_PRICE>=?");
                args.add(min);
            }
            if (max != null) {
                where.append(" AND S.UNIT_PRICE<=?");
                args.add(max);
            }
            where.append(")");
        }
        String order = switch (sort == null ? "newest" : sort) {
            case "priceAsc" -> " ORDER BY START_PRICE ASC,P.ID DESC";
            case "priceDesc" -> " ORDER BY START_PRICE DESC,P.ID DESC";
            case "newest" -> " ORDER BY P.ID DESC";
            default -> throw Input.bad("排序方式无效");
        };
        long total = data.count("SELECT COUNT(*) FROM PRODUCT P LEFT JOIN FOOTBALL_TEAM T ON T.ID=P.TEAM_ID"
                + where, args.toArray());
        args.add(Input.offset(page, size));
        args.add(size);
        return Map.of("items", data.rows(PRODUCT_VIEW + where + order + " OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                args.toArray()), "total", total);
    }

    public Map<String, Object> detail(long id, boolean admin) {
        var item = admin ? loadDetail(id, true) : id > 0
                ? cache.get(CatalogCache.product(id), PRODUCT_JSON, () -> loadDetail(id, false)) : null;
        if (item == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "商品不存在或已下架");
        // Redis 只保存展示数据。规格价格、库存和是否可售都以当前数据库记录为准。
        var skus = data.rows("""
                SELECT S.ID,S.SKU_NAME,S.UNIT_PRICE,S.STOCK_QTY,S.ENABLED
                FROM PRODUCT_SKU S JOIN PRODUCT P ON P.ID=S.PRODUCT_ID WHERE P.ID=?
                """ + (admin ? "" : " AND P.IS_DELETED=0 AND P.SALE_STATUS='ON_SALE' AND S.ENABLED=1")
                + " ORDER BY S.ID", id);
        if (!admin && skus.isEmpty()) {
            data.require("SELECT ID FROM PRODUCT WHERE ID=? AND IS_DELETED=0 AND SALE_STATUS='ON_SALE'",
                    "商品不存在或已下架", id);
        }
        item.put("skus", skus);
        return item;
    }

    private Map<String, Object> loadDetail(long id, boolean admin) {
        var item = data.one(PRODUCT_VIEW + " WHERE P.ID=? AND P.IS_DELETED=0"
                + (admin ? "" : " AND P.SALE_STATUS='ON_SALE'"), id);
        if (item == null) return null;
        var description = data.one("SELECT DESCRIPTION FROM PRODUCT WHERE ID=?", id);
        item.put("description", description == null ? null : description.get("description"));
        item.put("images", data.rows("SELECT IMAGE_URL FROM PRODUCT_IMAGE WHERE PRODUCT_ID=? ORDER BY SORT_ORDER,ID", id));
        return item;
    }

    @Transactional
    public long save(Long id, ProductInput form) {
        String number = Input.required(form.number(), 40, "商品编号");
        String name = Input.required(form.name(), 120, "商品名称");
        String image = Input.image(form.imageUrl());
        String status = form.status() == null ? "OFF_SALE" : form.status();
        if (!List.of("ON_SALE", "OFF_SALE").contains(status)) {
            throw Input.bad("销售状态无效");
        }
        data.require("SELECT ID FROM PRODUCT_CATEGORY WHERE ID=?", "分类不存在", form.categoryId());
        if (form.teamId() != null) {
            data.require("SELECT ID FROM FOOTBALL_TEAM WHERE ID=?", "球队不存在", form.teamId());
        }
        var duplicate = data.one("SELECT ID FROM PRODUCT WHERE PRODUCT_NO=?", number);
        if (duplicate != null && (id == null || StoreData.number(duplicate, "id") != id)) {
            throw Input.conflict("商品编号已存在");
        }
        if (id == null) {
            if ("ON_SALE".equals(status)) {
                throw Input.bad("请先创建商品和规格，再上架");
            }
            data.update("""
                    INSERT INTO PRODUCT (PRODUCT_NO,CATEGORY_ID,TEAM_ID,PRODUCT_NAME,DESCRIPTION,MAIN_IMAGE_URL,SALE_STATUS)
                    VALUES (?,?,?,?,?,?,?)
                    """, number, form.categoryId(), form.teamId(), name, form.description(), image, status);
            id = data.count("SELECT ID FROM PRODUCT WHERE PRODUCT_NO=?", number);
        } else {
            lockProduct(id);
            if ("ON_SALE".equals(status) && data.count(
                    "SELECT COUNT(*) FROM PRODUCT_SKU WHERE PRODUCT_ID=? AND ENABLED=1", id) == 0) {
                throw Input.conflict("至少保留一个启用规格才能上架");
            }
            data.update("""
                    UPDATE PRODUCT SET PRODUCT_NO=?,CATEGORY_ID=?,TEAM_ID=?,PRODUCT_NAME=?,DESCRIPTION=?,
                    MAIN_IMAGE_URL=?,SALE_STATUS=? WHERE ID=?
                    """, number, form.categoryId(), form.teamId(), name, form.description(), image, status, id);
        }
        if (form.images() != null) {
            if (form.images().size() > 10) {
                throw Input.bad("最多设置十张详情图");
            }
            data.update("DELETE FROM PRODUCT_IMAGE WHERE PRODUCT_ID=?", id);
            int position = 0;
            for (String url : form.images()) {
                data.update("INSERT INTO PRODUCT_IMAGE (PRODUCT_ID,IMAGE_URL,SORT_ORDER) VALUES (?,?,?)",
                        id, Input.image(url), ++position);
            }
        }
        cache.evictProductAfterCommit(id);
        return id;
    }

    @Transactional
    public void remove(long id) {
        lockProduct(id);
        if (data.count("""
                SELECT COUNT(*) FROM ORDER_ITEM I JOIN PRODUCT_SKU S ON S.ID=I.SKU_ID
                JOIN SALES_ORDER O ON O.ID=I.ORDER_ID
                WHERE S.PRODUCT_ID=? AND O.ORDER_STATUS NOT IN ('COMPLETED','CANCELLED')
                """, id) > 0) {
            throw Input.conflict("当前商品还有未完成订单");
        }
        data.update("UPDATE PRODUCT SET IS_DELETED=1,SALE_STATUS='OFF_SALE' WHERE ID=?", id);
        cache.evictProductAfterCommit(id);
    }

    @Transactional
    public void saveSku(long productId, Long skuId, SkuInput input) {
        var product = lockProduct(productId);
        String name = Input.required(input.name(), 100, "规格名称");
        BigDecimal price = input.price();
        if (price == null || price.signum() < 0 || price.stripTrailingZeros().scale() > 2
                || price.compareTo(new BigDecimal("9999999999.99")) > 0) {
            throw Input.bad("请输入有效单价，最多两位小数");
        }
        int enabled = Boolean.FALSE.equals(input.enabled()) ? 0 : 1;
        var duplicate = data.one("SELECT ID FROM PRODUCT_SKU WHERE PRODUCT_ID=? AND SKU_NAME=?", productId, name);
        if (duplicate != null && (skuId == null || StoreData.number(duplicate, "id") != skuId)) {
            throw Input.conflict("该商品已存在同名规格");
        }
        if (skuId == null) {
            int stock = input.initialStock() == null ? 999 : input.initialStock();
            if (stock < 0) {
                throw Input.bad("库存不能为负数");
            }
            data.update("INSERT INTO PRODUCT_SKU (PRODUCT_ID,SKU_NAME,UNIT_PRICE,STOCK_QTY,ENABLED) VALUES (?,?,?,?,?)",
                    productId, name, price, stock, enabled);
        } else {
            if (enabled == 0 && "ON_SALE".equals(product.get("saleStatus")) && data.count(
                    "SELECT COUNT(*) FROM PRODUCT_SKU WHERE PRODUCT_ID=? AND ID<>? AND ENABLED=1", productId, skuId) == 0) {
                throw Input.conflict("请先下架商品，或保留一个启用规格");
            }
            if (data.update("UPDATE PRODUCT_SKU SET SKU_NAME=?,UNIT_PRICE=?,ENABLED=? WHERE ID=? AND PRODUCT_ID=?",
                    name, price, enabled, skuId, productId) != 1) {
                throw Input.bad("规格不存在");
            }
        }
        cache.evictProductAfterCommit(productId);
    }

    @Transactional
    public void setStock(long skuId, int quantity, String reason, long operator) {
        if (quantity < 0) {
            throw Input.bad("库存不能为负数");
        }
        String note = Input.required(reason, 200, "调整原因");
        long product = StoreData.number(data.require("SELECT PRODUCT_ID FROM PRODUCT_SKU WHERE ID=?",
                "规格不存在", skuId), "productId");
        // 与下单保持先锁商品、再更新规格的顺序，库存流水由数据库触发器记录。
        lockProduct(product);
        data.update("""
                UPDATE PRODUCT_SKU SET STOCK_QTY=?,STOCK_SOURCE='ADMIN_ADJUST',STOCK_REASON=?,
                LAST_OPERATOR_ID=?,LAST_ORDER_ID=NULL WHERE ID=?
                """, quantity, note, operator, skuId);
    }

    private Map<String, Object> lockProduct(long id) {
        return data.require("SELECT ID,SALE_STATUS FROM PRODUCT WHERE ID=? AND IS_DELETED=0 FOR UPDATE", "商品不存在", id);
    }
}

