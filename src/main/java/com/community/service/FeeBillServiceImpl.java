package com.community.service;


import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.community.entity.FeeBill;
import com.community.mapper.FeeBillMapper;
import com.baomidou.dynamic.datasource.annotation.DS;
import org.springframework.stereotype.Service;

@Service
@DS("resident")
public class FeeBillServiceImpl extends ServiceImpl<FeeBillMapper, FeeBill> implements FeeBillService {
}
