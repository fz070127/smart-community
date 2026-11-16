package com.community.service;
import com.community.common.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.util.*;
@Service
public class ResidentMessageService {
    @Resource private BusinessStore store;
    @Resource private BusinessEventService events;
    @Resource private com.community.config.ApplicationReadiness readiness;
    public List<Map<String,Object>> messages() { return store.rows("SELECT * FROM resident_message WHERE user_id=? ORDER BY id DESC LIMIT 200",Authz.requireResident().getUserId()); }
    public void read(long id) { if(store.update("UPDATE resident_message SET read_at=COALESCE(read_at,NOW()) WHERE id=? AND user_id=?",id,Authz.requireResident().getUserId())==0)throw new BizException("消息不存在"); }
    @Scheduled(fixedDelay=60000,initialDelay=15000)
    public void remindBills() {
        if(!readiness.isReady())return;
        for(Map<String,Object> r:store.rows("SELECT b.id,b.community_id,b.money,m.user_id FROM fee_bill b JOIN house_membership m ON m.house_id=b.house_id AND m.community_id=b.community_id JOIN community_site c ON c.id=b.community_id WHERE b.pay_status=0 AND b.due_date<=CURDATE() AND m.status=1 AND c.status=1 AND (m.expires_at IS NULL OR m.expires_at>NOW())"))
            events.notifyUser(BusinessStore.id(r.get("communityId")),BusinessStore.id(r.get("userId")),"账单到期提醒","待缴金额 "+r.get("money")+"；仅支持虚拟缴费。","BILL",BusinessStore.id(r.get("id")),"bill-due:"+r.get("id"));
    }
}
