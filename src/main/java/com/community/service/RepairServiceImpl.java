package com.community.service;


import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.community.entity.Repair;
import com.community.mapper.RepairMapper;
import com.baomidou.dynamic.datasource.annotation.DS;
import org.springframework.stereotype.Service;

@Service
@DS("resident")
public class RepairServiceImpl extends ServiceImpl<RepairMapper, Repair> implements RepairService {
}
