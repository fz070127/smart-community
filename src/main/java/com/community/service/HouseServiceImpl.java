package com.community.service;


import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.community.entity.House;
import com.community.mapper.HouseMapper;
import com.baomidou.dynamic.datasource.annotation.DS;
import org.springframework.stereotype.Service;

@Service
@DS("resident")
public class HouseServiceImpl extends ServiceImpl<HouseMapper, House> implements HouseService {
}
