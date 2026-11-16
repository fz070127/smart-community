package com.community.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("resident_profile")
public class ResidentProfile {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long houseId;
    private String buildingOwner;
    private String buildingNo;
    private String unit;
    private String roomNum;
    private String phone;
    private String emergencyPhone;
    private String email;
    private LocalDate checkInTime;
    private BigDecimal area;
    private String ownerName;
    private String idCard;
    private Integer modifyQuota;
    private Integer profileCompleted;
    private LocalDateTime updateTime;

    public String houseLabel() {
        return String.join("-",
                buildingNo == null ? "" : buildingNo,
                unit == null ? "" : unit,
                roomNum == null ? "" : roomNum);
    }
}
