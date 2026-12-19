package com.lvyinji.catalog.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("PRODUCT_CATEGORY")
public class ProductCategory {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String categoryName;
    private Integer sortOrder;

    public Long getId() {
        return id;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }
}

