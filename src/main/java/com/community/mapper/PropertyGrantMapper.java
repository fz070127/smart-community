package com.community.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.community.entity.PropertyGrant;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface PropertyGrantMapper extends BaseMapper<PropertyGrant> {
    @Select("select * from property_grant where user_id = #{userId} limit 1")
    PropertyGrant selectByUserId(Long userId);
}
