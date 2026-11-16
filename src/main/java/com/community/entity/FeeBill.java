package com.community.entity;


import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("fee_bill")
public class FeeBill {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long houseId;
    private String feeType;
    private BigDecimal money;
    @TableField("`year_month`")
    private String yearMonth;
    private Integer payStatus;
    private LocalDateTime createTime;
    private java.time.LocalDate dueDate;
    @TableField(exist = false)
    private String ownerName;
    @TableField(exist = false)
    private String houseLabel;
}
