package com.community.entity;


import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.community.common.StringOrListDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("repair")
public class Repair {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long houseId;
    private String repairType;
    private String description;
    @JsonDeserialize(using = StringOrListDeserializer.class)
    private String imgUrl;
    private Integer status;
    private Long handlerUser;
    private String evaluate;
    private String feedbackImg;
    private String feedbackText;
    private LocalDateTime createTime;
    private LocalDateTime finishTime;
    private LocalDateTime acceptedAt;
    private LocalDateTime confirmedAt;
    private LocalDateTime appointmentAt;

    @TableField(exist = false)
    private String residentName;
    @TableField(exist = false)
    private String houseLabel;
}
