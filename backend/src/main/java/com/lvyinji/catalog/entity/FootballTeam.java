package com.lvyinji.catalog.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("FOOTBALL_TEAM")
public class FootballTeam {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String teamName;
    private TeamType teamType;

    public Long getId() {
        return id;
    }

    public String getTeamName() {
        return teamName;
    }

    public TeamType getTeamType() {
        return teamType;
    }
}

