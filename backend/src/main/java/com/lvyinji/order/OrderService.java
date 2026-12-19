package com.lvyinji.order;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import com.lvyinji.store.Input;
import com.lvyinji.store.StoreData;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {
    public record Checkout(long addressId, List<Long> cartIds, String checkoutKey,
                           BigDecimal expectedAmount, String remark) {}
    public record Shipment(String logisticsCompany, String trackingNo) {}
    public record Review(boolean approved, String note) {}

    private final StoreData data;

    public OrderService(StoreData data) {
        this.data = data;
    }

    @Transactional
    public Map<String, Object> checkout(long customer, Checkout form) {
        String key = Input.required(form.checkoutKey(), 64, "结算标识");
        // 先锁定顾客再检查结算标识。同一请求重试时返回原订单，避免重复扣库存。
        data.lockUser(customer);
        var existing = data.one("SELECT ID FROM SALES_ORDER WHERE CUSTOMER_ID=? AND CHECKOUT_KEY=?", customer, key);
        if (existing != null) {
            return detail(StoreData.number(existing, "id"), customer);
        }
        var cart = form.cartIds();
        if (cart == null || cart.isEmpty() || cart.size() > 50 || new HashSet<>(cart).size() != cart.size()
                || cart.stream().anyMatch(id -> id == null || id <= 0)) {
            throw Input.bad("请勾选 1 至 50 条购物车商品");
        }
        BigDecimal expected = form.expectedAmount();
        if (expected == null || expected.signum() < 0 || expected.stripTrailingZeros().scale() > 2
                || expected.compareTo(new BigDecimal("9999999999999999.99")) > 0) {
            throw Input.bad("结算金额无效");
        }
        String orderNo = "LY" + UUID.randomUUID().toString().replace("-", "").toUpperCase(java.util.Locale.ROOT);
        String ids = cart.stream().map(String::valueOf).collect(Collectors.joining(","));
        String remark = Input.optional(form.remark(), 200, "订单备注");
        try {
            // 由存储过程统一写订单、扣库存和清理购物车，失败时由当前事务一起回滚。
            data.update("CALL SP_SUBMIT_ORDER(?,?,?,?,?,?,?,?)", customer, form.addressId(),
                    orderNo, key, ids, cart.size(), expected.toPlainString(), remark);
        } catch (DataAccessException ex) {
            String reason = ex.getMostSpecificCause().getMessage();
            if (reason != null) {
                if (reason.contains("STOCK_SHORTAGE")) {
                    throw Input.conflict("规格库存不足，请调整购买数量");
                }
                if (reason.contains("PRICE_CHANGED")) {
                    throw Input.conflict("商品价格已变化，请确认最新价格后重新下单");
                }
                if (reason.contains("INVALID_ADDRESS")) {
                    throw Input.bad("请选择本人有效收货地址");
                }
                if (reason.contains("CART_CHANGED") || reason.contains("SKU_UNAVAILABLE")) {
                    throw Input.conflict("购物车商品已变化、下架或无法购买");
                }
            }
            throw ex;
        }
        long id = data.count("SELECT ID FROM SALES_ORDER WHERE ORDER_NO=?", orderNo);
        return detail(id, customer);
    }

    public Map<String, Object> list(Long customer, String number, String buyer, String status,
                                    String payment, LocalDate from, LocalDate to, int page, int size) {
        String source = " FROM SALES_ORDER O JOIN SYS_USER U ON U.ID=O.CUSTOMER_ID WHERE 1=1";
        var where = new StringBuilder(source);
        var args = new ArrayList<>();
        if (customer != null) {
            where.append(" AND O.CUSTOMER_ID=?");
            args.add(customer);
        }
        if (number != null && !number.isBlank()) {
            where.append(" AND O.ORDER_NO LIKE ?");
            args.add("%" + Input.required(number, 40, "订单号") + "%");
        }
        if (buyer != null && !buyer.isBlank()) {
            where.append(" AND (U.USERNAME LIKE ? OR U.NICKNAME LIKE ? OR U.MOBILE LIKE ?"
                    + " OR O.RECIPIENT_NAME LIKE ? OR O.RECIPIENT_MOBILE LIKE ?)");
            String pattern = "%" + Input.required(buyer, 64, "顾客检索词") + "%";
            for (int i = 0; i < 5; i++) {
                args.add(pattern);
            }
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND O.ORDER_STATUS=?");
            args.add(status);
        }
        if (payment != null && !payment.isBlank()) {
            where.append(" AND O.PAYMENT_STATUS=?");
            args.add(payment);
        }
        if (from != null) {
            where.append(" AND O.CREATED_AT>=?");
            args.add(from.atStartOfDay());
        }
        if (to != null) {
            if (from != null && to.isBefore(from)) {
                throw Input.bad("截止日期须晚于或等于起始日期");
            }
            where.append(" AND O.CREATED_AT<?");
            args.add(to.plusDays(1).atStartOfDay());
        }
        long total = data.count("SELECT COUNT(*)" + where, args.toArray());
        args.add(Input.offset(page, size));
        args.add(size);
        var orders = data.rows("""
                SELECT O.ID,O.ORDER_NO,O.ORDER_STATUS,O.PAYMENT_STATUS,O.TOTAL_AMOUNT,O.CREATED_AT,
                       O.PAYMENT_DEADLINE,U.USERNAME,
                       (SELECT COUNT(*) FROM CANCEL_REQUEST C WHERE C.ORDER_ID=O.ID AND C.REVIEW_STATUS='PENDING')
                       PENDING_REVIEW
                """ + where + " ORDER BY O.ID DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY", args.toArray());
        if (customer != null && !orders.isEmpty()) attachPreviews(orders);
        return Map.of("total", total, "items", orders);
    }

    private void attachPreviews(List<Map<String, Object>> orders) {
        // 仅批量查询当前顾客这一页的订单，保留下架商品的图片。
        var ids = orders.stream().map(order -> order.get("id")).toArray();
        String marks = orders.stream().map(order -> "?").collect(Collectors.joining(","));
        var grouped = data.rows("""
                SELECT I.ORDER_ID,S.PRODUCT_ID,I.PRODUCT_NAME_SNAPSHOT,P.MAIN_IMAGE_URL,I.QUANTITY
                FROM ORDER_ITEM I JOIN PRODUCT_SKU S ON S.ID=I.SKU_ID
                JOIN PRODUCT P ON P.ID=S.PRODUCT_ID
                WHERE I.ORDER_ID IN (%s) ORDER BY I.ORDER_ID,I.ID
                """.formatted(marks), ids).stream().collect(Collectors.groupingBy(item -> StoreData.number(item, "orderId")));
        for (var order : orders) {
            var items = grouped.getOrDefault(StoreData.number(order, "id"), List.of());
            var seen = new HashSet<Long>();
            var previews = new ArrayList<Map<String, Object>>();
            long quantity = 0;
            for (var item : items) {
                quantity += StoreData.number(item, "quantity");
                if (seen.add(StoreData.number(item, "productId")) && previews.size() < 3) {
                    previews.add(item);
                }
            }
            order.put("previews", previews);
            order.put("hasMoreProducts", seen.size() > previews.size());
            order.put("itemCount", quantity);
        }
    }

    public Map<String, Object> detail(long id, Long customer) {
        var order = customer == null
                ? data.require("SELECT O.*,U.USERNAME FROM SALES_ORDER O JOIN SYS_USER U ON U.ID=O.CUSTOMER_ID WHERE O.ID=?",
                        "订单不存在", id)
                : data.require("SELECT * FROM SALES_ORDER WHERE ID=? AND CUSTOMER_ID=?", "订单不存在", id, customer);
        order.remove("checkoutKey");
        order.put("items", data.rows("SELECT * FROM ORDER_ITEM WHERE ORDER_ID=? ORDER BY ID", id));
        order.put("payments", data.rows("SELECT ID,AMOUNT,RESULT_STATUS,OPERATED_AT FROM PAYMENT_RECORD WHERE ORDER_ID=? ORDER BY ID", id));
        order.put("cancellations", data.rows("""
                SELECT ID,REQUEST_REASON,REVIEW_STATUS,REVIEW_NOTE,REQUESTED_AT,REVIEWED_AT
                FROM CANCEL_REQUEST WHERE ORDER_ID=? ORDER BY ID DESC
                """, id));
        order.put("refunds", data.rows("""
                SELECT R.ID,R.AMOUNT,R.RESULT_STATUS,R.OPERATED_AT FROM REFUND_RECORD R
                JOIN CANCEL_REQUEST C ON C.ID=R.CANCEL_REQUEST_ID WHERE C.ORDER_ID=? ORDER BY R.ID
                """, id));
        return order;
    }

    @Transactional
    public void pay(long id, long customer) {
        var order = lock(id, customer);
        if ("PAID".equals(order.get("paymentStatus"))) {
            return;
        }
        assertState(order, "PENDING_PAYMENT");
        // 以数据库时间判断付款是否超期，与超时取消作业使用同一套截止条件。
        if (data.update("""
                UPDATE SALES_ORDER SET ORDER_STATUS='PENDING_SHIPMENT',PAYMENT_STATUS='PAID',PAID_AT=CURRENT_TIMESTAMP
                WHERE ID=? AND ORDER_STATUS='PENDING_PAYMENT' AND PAYMENT_DEADLINE>CURRENT_TIMESTAMP
                """, id) != 1) {
            throw Input.conflict("订单已超过支付时限");
        }
        data.update("INSERT INTO PAYMENT_RECORD (ORDER_ID,AMOUNT,RESULT_STATUS) VALUES (?,?,'SUCCESS')",
                id, order.get("totalAmount"));
    }

    @Transactional
    public void requestCancel(long id, long customer, String reason) {
        var order = lock(id, customer);
        if ("CANCELLED".equals(order.get("orderStatus"))) {
            return;
        }
        String note = Input.optional(reason, 200, "取消原因");
        // 未付款可直接释放库存。已付款的待发货订单先进入人工审核。
        if ("PENDING_PAYMENT".equals(order.get("orderStatus"))) {
            data.update("UPDATE SALES_ORDER SET ORDER_STATUS='CANCELLED',CANCELLED_AT=CURRENT_TIMESTAMP WHERE ID=?", id);
            data.update("CALL SP_RESTORE_ORDER(?,?,'ORDER_CANCEL',?)", id, customer, note == null ? "顾客取消待支付订单" : note);
            return;
        }
        assertState(order, "PENDING_SHIPMENT");
        if (pending(id) == null) {
            data.update("INSERT INTO CANCEL_REQUEST (ORDER_ID,REQUEST_REASON) VALUES (?,?)", id, note);
        }
    }

    @Transactional
    public void ship(long id, Shipment form) {
        var order = lock(id, null);
        assertState(order, "PENDING_SHIPMENT");
        // 发货和取消审核都先锁同一张订单，避免退款期间又被发货。
        if (pending(id) != null) {
            throw Input.conflict("有待审核的取消申请，暂不能发货");
        }
        data.update("""
                UPDATE SALES_ORDER SET ORDER_STATUS='SHIPPED',SHIPPED_AT=CURRENT_TIMESTAMP,
                    LOGISTICS_COMPANY=?,TRACKING_NO=? WHERE ID=?
                """, Input.required(form.logisticsCompany(), 64, "物流公司"),
                Input.required(form.trackingNo(), 64, "运单号"), id);
    }

    @Transactional
    public void complete(long id, long customer) {
        var order = lock(id, customer);
        if ("COMPLETED".equals(order.get("orderStatus"))) {
            return;
        }
        assertState(order, "SHIPPED");
        data.update("UPDATE SALES_ORDER SET ORDER_STATUS='COMPLETED',COMPLETED_AT=CURRENT_TIMESTAMP WHERE ID=?", id);
    }

    @Transactional
    public void review(long id, long requestId, long reviewer, Review review) {
        var order = lock(id, null);
        var request = data.require("SELECT REVIEW_STATUS FROM CANCEL_REQUEST WHERE ID=? AND ORDER_ID=?",
                "取消申请不存在", requestId, id);
        String result = review.approved() ? "APPROVED" : "REJECTED";
        if (result.equals(request.get("reviewStatus"))) {
            return;
        }
        if (!"PENDING".equals(request.get("reviewStatus"))) {
            throw Input.conflict("取消申请已经处理");
        }
        assertState(order, "PENDING_SHIPMENT");
        String note = review.approved() ? Input.optional(review.note(), 200, "审核意见")
                : Input.required(review.note(), 200, "拒绝原因");
        data.update("""
                UPDATE CANCEL_REQUEST SET REVIEW_STATUS=?,REVIEWER_ID=?,REVIEW_NOTE=?,REVIEWED_AT=CURRENT_TIMESTAMP
                WHERE ID=?
                """, result, reviewer, note, requestId);
        if (review.approved()) {
            // 模拟退款、订单取消和库存恢复在同一事务提交，避免只完成其中一项。
            data.update("""
                    UPDATE SALES_ORDER SET ORDER_STATUS='CANCELLED',PAYMENT_STATUS='REFUNDED',
                        CANCELLED_AT=CURRENT_TIMESTAMP WHERE ID=?
                    """, id);
            data.update("INSERT INTO REFUND_RECORD (CANCEL_REQUEST_ID,AMOUNT,RESULT_STATUS) VALUES (?,?,'SUCCESS')",
                    requestId, order.get("totalAmount"));
            data.update("CALL SP_RESTORE_ORDER(?,?,'ORDER_CANCEL','取消审核通过')", id, reviewer);
        }
    }

    private Map<String, Object> pending(long id) {
        return data.one("SELECT ID FROM CANCEL_REQUEST WHERE ORDER_ID=? AND REVIEW_STATUS='PENDING'", id);
    }

    private Map<String, Object> lock(long id, Long customer) {
        // 顾客操作同时校验订单归属。管理端通过控制器的权限检查后才使用无顾客限制的分支。
        if (customer == null) {
            return data.require("SELECT ID,ORDER_STATUS,PAYMENT_STATUS,TOTAL_AMOUNT FROM SALES_ORDER WHERE ID=? FOR UPDATE",
                    "订单不存在", id);
        }
        return data.require("""
                SELECT ID,ORDER_STATUS,PAYMENT_STATUS,TOTAL_AMOUNT FROM SALES_ORDER
                WHERE ID=? AND CUSTOMER_ID=? FOR UPDATE
                """, "订单不存在", id, customer);
    }

    private void assertState(Map<String, Object> order, String expected) {
        if (!expected.equals(order.get("orderStatus"))) {
            throw Input.conflict("订单当前状态不允许此操作");
        }
    }
}

