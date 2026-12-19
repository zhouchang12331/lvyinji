package com.lvyinji.store;

import java.sql.Clob;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;

@Repository
public class StoreData {
    private final JdbcTemplate jdbc;

    public StoreData(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Map<String, Object>> rows(String sql, Object... args) {
        return jdbc.query(sql, (result, index) -> readRow(result), args);
    }

    public Map<String, Object> one(String sql, Object... args) {
        List<Map<String, Object>> rows = rows(sql, args);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public Map<String, Object> require(String sql, String message, Object... args) {
        var row = one(sql, args);
        if (row == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, message);
        }
        return row;
    }

    public long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    public long userId(String username) {
        return number(require("SELECT ID FROM SYS_USER WHERE USERNAME=? AND ENABLED=1",
                "账号不存在或已停用", username), "id");
    }

    public void lockUser(long id) {
        require("SELECT ID FROM SYS_USER WHERE ID=? AND ENABLED=1 FOR UPDATE", "账号不存在或已停用", id);
    }

    public void requirePermission(String username, String permission) {
        // 路由先校验角色，具体业务再查角色的当前授权，使权限修改即时生效。
        long matching = count("""
                SELECT COUNT(*) FROM SYS_USER U JOIN SYS_ROLE_PERMISSION RP ON RP.ROLE_ID=U.ROLE_ID
                JOIN SYS_PERMISSION P ON P.ID=RP.PERMISSION_ID
                WHERE U.USERNAME=? AND U.ENABLED=1 AND P.PERMISSION_CODE=?
                """, username, permission);
        if (matching == 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "账号没有此操作的权限");
        }
    }

    public int update(String sql, Object... args) {
        return jdbc.update(sql, args);
    }

    public static long number(Map<String, Object> row, String key) {
        return ((Number) row.get(key)).longValue();
    }

    private static Map<String, Object> readRow(ResultSet result) throws SQLException {
        var row = new LinkedHashMap<String, Object>();
        var columns = result.getMetaData();
        for (int i = 1; i <= columns.getColumnCount(); i++) {
            Object value = result.getObject(i);
            if (value instanceof Clob clob) {
                value = clob.getSubString(1, (int) clob.length());
            } else if (value instanceof Timestamp timestamp) {
                value = timestamp.toLocalDateTime();
            }
            row.put(camelCase(columns.getColumnLabel(i)), value);
        }
        return row;
    }

    private static String camelCase(String column) {
        var name = new StringBuilder();
        boolean upper = false;
        for (char ch : column.toLowerCase(Locale.ROOT).toCharArray()) {
            if (ch == '_') {
                upper = true;
            } else {
                name.append(upper ? Character.toUpperCase(ch) : ch);
                upper = false;
            }
        }
        return name.toString();
    }
}

