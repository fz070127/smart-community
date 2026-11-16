package com.community.service;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.community.common.*;
import com.community.entity.ResidentProfile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
@Service
@DS("resident")
public class HousingService {
    @Resource private BusinessStore store;
    @Resource private BusinessEventService events;
    public List<Map<String,Object>> catalog() {
        return store.rows("SELECT h.id,h.community_id,c.name community_name,h.building_no,h.unit,h.room_num,h.area FROM house h JOIN community_site c ON c.id=h.community_id WHERE h.status=1 AND c.status=1 AND h.address_key IS NOT NULL ORDER BY c.id,h.building_no,h.unit,h.room_num");
    }
    public List<Map<String,Object>> communities(LoginUser user) {
        if(Constants.ROLE_SUPER_ADMIN_CODE.equals(user.getRoleCode())) return store.rows("SELECT * FROM community_site ORDER BY id");
        if(Constants.ROLE_PROPERTY_CODE.equals(user.getRoleCode())) return store.rows("SELECT c.* FROM community_site c JOIN property_scope s ON s.community_id=c.id WHERE s.property_user_id=? AND c.status=1 ORDER BY c.id",user.getUserId());
        return store.rows("SELECT DISTINCT c.* FROM community_site c JOIN house_membership m ON m.community_id=c.id WHERE m.user_id=? AND m.status=1 AND (m.expires_at IS NULL OR m.expires_at>NOW()) AND c.status=1 ORDER BY c.id",user.getUserId());
    }
    public void bind(LoginUser user,String requestedCommunity,String requestedHouse) {
        List<Map<String,Object>> allowed=communities(user);
        Long selected=requestedCommunity==null||requestedCommunity.isBlank()?null:BusinessStore.id(requestedCommunity);
        if(selected!=null && allowed.stream().noneMatch(c->BusinessStore.id(c.get("id"))==selected.longValue())) throw BizException.forbidden("没有该小区的访问权限");
        long community=selected!=null?selected:allowed.isEmpty()?0:BusinessStore.id(allowed.get(0).get("id"));
        Long house=null;
        if(Constants.ROLE_RESIDENT_CODE.equals(user.getRoleCode()) && community>0) {
            List<Map<String,Object>> memberships=store.rows("SELECT m.house_id FROM house_membership m JOIN house h ON h.id=m.house_id WHERE m.user_id=? AND m.community_id=? AND m.status=1 AND h.status=1 AND (m.expires_at IS NULL OR m.expires_at>NOW()) ORDER BY m.id",user.getUserId(),community);
            house=requestedHouse==null||requestedHouse.isBlank()?null:BusinessStore.id(requestedHouse);
            final Long wanted=house;
            if(wanted!=null && memberships.stream().noneMatch(m->BusinessStore.id(m.get("houseId"))==wanted.longValue())) throw BizException.forbidden("没有该房屋的访问权限");
            if(house==null&&!memberships.isEmpty()) house=BusinessStore.id(memberships.get(0).get("houseId"));
        }
        CommunityScope.bind(community,house);
    }
    public List<Map<String,Object>> memberships(boolean manage) {
        if(manage) { manager(); return store.rows("SELECT m.*,h.building_no,h.unit,h.room_num,u.real_name,u.username FROM house_membership m JOIN house h ON h.id=m.house_id JOIN sys_user u ON u.id=m.user_id WHERE m.community_id=? ORDER BY m.create_time DESC",CommunityScope.require()); }
        return store.rows("SELECT m.*,c.name community_name,h.building_no,h.unit,h.room_num FROM house_membership m JOIN house h ON h.id=m.house_id JOIN community_site c ON c.id=m.community_id WHERE m.user_id=? ORDER BY m.id DESC",Authz.requireResident().getUserId());
    }
    @Transactional
    public long apply(long userId,long houseId,String relation,LocalDateTime expiresAt) {
        if(!Set.of("OWNER","TENANT","FAMILY").contains(relation)) throw new BizException("住户身份无效");
        if(expiresAt!=null&&!expiresAt.isAfter(LocalDateTime.now())) throw new BizException("关系有效期必须晚于当前时间");
        Map<String,Object> house=store.one("SELECT h.* FROM house h JOIN community_site c ON c.id=h.community_id WHERE h.id=? AND h.status=1 AND c.status=1 AND h.address_key IS NOT NULL",houseId);
        long community=BusinessStore.id(house.get("communityId"));
        List<Map<String,Object>> exist=store.rows("SELECT id,status,expires_at FROM house_membership WHERE user_id=? AND house_id=? FOR UPDATE",userId,houseId);
        long id;
        if(exist.isEmpty()) id=store.insert("INSERT INTO house_membership(community_id,user_id,house_id,relation,expires_at) VALUES(?,?,?,?,?)",community,userId,houseId,relation,expiresAt);
        else {
            int status=((Number)exist.get(0).get("status")).intValue();
            LocalDateTime previousExpiry=(LocalDateTime)exist.get(0).get("expiresAt");
            if(status==0 || (status==1 && (previousExpiry==null || previousExpiry.isAfter(LocalDateTime.now())))) throw new BizException("该房屋已有待审核或有效的认证关系");
            id=BusinessStore.id(exist.get(0).get("id"));
            store.update("UPDATE house_membership SET status=0,relation=?,expires_at=?,reason='',approved_at=NULL,create_time=NOW() WHERE id=?",relation,expiresAt,id);
            events.auditAt(community,"认证重新申请","MEMBERSHIP",id,"原状态 "+status+"；原有效期 "+previousExpiry+"；新身份 "+relation+"；新有效期 "+expiresAt);
        }
        return id;
    }
    @Transactional
    public void review(long id,int status,String reason) {
        manager(); if(!Set.of(1,2,3).contains(status)) throw new BizException("审核状态无效");
        Map<String,Object> m=store.one("SELECT * FROM house_membership WHERE id=? AND community_id=? FOR UPDATE",id,CommunityScope.require());
        int old=((Number)m.get("status")).intValue();
        if(status==1 && m.get("expiresAt")!=null && !((LocalDateTime)m.get("expiresAt")).isAfter(LocalDateTime.now())) throw new BizException("申请有效期已过，请居民重新申请");
        if(((status==1||status==2)&&old!=0) || (status==3&&old!=1)) throw new BizException("仅待审核申请可审核，有效关系可办理迁出");
        if(reason==null||reason.trim().isEmpty()||reason.length()>500) throw new BizException("请填写审核或迁出理由");
        store.update("UPDATE house_membership SET status=?,reason=?,approved_at=IF(?=1,NOW(),approved_at) WHERE id=?",status,reason,status,id);
        if(status==1) store.update("UPDATE resident_profile SET profile_completed=1 WHERE user_id=?",m.get("userId"));
        events.notifyUser(CommunityScope.require(),BusinessStore.id(m.get("userId")),"房屋认证结果",reason,"MEMBERSHIP",id,"membership:"+id+":"+status+":"+System.nanoTime());
        events.audit("认证审核","MEMBERSHIP",id,"状态 "+old+" → "+status+"；"+reason);
    }
    @Transactional
    public void leave(long id) {
        long uid=Authz.requireResident().getUserId(); Map<String,Object> m=store.one("SELECT * FROM house_membership WHERE id=? AND user_id=? FOR UPDATE",id,uid);
        if(((Number)m.get("status")).intValue()!=1) throw new BizException("仅有效关系可解绑");
        store.update("UPDATE house_membership SET status=3,reason='居民自主解绑' WHERE id=?",id);
        events.auditAt(BusinessStore.id(m.get("communityId")),"自主解绑","MEMBERSHIP",id,"居民终止房屋关系");
    }
    public ResidentProfile currentProfile(ResidentProfile profile) {
        CommunityScope.requireHouse(); Map<String,Object> h=store.one("SELECT * FROM house WHERE id=? AND community_id=?",CommunityScope.houseId(),CommunityScope.require());
        profile.setHouseId(CommunityScope.houseId()); profile.setBuildingNo((String)h.get("buildingNo")); profile.setUnit((String)h.get("unit")); profile.setRoomNum((String)h.get("roomNum")); profile.setArea((BigDecimal)h.get("area")); profile.setProfileCompleted(1); return profile;
    }
    public List<Map<String,Object>> houses() { manager(); return store.rows("SELECT * FROM house WHERE community_id=? AND address_key IS NOT NULL ORDER BY building_no,unit,room_num",CommunityScope.require()); }
    @Transactional
    public long saveHouse(Map<String,Object> body) {
        manager(); long community=CommunityScope.require(); String building=BusinessStore.text(body,"buildingNo",30),unit=BusinessStore.text(body,"unit",20),room=BusinessStore.text(body,"roomNum",20);
        BigDecimal area; try { area=new BigDecimal(String.valueOf(body.get("area"))); } catch(Exception e) { throw new BizException("房屋面积无效"); }
        if(area.signum()<=0 || area.compareTo(new BigDecimal("100000"))>0) throw new BizException("房屋面积需大于0且不超过100000");
        store.update("INSERT IGNORE INTO building(community_id,name) VALUES(?,?)",community,building);
        long buildingId=store.count("SELECT id FROM building WHERE community_id=? AND name=?",community,building);
        String key=community+":"+building+":"+unit+":"+room; Long id=body.get("id")==null?null:BusinessStore.id(body.get("id"));
        if(store.count("SELECT COUNT(*) FROM house WHERE address_key=? AND id<>?",key,id==null?0:id)>0) throw new BizException("该房屋已经建档");
        if(id==null) id=store.insert("INSERT INTO house(community_id,building_id,building_no,unit,room_num,area,address_key,status) VALUES(?,?,?,?,?,?,?,1)",community,buildingId,building,unit,room,area,key);
        else { store.one("SELECT id FROM house WHERE id=? AND community_id=?",id,community); store.update("UPDATE house SET building_id=?,building_no=?,unit=?,room_num=?,area=?,address_key=? WHERE id=? AND community_id=?",buildingId,building,unit,room,area,key,id,community); }
        events.audit("房屋建档","HOUSE",id,key); return id;
    }
    @Transactional
    public long saveCommunity(Map<String,Object> body) {
        Authz.requireAdmin(); String name=BusinessStore.text(body,"name",80),address=BusinessStore.text(body,"address",200),contact=body.get("contact")==null?"":String.valueOf(body.get("contact"));
        if(contact.length()>80) throw new BizException("联系方式过长"); Long id=body.get("id")==null?null:BusinessStore.id(body.get("id"));
        if(id==null) id=store.insert("INSERT INTO community_site(name,address,contact) VALUES(?,?,?)",name,address,contact);
        else { store.one("SELECT id FROM community_site WHERE id=?",id); store.update("UPDATE community_site SET name=?,address=?,contact=? WHERE id=?",name,address,contact,id); }
        events.auditAt(id,"小区维护","COMMUNITY",id,name); return id;
    }
    @Transactional
    public void scopes(long propertyUserId,List<Long> communities) {
        Authz.requireAdmin(); if(new HashSet<>(communities).size()!=communities.size()) throw new BizException("小区不可重复");
        for(Long community:communities) store.one("SELECT id FROM community_site WHERE id=? AND status=1",community);
        store.update("DELETE FROM property_scope WHERE property_user_id=?",propertyUserId);
        for(Long community:communities) { store.update("INSERT INTO property_scope VALUES(?,?)",propertyUserId,community); events.auditAt(community,"物业范围授权","PROPERTY",propertyUserId,"授权小区 "+community); }
    }
    public void manager() {
        if(Constants.ROLE_SUPER_ADMIN_CODE.equals(UserContext.require().getRoleCode())) Authz.requireAdmin(); else Authz.requireProcessResident(); CommunityScope.require();
    }
}
