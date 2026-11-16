package com.community.service;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.dynamic.datasource.annotation.DSTransactional;
import com.community.common.*;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.*;
@Service
@DS("property")
public class NoticeBusinessService {
    @Resource private BusinessStore store;
    @Resource private BusinessEventService events;
    private void publish() { LoginUser u=Authz.requireProperty(); if(!u.isCanPublish()) throw BizException.forbidden("未授予公告发布权限"); CommunityScope.require(); }
    public List<Map<String,Object>> list(boolean resident) {
        if(resident) Authz.requireResident(); else Authz.requireProperty();
        long c=CommunityScope.require();
        String sql="SELECT * FROM notice WHERE community_id=?"; List<Object> args=new ArrayList<>(); args.add(c);
        if(resident) {
            long house=CommunityScope.requireHouse(); String building=(String)store.one("SELECT building_no FROM house WHERE id=? AND community_id=?",house,c).get("buildingNo");
            sql+=" AND status=1 AND (expires_at IS NULL OR expires_at>NOW()) AND (building_no IS NULL OR building_no='' OR building_no=?)"; args.add(building);
        }
        List<Map<String,Object>> rows=store.rowsIn(Ds.PROPERTY,sql+" ORDER BY pinned DESC,publish_time DESC",args.toArray());
        if(resident) for(Map<String,Object> row:rows) row.put("read",store.count("SELECT COUNT(*) FROM notice_receipt WHERE notice_id=? AND user_id=?",row.get("id"),UserContext.userId())>0);
        return rows;
    }
    @DSTransactional
    public long save(Map<String,Object> b) {
        publish(); long c=CommunityScope.require(); String title=BusinessStore.text(b,"title",100),content=BusinessStore.text(b,"content",5000),building=WorkOrderService.optional(b,"buildingNo",30);
        if(!building.isEmpty()) store.one("SELECT id FROM building WHERE community_id=? AND name=?",c,building);
        int pinned=Boolean.TRUE.equals(b.get("pinned"))||Integer.valueOf(1).equals(b.get("pinned"))?1:0;
        LocalDateTime expiry=WorkOrderService.date(b.get("expiresAt")); if(expiry!=null&&!expiry.isAfter(LocalDateTime.now())) throw new BizException("公告有效期应晚于当前时间");
        Long id=b.get("id")==null?null:BusinessStore.id(b.get("id"));
        if(id==null) id=store.insertIn(Ds.PROPERTY,"INSERT INTO notice(community_id,title,content,publish_user,publish_time,status,building_no,pinned,expires_at) VALUES(?,?,?,?,NOW(),1,?,?,?)",c,title,content,UserContext.userId(),building,pinned,expiry);
        else {
            if(store.rowsIn(Ds.PROPERTY,"SELECT id FROM notice WHERE id=? AND community_id=?",id,c).isEmpty()) throw new BizException("公告不存在或无权访问");
            int status=b.get("status")==null?1:((Number)b.get("status")).intValue(); if(status!=0&&status!=1) throw new BizException("公告状态无效");
            store.updateIn(Ds.PROPERTY,"UPDATE notice SET title=?,content=?,building_no=?,pinned=?,expires_at=?,status=? WHERE id=? AND community_id=?",title,content,building,pinned,expiry,status,id,c);
        }
        events.audit("公告维护","NOTICE",id,title); return id;
    }
    public void read(long id) {
        if(list(true).stream().noneMatch(n->BusinessStore.id(n.get("id"))==id)) throw new BizException("公告不存在或已过期");
        store.update("INSERT IGNORE INTO notice_receipt(notice_id,user_id,community_id) VALUES(?,?,?)",id,UserContext.userId(),CommunityScope.require());
    }
    @DSTransactional
    public void remove(long id) { publish(); if(store.updateIn(Ds.PROPERTY,"UPDATE notice SET status=0 WHERE id=? AND community_id=?",id,CommunityScope.require())==0) throw new BizException("公告不存在"); events.audit("公告下架","NOTICE",id,"停止展示，保留历史记录"); }
}
