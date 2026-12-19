package com.lvyinji.admin;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.lvyinji.store.Input;
import com.lvyinji.store.StoreData;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReportController {
    private final StoreData data;

    public ReportController(StoreData data) {
        this.data = data;
    }

    @GetMapping("/api/admin/reports")
    public Map<String, Object> report(Authentication auth, @RequestParam(required=false) LocalDate from,
            @RequestParam(required=false) LocalDate to, @RequestParam(defaultValue="day") String grain) {
        data.requirePermission(auth.getName(), "REPORT_READ");
        LocalDate start = from == null ? LocalDate.now().minusDays(6) : from;
        LocalDate end = to == null ? LocalDate.now() : to;
        if (end.isBefore(start) || end.isAfter(start.plusYears(2))) {
            throw Input.bad("请选择两年内的有效日期范围");
        }
        if (!List.of("day", "week", "month").contains(grain)) {
            throw Input.bad("统计粒度无效");
        }
        var first = start.atStartOfDay();
        var last = end.plusDays(1).atStartOfDay();
        var cards = data.one("""
                SELECT COUNT(*) ORDER_COUNT,
                    COALESCE(SUM(CASE WHEN ORDER_STATUS='COMPLETED' THEN 1 ELSE 0 END),0) COMPLETED_COUNT,
                    COALESCE(SUM(CASE WHEN ORDER_STATUS='CANCELLED' THEN 1 ELSE 0 END),0) CANCELLED_COUNT
                FROM SALES_ORDER WHERE CREATED_AT>=? AND CREATED_AT<?
                """, first, last);
        cards.put("pendingShipment", data.count("SELECT COUNT(*) FROM SALES_ORDER WHERE ORDER_STATUS='PENDING_SHIPMENT'"));
        cards.put("pendingReview", data.count("SELECT COUNT(*) FROM CANCEL_REQUEST WHERE REVIEW_STATUS='PENDING'"));
        var daily = data.rows("""
                SELECT TO_CHAR(COMPLETED_AT,'YYYY-MM-DD') DAY_KEY,SUM(TOTAL_AMOUNT) AMOUNT FROM SALES_ORDER
                WHERE ORDER_STATUS='COMPLETED' AND COMPLETED_AT>=? AND COMPLETED_AT<?
                GROUP BY TO_CHAR(COMPLETED_AT,'YYYY-MM-DD') ORDER BY DAY_KEY
                """, first, last);
        var trend = new LinkedHashMap<LocalDate, BigDecimal>();
        for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
            trend.putIfAbsent(bucket(date, grain), BigDecimal.ZERO);
        }
        BigDecimal total = BigDecimal.ZERO;
        for (var day : daily) {
            BigDecimal amount = new BigDecimal(day.get("amount").toString());
            trend.merge(bucket(LocalDate.parse(day.get("dayKey").toString()), grain), amount, BigDecimal::add);
            total = total.add(amount);
        }
        cards.put("salesAmount", total);
        var ranking = data.rows("""
                SELECT P.PRODUCT_NAME NAME,SUM(I.QUANTITY) QUANTITY FROM ORDER_ITEM I
                JOIN SALES_ORDER O ON O.ID=I.ORDER_ID JOIN PRODUCT_SKU S ON S.ID=I.SKU_ID
                JOIN PRODUCT P ON P.ID=S.PRODUCT_ID WHERE O.ORDER_STATUS='COMPLETED'
                AND O.COMPLETED_AT>=? AND O.COMPLETED_AT<?
                GROUP BY P.ID,P.PRODUCT_NAME ORDER BY QUANTITY DESC,P.ID FETCH FIRST 10 ROWS ONLY
                """, first, last);
        var categories = data.rows("""
                SELECT MAX(I.CATEGORY_NAME_SNAPSHOT) NAME,SUM(I.UNIT_PRICE*I.QUANTITY) AMOUNT
                FROM ORDER_ITEM I JOIN SALES_ORDER O ON O.ID=I.ORDER_ID
                WHERE O.ORDER_STATUS='COMPLETED' AND O.COMPLETED_AT>=? AND O.COMPLETED_AT<?
                GROUP BY I.CATEGORY_ID_SNAPSHOT ORDER BY AMOUNT DESC
                """, first, last);
        var slow = data.rows("""
                SELECT P.PRODUCT_NAME NAME, COALESCE(V.QUANTITY,0) QUANTITY FROM PRODUCT P
                LEFT JOIN (
                    SELECT S.PRODUCT_ID,SUM(I.QUANTITY) QUANTITY FROM PRODUCT_SKU S
                    JOIN ORDER_ITEM I ON I.SKU_ID=S.ID JOIN SALES_ORDER O ON O.ID=I.ORDER_ID
                    WHERE O.ORDER_STATUS='COMPLETED' AND O.COMPLETED_AT>=? AND O.COMPLETED_AT<?
                    GROUP BY S.PRODUCT_ID
                ) V ON V.PRODUCT_ID=P.ID
                WHERE P.SALE_STATUS='ON_SALE' AND P.IS_DELETED=0
                ORDER BY QUANTITY ASC,P.ID FETCH FIRST 10 ROWS ONLY
                """, first, last);
        var customers = data.rows("""
                SELECT U.USERNAME NAME,COUNT(*) QUANTITY FROM SYS_USER U JOIN SALES_ORDER O ON O.CUSTOMER_ID=U.ID
                WHERE O.ORDER_STATUS='COMPLETED' AND O.COMPLETED_AT>=? AND O.COMPLETED_AT<?
                GROUP BY U.ID,U.USERNAME ORDER BY QUANTITY DESC,U.ID FETCH FIRST 10 ROWS ONLY
                """, first, last);
        return Map.of("cards", cards, "trend", trend, "ranking", ranking, "categoryShare", categories,
                "slow", slow, "customers", customers, "from", start, "to", end);
    }

    private LocalDate bucket(LocalDate date, String grain) {
        return switch (grain) {
            case "week" -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case "month" -> date.withDayOfMonth(1);
            default -> date;
        };
    }
}

