package com.community.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("community_post")
public class CommunityPost {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Integer status;
    private Long userId;
    private String content;
    private Integer likeCount;
    private LocalDateTime createTime;

    @TableField(exist = false)
    private String authorName;
    @TableField(exist = false)
    private Boolean liked;
}
