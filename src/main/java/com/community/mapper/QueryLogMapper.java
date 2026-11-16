package com.community.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.community.entity.QueryLog;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface QueryLogMapper extends BaseMapper<QueryLog> {
}
