package com.community.service;
import com.community.common.*;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
@Service
public class BusinessEventService {
    @Resource private BusinessStore store;
    public void audit(String action,String type,long id,String detail) { auditAt(CommunityScope.require(),action,type,id,detail); }
    public void auditAt(long community,String action,String type,long id,String detail) {
        LoginUser user=UserContext.get();
        if(user!=null) store.insert("INSERT INTO business_audit(community_id,actor_id,actor_role,action,object_type,object_id,detail) VALUES(?,?,?,?,?,?,?)",community,user.getUserId(),user.getRoleCode(),action,type,id,detail);
    }
    public void notifyUser(long community,long userId,String title,String content,String type,long objectId,String key) {
        store.update("INSERT IGNORE INTO resident_message(community_id,user_id,title,content,object_type,object_id,event_key) VALUES(?,?,?,?,?,?,?)",community,userId,title,content,type,objectId,key);
    }
}
