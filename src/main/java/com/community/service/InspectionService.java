package com.community.service;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.community.common.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.*;
@Service
@DS("resident")
public class InspectionService {
    @Resource private BusinessStore store;
    @Resource private BusinessEventService events;
    @Resource private WorkOrderService orders;
    public List<Map<String,Object>> facilities() { Authz.requireHandleWork(); return store.rows("SELECT * FROM facility WHERE community_id=? ORDER BY id",CommunityScope.require()); }
    @Transactional
    public long facility(Map<String,Object> b) {
        Authz.requireHandleWork(); long id=store.insert("INSERT INTO facility(community_id,name,location,category) VALUES(?,?,?,?)",CommunityScope.require(),BusinessStore.text(b,"name",80),BusinessStore.text(b,"location",120),BusinessStore.text(b,"category",30)); events.audit("设施建档","FACILITY",id,"新增设施"); return id;
    }
    public List<Map<String,Object>> tasks() { Authz.requireHandleWork(); return store.rows("SELECT t.*,f.name facility_name,(t.status=0 AND t.due_at<NOW()) overdue FROM inspection_task t JOIN facility f ON f.id=t.facility_id WHERE t.community_id=? ORDER BY t.id DESC",CommunityScope.require()); }
    @Transactional
    public long task(Map<String,Object> b) {
        Authz.requireHandleWork(); long c=CommunityScope.require(),facility=BusinessStore.id(b.get("facilityId")),handler=b.get("handlerUser")==null?UserContext.userId():BusinessStore.id(b.get("handlerUser"));
        store.one("SELECT id FROM facility WHERE id=? AND community_id=?",facility,c);
        store.one("SELECT property_user_id FROM property_scope WHERE property_user_id=? AND community_id=?",handler,c);
        LocalDateTime due=WorkOrderService.date(b.get("dueAt")); if(due==null||!due.isAfter(LocalDateTime.now())) throw new BizException("巡检截止时间必须晚于当前时间");
        long id=store.insert("INSERT INTO inspection_task(community_id,facility_id,handler_user,due_at) VALUES(?,?,?,?)",c,facility,handler,due); events.audit("巡检派单","INSPECTION",id,"设施 "+facility); return id;
    }
    @Transactional
    public void complete(long id,Map<String,Object> b) {
        Authz.requireHandleWork(); long c=CommunityScope.require(); Map<String,Object> task=store.one("SELECT * FROM inspection_task WHERE id=? AND community_id=? FOR UPDATE",id,c);
        if(((Number)task.get("status")).intValue()!=0) throw new BizException("巡检已完成");
        if(BusinessStore.id(task.get("handlerUser"))!=UserContext.userId()) throw BizException.forbidden("仅指定巡检人可提交结果");
        String result=BusinessStore.text(b,"resultText",1000),img=WorkOrderService.optional(b,"imgUrl",500); Long repair=null;
        if(Boolean.TRUE.equals(b.get("abnormal"))) {
            repair=store.insert("INSERT INTO repair(community_id,user_id,repair_type,description,img_url,status,handler_user,accepted_at) VALUES(?,NULL,'公共设施',?,?,1,?,NOW())",c,result.substring(0,Math.min(result.length(),500)),img,UserContext.userId());
            orders.event("repair",repair,"巡检异常","巡检任务 "+id+" 转维修；"+result);
        }
        store.update("UPDATE inspection_task SET status=1,result_text=?,img_url=?,repair_id=?,finish_time=NOW() WHERE id=?",result,img,repair,id);
        events.audit("巡检完成","INSPECTION",id,result);
    }
}
