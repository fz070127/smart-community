package com.community.service;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.community.common.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.util.*;
@Service
@DS("resident")
public class CommunityModerationService {
    @Resource private BusinessStore store;
    @Resource private BusinessEventService events;
    private String table(String kind) { if("post".equals(kind)) return "community_post"; if("comment".equals(kind)) return "community_comment"; throw new BizException("内容类型无效"); }
    @Transactional
    public void remove(String kind,long id) {
        long uid=Authz.requireResident().getUserId(); CommunityScope.requireHouse(); String t=table(kind);
        if(store.update("UPDATE "+t+" SET status=0 WHERE id=? AND community_id=? AND user_id=? AND status=1",id,CommunityScope.require(),uid)==0) throw new BizException("内容不存在或不是本人发布");
        events.audit("本人删除",kind,id,"居民撤回公开内容");
    }
    @Transactional
    public void report(String kind,long id,String reason) {
        long uid=Authz.requireResident().getUserId(); CommunityScope.requireHouse();
        store.one("SELECT id FROM "+table(kind)+" WHERE id=? AND community_id=? AND status=1",id,CommunityScope.require());
        if(reason==null||reason.isBlank()||reason.length()>500) throw new BizException("请填写举报理由");
        if(store.count("SELECT COUNT(*) FROM content_report WHERE user_id=? AND kind=? AND object_id=?",uid,kind,id)>0) throw new BizException("已举报，请等待处理");
        store.insert("INSERT INTO content_report(community_id,user_id,kind,object_id,reason) VALUES(?,?,?,?,?)",CommunityScope.require(),uid,kind,id,reason);
    }
    public List<Map<String,Object>> reports() { Authz.requireProcessResident(); return store.rows("SELECT * FROM content_report WHERE community_id=? ORDER BY id DESC",CommunityScope.require()); }
    @Transactional
    public void handle(long id,boolean hide,String reason) {
        Authz.requireProcessResident(); if(reason==null||reason.isBlank()||reason.length()>500) throw new BizException("请填写处置理由");
        long c=CommunityScope.require(); Map<String,Object> report=store.one("SELECT * FROM content_report WHERE id=? AND community_id=? FOR UPDATE",id,c);
        if(((Number)report.get("status")).intValue()!=0) throw new BizException("举报已处理");
        if(hide) store.update("UPDATE "+table((String)report.get("kind"))+" SET status=0 WHERE id=? AND community_id=?",report.get("objectId"),c);
        store.update("UPDATE content_report SET status=?,resolution=?,handled_by=? WHERE id=?",hide?1:2,reason,UserContext.userId(),id);
        events.audit("举报处置","REPORT",id,reason);
    }
}
