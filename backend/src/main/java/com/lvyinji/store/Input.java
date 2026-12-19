package com.lvyinji.store;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class Input {
    private Input() {
    }

    public static String required(String value, int max, String label) {
        String checked = optional(value, max, label);
        if (checked == null) {
            throw bad(label + "不能为空");
        }
        return checked;
    }

    public static String optional(String value, int max, String label) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String checked = value.strip();
        if (checked.codePointCount(0, checked.length()) > max) {
            throw bad(label + "最多 " + max + " 字");
        }
        return checked;
    }

    public static ResponseStatusException bad(String reason) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
    }

    public static ResponseStatusException conflict(String reason) {
        return new ResponseStatusException(HttpStatus.CONFLICT, reason);
    }

    public static int pageSize(int size) {
        if (size < 1 || size > 100) {
            throw bad("每页数量须在 1 到 100 之间");
        }
        return size;
    }

    public static long offset(int page, int size) {
        if (page < 1) {
            throw bad("页码须从 1 开始");
        }
        return (long) (page - 1) * pageSize(size);
    }

    public static String image(String value) {
        String url = required(value, 1024, "图片地址");
        if (!(url.startsWith("/images/") || url.startsWith("https://") || url.startsWith("http://"))) {
            throw bad("图片地址须为本地 /images/ 路径或 HTTP(S) 地址");
        }
        return url;
    }
}

