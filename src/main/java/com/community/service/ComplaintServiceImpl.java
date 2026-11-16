package com.community.service;


import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.community.entity.Complaint;
import com.community.mapper.ComplaintMapper;
import com.baomidou.dynamic.datasource.annotation.DS;
import org.springframework.stereotype.Service;

@Service
@DS("resident")
public class ComplaintServiceImpl extends ServiceImpl<ComplaintMapper, Complaint> implements ComplaintService {
}
