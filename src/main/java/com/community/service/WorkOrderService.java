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
public class WorkOrderService {
    @Resource private BusinessStore store;
    @Resource private BusinessEventService events;
    public String table(String kind) {
        if("repair".equals(kind)) return "repair"; if("complaint".equals(kind)) return "complaint";
        throw new BizException("工单类型无效");
    }
    public Map<String,Object> own(String kind,long id) {
        long uid=Authz.requireResident().getUserId(); CommunityScope.requireHouse();
        return store.one("SELECT * FROM "+table(kind)+" WHERE id=? AND community_id=? AND user_id=? AND house_id=?",id,CommunityScope.require(),uid,CommunityScope.requireHouse());
    }
    @Transactional
    public long create(String kind,Map<String,Object> body) {
        long uid=Authz.requireResident().getUserId(),house=CommunityScope.requireHouse(),community=CommunityScope.require(); long id;
        if("repair".equals(table(kind))) {
            String type=BusinessStore.text(body,"repairType",50); if(!Constants.REPAIR_TYPES.contains(type)) throw new BizException("报修类型无效");
            String description=BusinessStore.text(body,"description",500),img=optional(body,"imgUrl",500);
            LocalDateTime appointment=date(body.get("appointmentAt")); if(appointment!=null && appointment.isBefore(LocalDateTime.now())) throw new BizException("预约时间不能早于当前时间");
            id=store.insert("INSERT INTO repair(community_id,user_id,house_id,repair_type,description,img_url,status,appointment_at) VALUES(?,?,?,?,?,?,0,?)",community,uid,house,type,description,img,appointment);
        } else id=store.insert("INSERT INTO complaint(community_id,user_id,house_id,content,category,attachments,status) VALUES(?,?,?,?,?,?,0)",community,uid,house,BusinessStore.text(body,"content",500),body.get("category")==null?"其他":BusinessStore.text(body,"category",30),optional(body,"attachments",500));
        event(kind,id,"提交","居民提交工单"); return id;
    }
    @Transactional
    public void handle(String kind,long id,Map<String,Object> body) {
        Authz.requireHandleWork(); String table=table(kind); long community=CommunityScope.require();
        Map<String,Object> order=store.one("SELECT * FROM "+table+" WHERE id=? AND community_id=? FOR UPDATE",id,community);
        int from=((Number)order.get("status")).intValue(),to=body.get("status")==null?1:((Number)body.get("status")).intValue(); WorkOrderRules.handle(from,to);
        String content="repair".equals(kind)?optional(body,"feedbackText",500):optional(body,"reply",500);
        if(to==2&&content.isBlank()) throw new BizException("提交完成反馈时请填写处理结果");
        long handler=body.get("handlerUser")==null?UserContext.userId():BusinessStore.id(body.get("handlerUser"));
        if(store.count("SELECT COUNT(*) FROM property_scope WHERE property_user_id=? AND community_id=?",handler,community)==0) throw new BizException("处理人未获授权管理当前小区");
        if("repair".equals(kind)) store.update("UPDATE repair SET status=?,handler_user=?,accepted_at=COALESCE(accepted_at,NOW()),finish_time=IF(?=2,NOW(),finish_time),feedback_text=?,feedback_img=? WHERE id=? AND community_id=?",to,handler,to,content,optional(body,"feedbackImg",500),id,community);
        else store.update("UPDATE complaint SET status=?,handler_user=?,accepted_at=COALESCE(accepted_at,NOW()),finish_time=IF(?=2,NOW(),finish_time),reply=? WHERE id=? AND community_id=?",to,handler,to,content,id,community);
        if(to==2 && order.get("userId")==null) store.update("UPDATE "+table+" SET status=3,confirmed_at=NOW() WHERE id=? AND community_id=?",id,community);
        event(kind,id,to==2?"完成反馈":"受理处理",content.isEmpty()?"已受理":content);
        if(order.get("userId")!=null) events.notifyUser(community,BusinessStore.id(order.get("userId")),"工单进度更新",content.isEmpty()?"工单已受理":content,kind.toUpperCase(Locale.ROOT),id,"order:"+kind+":"+id+":"+System.nanoTime());
        events.audit("工单处理",kind,id,"状态 "+from+" → "+to+"；"+content);
    }
    @Transactional
    public void confirm(String kind,long id,boolean resolved,String reason) {
        Map<String,Object> order=own(kind,id); String table=table(kind);
        WorkOrderRules.confirm(((Number)order.get("status")).intValue());
        if(!resolved&&(reason==null||reason.isBlank()||reason.length()>500)) throw new BizException("请填写未解决原因");
        int changed=store.update("UPDATE "+table+" SET status=?,confirmed_at=IF(?=3,NOW(),NULL),finish_time=IF(?=1,NULL,finish_time) WHERE id=? AND community_id=? AND user_id=? AND status=2",resolved?3:1,resolved?3:1,resolved?3:1,id,CommunityScope.require(),UserContext.userId());
        if(changed!=1) throw new BizException("工单状态已变化，请刷新");
        event(kind,id,resolved?"居民确认":"重新处理",resolved?"居民确认已解决":reason);
    }
    public List<Map<String,Object>> history(String kind,long id) {
        if(Constants.ROLE_RESIDENT_CODE.equals(UserContext.require().getRoleCode())) own(kind,id);
        else { Authz.requireHandleWork(); store.one("SELECT id FROM "+table(kind)+" WHERE id=? AND community_id=?",id,CommunityScope.require()); }
        return store.rows("SELECT * FROM work_order_event WHERE kind=? AND order_id=? AND community_id=? ORDER BY id",kind,id,CommunityScope.require());
    }
    public void event(String kind,long id,String action,String content) {
        if(content.length()>1000)content=content.substring(0,1000);
        LoginUser user=UserContext.require(); store.insert("INSERT INTO work_order_event(community_id,kind,order_id,actor_id,actor_role,action,content) VALUES(?,?,?,?,?,?,?)",CommunityScope.require(),kind,id,user.getUserId(),user.getRoleCode(),action,content);
    }
    public static String optional(Map<String,Object> body,String key,int max) {
        String value=body.get(key)==null?"":String.valueOf(body.get(key)).trim(); if(value.length()>max) throw new BizException(key+"过长"); return value;
    }
    public static LocalDateTime date(Object value) {
        if(value==null||String.valueOf(value).isBlank()) return null;
        try { return LocalDateTime.parse(String.valueOf(value).replace(' ','T')); } catch(Exception e) { throw new BizException("时间格式无效"); }
    }
}
