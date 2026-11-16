package com.community.service;
import com.community.common.*;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.util.*;
@Service
public class BusinessQueryService {
    @Resource private BusinessStore store;
    @Resource private BillingService billing;
    @Resource private HousingService housing;
    public Map<String,Object> page(String module,Map<String,String> filters) {
        long c=CommunityScope.require(); boolean resident=Constants.ROLE_RESIDENT_CODE.equals(UserContext.require().getRoleCode());
        String select,from,date,status,keyword,building="h.building_no";
        switch(module) {
            case "bills":
                if(resident) CommunityScope.requireHouse(); else billing.chargePermission();
                select="x.*,h.building_no,h.unit,h.room_num,(x.pay_status=0 AND x.due_date<CURDATE()) overdue"; from="fee_bill x JOIN house h ON h.id=x.house_id"; date="x.create_time";status="x.pay_status";keyword="x.fee_type"; break;
            case "repairs": case "complaints":
                if(resident) CommunityScope.requireHouse(); else Authz.requireHandleWork();
                select="x.*,h.building_no,h.unit,h.room_num,u.real_name resident_name";
                from=(module.equals("repairs")?"repair":"complaint")+" x LEFT JOIN house h ON h.id=x.house_id LEFT JOIN sys_user u ON u.id=x.user_id";
                date="x.create_time"; status="x.status"; keyword=module.equals("repairs")?"x.description":"x.content"; break;
            case "posts":
                if(resident) CommunityScope.requireHouse(); else Authz.requireProcessResident();
                select="x.*,u.real_name author_name"; from="community_post x LEFT JOIN sys_user u ON u.id=x.user_id";date="x.create_time";status="x.status";keyword="x.content";building=null; break;
            case "residents":
                if(Constants.ROLE_SUPER_ADMIN_CODE.equals(UserContext.require().getRoleCode())) Authz.requireAdmin(); else Authz.requireViewResident(); select="x.id membership_id,x.user_id,x.house_id,x.relation,x.status,x.expires_at,u.username,u.real_name,h.building_no,h.unit,h.room_num";
                from="house_membership x JOIN sys_user u ON u.id=x.user_id JOIN house h ON h.id=x.house_id";date="x.create_time";status="x.status";keyword="u.real_name";break;
            case "houses":
                housing.manager();select="x.*";from="house x";date="x.create_time";status="x.status";keyword="x.room_num";building="x.building_no";break;
            case "audit":
                housing.manager();select="x.*";from="business_audit x";date="x.create_time";status=null;keyword="x.detail";building=null;break;
            default: throw new BizException("查询模块无效");
        }
        String where=" WHERE x.community_id=?"; List<Object> args=new ArrayList<>(); args.add(c);
        if(resident) {
            if(module.equals("bills")) { where+=" AND x.house_id=?"; args.add(CommunityScope.requireHouse()); }
            if(module.equals("repairs")||module.equals("complaints")) { where+=" AND x.user_id=? AND x.house_id=?";args.add(UserContext.userId());args.add(CommunityScope.requireHouse()); }
            if(module.equals("posts")) where+=" AND x.status=1";
        }
        if(module.equals("houses")) where+=" AND x.address_key IS NOT NULL";
        if(status!=null&&filled(filters,"status")) { where+=" AND "+status+"=?";args.add(number(filters.get("status"))); }
        if(filled(filters,"keyword")) { where+=" AND "+keyword+" LIKE ?";args.add("%"+filters.get("keyword")+"%"); }
        if(building!=null&&filled(filters,"buildingNo")) { where+=" AND "+building+"=?";args.add(filters.get("buildingNo")); }
        for(String key:List.of("start","end")) if(filled(filters,key)) {
            java.time.LocalDate day;try { day=java.time.LocalDate.parse(filters.get(key)); }catch(Exception e){throw new BizException("日期格式无效");}
            where+=" AND "+date+(key.equals("start")?">=?":"<?");args.add(key.equals("start")?day.atStartOfDay():day.plusDays(1).atStartOfDay());
        }
        return store.page("SELECT "+select+" FROM "+from+where+" ORDER BY x.id DESC","SELECT COUNT(*) FROM "+from+where,args,number(filters.getOrDefault("page","1")),number(filters.getOrDefault("size","20")));
    }
    private boolean filled(Map<String,String> m,String key) { return m.get(key)!=null&&!m.get(key).isBlank(); }
    private int number(String value) { try{return Integer.parseInt(value);}catch(Exception e){throw new BizException("分页或状态参数无效");} }
    public Map<String,Object> overview(Map<String,String> filters) {
        housing.manager(); long c=CommunityScope.require(); Map<String,Object> data=new LinkedHashMap<>();
        data.put("residents",store.count("SELECT COUNT(DISTINCT user_id) FROM house_membership WHERE community_id=? AND status=1 AND (expires_at IS NULL OR expires_at>NOW())",c));
        data.put("houses",store.count("SELECT COUNT(*) FROM house WHERE community_id=? AND address_key IS NOT NULL AND status=1",c));
        data.put("occupiedHouses",store.count("SELECT COUNT(DISTINCT house_id) FROM house_membership WHERE community_id=? AND status=1 AND (expires_at IS NULL OR expires_at>NOW())",c));
        String date="";List<Object> args=new ArrayList<>();args.add(c);
        if(filled(filters,"start")){date+=" AND create_time>=?";args.add(java.time.LocalDate.parse(filters.get("start")).atStartOfDay());}
        if(filled(filters,"end")){date+=" AND create_time<?";args.add(java.time.LocalDate.parse(filters.get("end")).plusDays(1).atStartOfDay());}
        data.put("billing",store.one("SELECT COALESCE(SUM(b.money),0) receivable,COALESCE(SUM(p.amount),0) virtual_received,COALESCE(SUM(IF(b.pay_status=1 AND p.id IS NULL,b.money,0)),0) historical_paid,COALESCE(SUM(IF(b.pay_status=0,b.money,0)),0) unpaid,COALESCE(SUM(IF(b.pay_status=0 AND b.due_date<CURDATE(),b.money,0)),0) overdue FROM fee_bill b LEFT JOIN payment_record p ON p.bill_id=b.id AND p.community_id=b.community_id WHERE b.community_id=?"+date.replace("create_time","b.create_time"),args.toArray()));
        data.put("repairs",store.one("SELECT COUNT(*) total,COALESCE(SUM(status=3),0) closed,AVG(IF(status=3,TIMESTAMPDIFF(MINUTE,create_time,finish_time),NULL)) average_minutes,AVG(CASE WHEN evaluate REGEXP '^[1-5]$' THEN CAST(evaluate AS DECIMAL(3,1)) ELSE NULL END) average_score,COALESCE(SUM(evaluate REGEXP '^[1-5]$'),0) rated_count FROM repair WHERE community_id=?"+date,args.toArray()));
        data.put("complaints",store.one("SELECT COUNT(*) total,COALESCE(SUM(status=3),0) closed,AVG(IF(status=3,TIMESTAMPDIFF(MINUTE,create_time,finish_time),NULL)) average_minutes FROM complaint WHERE community_id=?"+date,args.toArray()));
        data.put("paymentMode","VIRTUAL");return data;
    }
    public String export(String module,Map<String,String> filters) {
        housing.manager(); if(!Set.of("residents","bills","repairs","complaints","audit").contains(module)) throw new BizException("导出模块无效");
        Map<String,String> query=new HashMap<>(filters);query.put("size","100");query.put("page","1");
        List<Map<String,Object>> rows=new ArrayList<>(); for(int p=1;p<=50;p++) {
            query.put("page",String.valueOf(p));Map<String,Object> result=page(module,query);
            @SuppressWarnings("unchecked") List<Map<String,Object>> items=(List<Map<String,Object>>)result.get("records");rows.addAll(items);if(items.size()<100)break;
        }
        if(rows.isEmpty()) return "\uFEFF无符合条件记录\r\n";
        List<String> keys=new ArrayList<>(rows.get(0).keySet()); StringBuilder csv=new StringBuilder("\uFEFF");csv.append(String.join(",",keys)).append("\r\n");
        for(Map<String,Object> row:rows){for(int i=0;i<keys.size();i++){if(i>0)csv.append(',');String v=String.valueOf(row.getOrDefault(keys.get(i),""));if(v.equals("null"))v="";if(v.matches("^[=+@\\-].*"))v="'"+v;csv.append('"').append(v.replace("\"","\"\"")).append('"');}csv.append("\r\n");}return csv.toString();
    }
}
