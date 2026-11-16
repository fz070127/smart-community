package com.community.entity;


import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("complaint")
public class Complaint {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long houseId;
    private String category;
    private String attachments;
    private Long handlerUser;
    private LocalDateTime acceptedAt;
    private LocalDateTime finishTime;
    private LocalDateTime confirmedAt;
    private String content;
    private String reply;
    private Integer status;
    private LocalDateTime createTime;

    @TableField(exist = false)
    private String residentName;
    @TableField(exist = false)
    private String houseLabel;
}
