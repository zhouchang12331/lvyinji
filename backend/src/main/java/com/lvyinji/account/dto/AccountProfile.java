package com.lvyinji.account.dto;

import java.util.List;

public record AccountProfile(String username, String role, List<String> permissions) {
}

