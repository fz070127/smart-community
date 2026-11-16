package com.community.entity;


import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("sys_user")
public class SysUser {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Integer authVersion;
    private String username;
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String password;
    @TableField("real_name")
    private String realName;
    private String phone;
    @TableField("wx_openid")
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String wxOpenid;
    @TableField("role_id")
    private Long roleId;
    private Integer status;
    @TableField("create_time")
    private LocalDateTime createTime;
}
