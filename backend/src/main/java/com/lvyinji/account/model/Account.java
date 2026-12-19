package com.lvyinji.account.model;

public record Account(String username, String passwordHash, int enabled, String roleCode, long authVersion) {
}
