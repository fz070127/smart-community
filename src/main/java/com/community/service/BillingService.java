package com.community.service;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.community.common.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.math.*;
import java.time.*;
import java.util.*;
@Service
@DS("resident")
public class BillingService {
    @Resource private BusinessStore store;
    @Resource private BusinessEventService events;
    public void chargePermission() {
        LoginUser user=UserContext.require();
        if(!Constants.ROLE_SUPER_ADMIN_CODE.equals(user.getRoleCode())) { Authz.requireProperty(); if(!user.isCanCharge()) throw BizException.forbidden("未授予收费管理权限"); }
        CommunityScope.require();
    }
    public List<Map<String,Object>> rules() { chargePermission(); return store.rows("SELECT * FROM fee_rule WHERE community_id=? ORDER BY id",CommunityScope.require()); }
    @Transactional
    public long rule(Map<String,Object> body) {
        chargePermission(); String name=BusinessStore.text(body,"name",50),basis=BusinessStore.text(body,"basis",20);
        if(!Set.of("HOUSE","AREA").contains(basis)) throw new BizException("收费方式无效"); BigDecimal price=money(body.get("price"));
        long id=store.insert("INSERT INTO fee_rule(community_id,name,price,basis) VALUES(?,?,?,?)",CommunityScope.require(),name,price,basis);
        events.audit("收费规则","FEE_RULE",id,name+"；单价 "+price+"；"+basis); return id;
    }
    public List<Map<String,Object>> preview(long ruleId,String month,LocalDate due) {
        chargePermission(); try { YearMonth.parse(month); } catch(Exception e) { throw new BizException("账期格式无效"); }
        if(due==null) throw new BizException("请填写缴费截止日期");
        Map<String,Object> rule=store.one("SELECT * FROM fee_rule WHERE id=? AND community_id=? AND status=1",ruleId,CommunityScope.require());
        List<Map<String,Object>> rows=store.rows("SELECT id house_id,building_no,unit,room_num,area FROM house WHERE community_id=? AND status=1 AND address_key IS NOT NULL ORDER BY id",CommunityScope.require());
        for(Map<String,Object> row:rows) {
            BigDecimal amount=(BigDecimal)rule.get("price"); if("AREA".equals(rule.get("basis"))) { if(row.get("area")==null) throw new BizException("房屋面积缺失"); amount=amount.multiply((BigDecimal)row.get("area")); }
            row.put("amount",money(amount.setScale(2,RoundingMode.HALF_UP))); row.put("feeType",rule.get("name")); row.put("yearMonth",month);
            row.put("exists",store.count("SELECT COUNT(*) FROM fee_bill WHERE community_id=? AND house_id=? AND fee_type=? AND `year_month`=?",CommunityScope.require(),row.get("houseId"),rule.get("name"),month)>0);
        } return rows;
    }
    @Transactional
    public int generate(long ruleId,String month,LocalDate due) {
        List<Map<String,Object>> rows=preview(ruleId,month,due); int created=0;
        for(Map<String,Object> row:rows) if(!Boolean.TRUE.equals(row.get("exists"))) {
            long house=BusinessStore.id(row.get("houseId")); String key=CommunityScope.require()+":"+house+":"+row.get("feeType")+":"+month;
            int changed=store.update("INSERT IGNORE INTO fee_bill(community_id,house_id,fee_type,money,`year_month`,due_date,billing_key,pay_status) VALUES(?,?,?,?,?,?,?,0)",CommunityScope.require(),house,row.get("feeType"),row.get("amount"),month,due,key);
            created+=changed;
        }
        events.audit("批量出账","FEE_RULE",ruleId,"账期 "+month+"；新增 "+created+" 笔"); return created;
    }
    @Transactional
    public Map<String,Object> pay(long billId) {
        long user=Authz.requireResident().getUserId(),house=CommunityScope.requireHouse(),community=CommunityScope.require();
        Map<String,Object> bill=store.one("SELECT * FROM fee_bill WHERE id=? AND house_id=? AND community_id=? FOR UPDATE",billId,house,community);
        List<Map<String,Object>> existing=store.rows("SELECT * FROM payment_record WHERE bill_id=? AND community_id=?",billId,community);
        if(!existing.isEmpty()) return existing.get(0);
        if(((Number)bill.get("payStatus")).intValue()==1) throw new BizException("历史已缴账单不重复生成虚拟凭证");
        String receipt="VIRTUAL-"+UUID.randomUUID();
        long payment=store.insert("INSERT INTO payment_record(community_id,bill_id,user_id,amount,method,receipt_no) VALUES(?,?,?,?,'VIRTUAL',?)",community,billId,user,bill.get("money"),receipt);
        store.update("UPDATE fee_bill SET pay_status=1 WHERE id=? AND community_id=?",billId,community);
        events.notifyUser(community,user,"虚拟缴费成功","本次为虚拟缴费，不涉及真实资金。凭证："+receipt,"PAYMENT",payment,"payment:"+billId);
        events.audit("虚拟缴费","BILL",billId,"金额 "+bill.get("money")+"；凭证 "+receipt);
        return store.one("SELECT * FROM payment_record WHERE id=?",payment);
    }
    @Transactional
    public long single(Map<String,Object> body) {
        chargePermission(); long house=BusinessStore.id(body.get("houseId")); store.one("SELECT id FROM house WHERE id=? AND community_id=? AND status=1",house,CommunityScope.require());
        String type=BusinessStore.text(body,"feeType",50),month=BusinessStore.text(body,"yearMonth",7); try { YearMonth.parse(month); } catch(Exception e) { throw new BizException("账期格式无效"); }
        if(store.count("SELECT COUNT(*) FROM fee_bill WHERE house_id=? AND fee_type=? AND `year_month`=? AND community_id=?",house,type,month,CommunityScope.require())>0) throw new BizException("该房屋本项目本账期已出账");
        LocalDate due=body.get("dueDate")==null?YearMonth.parse(month).atEndOfMonth():LocalDate.parse(String.valueOf(body.get("dueDate")));
        long id=store.insert("INSERT INTO fee_bill(community_id,house_id,fee_type,money,`year_month`,due_date,billing_key,pay_status) VALUES(?,?,?,?,?,?,?,0)",CommunityScope.require(),house,type,money(body.get("money")),month,due,CommunityScope.require()+":"+house+":"+type+":"+month);
        events.audit("单笔出账","BILL",id,type+"；"+month); return id;
    }
    public static BigDecimal money(Object value) {
        BigDecimal amount; try { amount=new BigDecimal(String.valueOf(value)); } catch(Exception e) { throw new BizException("金额格式无效"); }
        if(amount.signum()<=0 || amount.scale()>2 || amount.compareTo(new BigDecimal("99999999"))>0) throw new BizException("金额必须大于0、最多两位小数且不超过99999999"); return amount;
    }
}
