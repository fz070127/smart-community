package com.community.service;


import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.community.entity.Notice;
import com.community.mapper.NoticeMapper;
import com.baomidou.dynamic.datasource.annotation.DS;
import org.springframework.stereotype.Service;

@Service
@DS("property")
public class NoticeServiceImpl extends ServiceImpl<NoticeMapper, Notice> implements NoticeService {
}