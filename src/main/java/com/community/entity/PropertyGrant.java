package com.community.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("property_grant")
public class PropertyGrant {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Integer canProcessResident;
    private Integer canEditPage;
    private String accountPassword;
    private Integer canCharge;
    private Integer canPublish;
    private Integer canViewResident;
    private Integer canHandleWork;
}
