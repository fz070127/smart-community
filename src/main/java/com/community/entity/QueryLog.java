package com.community.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("query_log")
public class QueryLog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String username;
    private String roleCode;
    private String ip;
    private String method;
    private String path;
    private String queryString;
    private String module;
    private String action;
    private Integer isSensitive;
    private Integer status;
    private String detail;
    private String userAgent;
    private LocalDateTime createTime;
}
