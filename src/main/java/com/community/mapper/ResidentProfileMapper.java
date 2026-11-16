package com.community.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.community.entity.ResidentProfile;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ResidentProfileMapper extends BaseMapper<ResidentProfile> {
    @Select("select * from resident_profile where user_id = #{userId} limit 1")
    ResidentProfile selectByUserId(Long userId);

    @Select("select * from resident_profile where phone = #{phone}")
    List<ResidentProfile> listByPhone(String phone);
}
