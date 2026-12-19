package com.lvyinji.catalog.dto;

import com.lvyinji.catalog.entity.TeamType;

public record TeamResponse(Long id, String name, TeamType type) {
}

