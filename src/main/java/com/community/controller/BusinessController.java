package com.community.controller;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.community.common.*;
import com.community.service.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import javax.annotation.Resource;
import java.time.LocalDate;
import java.util.*;
@RestController
@DS("resident")
@RequestMapping({"/api/admin/business","/api/property/business","/api/resident/business"})
public class BusinessController {
    @Resource private HousingService housing;
    @Resource private WorkOrderService work;
    @Resource private BillingService billing;
    @Resource private NoticeBusinessService notices;
    @Resource private CommunityModerationService moderation;
    @Resource private InspectionService inspections;
    @Resource private BusinessQueryService queries;
    @Resource private ResidentMessageService messages;
    @Resource private AccountBusinessService accounts;
    @Resource private SysUserService sysUsers;
    @Resource private BusinessStore store;
    @GetMapping("/context") public Result<?> context() {
        Map<String,Object> result=new LinkedHashMap<>();result.put("communities",housing.communities(UserContext.require()));result.put("communityId",CommunityScope.communityId());result.put("houseId",CommunityScope.houseId());result.put("catalog",housing.catalog());
        result.put("memberships",Constants.ROLE_RESIDENT_CODE.equals(UserContext.require().getRoleCode())?housing.memberships(false):List.of());result.put("paymentMode","VIRTUAL");
        result.put("canProcessResident",UserContext.require().isCanProcessResident());result.put("canViewResident",UserContext.require().isCanViewResident());result.put("canHandleWork",UserContext.require().isCanHandleWork());
        result.put("canCharge",UserContext.require().isCanCharge());result.put("canPublish",UserContext.require().isCanPublish());return Result.success(result);
    }
    @PostMapping("/communities") public Result<?> community(@RequestBody Map<String,Object> b){return Result.success(housing.saveCommunity(b));}
    @PostMapping("/property-scopes/{id}") public Result<?> scopes(@PathVariable long id,@RequestBody List<Long> ids) {
        Authz.requireAdmin();com.community.entity.SysUser user=Ds.use(Ds.PROPERTY,()->sysUsers.getById(id));if(user==null||!Constants.roleIs(user.getRoleId(),Constants.ROLE_PROPERTY))throw new BizException("物业账号不存在");housing.scopes(id,ids);return Result.success("管理范围已保存");
    }
    @GetMapping("/property-scopes/{id}") public Result<?> scopes(@PathVariable long id) {Authz.requireAdmin();return Result.success(store.rows("SELECT community_id FROM property_scope WHERE property_user_id=?",id));}
    @GetMapping("/houses") public Result<?> houses(){return Result.success(housing.houses());}
    @PostMapping("/houses") public Result<?> house(@RequestBody Map<String,Object> b){return Result.success(housing.saveHouse(b));}
    @GetMapping("/memberships") public Result<?> memberships(){return Result.success(housing.memberships(!Constants.ROLE_RESIDENT_CODE.equals(UserContext.require().getRoleCode())));}
    @PostMapping("/memberships") public Result<?> apply(@RequestBody Map<String,Object> b){return Result.success(housing.apply(Authz.requireResident().getUserId(),BusinessStore.id(b.get("houseId")),BusinessStore.text(b,"relation",20),WorkOrderService.date(b.get("expiresAt"))));}
    @PostMapping("/memberships/{id}/review") public Result<?> review(@PathVariable long id,@RequestBody Map<String,Object>b){housing.review(id,((Number)b.get("status")).intValue(),BusinessStore.text(b,"reason",500));return Result.success("审核结果已保存");}
    @PostMapping("/memberships/{id}/leave") public Result<?> leave(@PathVariable long id){housing.leave(id);return Result.success("房屋关系已终止");}
    @GetMapping("/page/{module}") public Result<?> page(@PathVariable String module,@RequestParam Map<String,String> filters){return Result.success(queries.page(module,filters));}
    @GetMapping("/overview") public Result<?> overview(@RequestParam Map<String,String> filters){return Result.success(queries.overview(filters));}
    @GetMapping(value="/export/{module}",produces="text/csv;charset=UTF-8") public ResponseEntity<String> export(@PathVariable String module,@RequestParam Map<String,String> filters){return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename="+module+".csv").body(queries.export(module,filters));}
    @PostMapping("/work/{kind}") public Result<?> create(@PathVariable String kind,@RequestBody Map<String,Object>b){return Result.success(work.create(kind,b));}
    @PostMapping("/work/{kind}/{id}/handle") public Result<?> handle(@PathVariable String kind,@PathVariable long id,@RequestBody Map<String,Object>b){work.handle(kind,id,b);return Result.success("处理记录已保存");}
    @PostMapping("/work/{kind}/{id}/confirm") public Result<?> confirm(@PathVariable String kind,@PathVariable long id,@RequestBody Map<String,Object>b){work.confirm(kind,id,Boolean.TRUE.equals(b.get("resolved")),WorkOrderService.optional(b,"reason",500));return Result.success("确认结果已保存");}
    @GetMapping("/work/{kind}/{id}/history") public Result<?> history(@PathVariable String kind,@PathVariable long id){return Result.success(work.history(kind,id));}
    @GetMapping("/fee-rules") public Result<?> rules(){return Result.success(billing.rules());}
    @PostMapping("/fee-rules") public Result<?> rule(@RequestBody Map<String,Object>b){return Result.success(billing.rule(b));}
    @PostMapping("/bill-preview") public Result<?> preview(@RequestBody Map<String,Object>b){return Result.success(billing.preview(BusinessStore.id(b.get("ruleId")),BusinessStore.text(b,"yearMonth",7),LocalDate.parse(BusinessStore.text(b,"dueDate",10))));}
    @PostMapping("/bill-generate") public Result<?> generate(@RequestBody Map<String,Object>b){return Result.success(billing.generate(BusinessStore.id(b.get("ruleId")),BusinessStore.text(b,"yearMonth",7),LocalDate.parse(BusinessStore.text(b,"dueDate",10))));}
    @PostMapping("/bills/{id}/pay") public Result<?> pay(@PathVariable long id){return Result.success(billing.pay(id));}
    @GetMapping("/payments") public Result<?> payments(){
        if(Constants.ROLE_RESIDENT_CODE.equals(UserContext.require().getRoleCode())) {Authz.requireResident();return Result.success(store.rows("SELECT p.* FROM payment_record p JOIN fee_bill b ON b.id=p.bill_id WHERE p.community_id=? AND b.house_id=? ORDER BY p.id DESC",CommunityScope.require(),CommunityScope.requireHouse()));}
        billing.chargePermission();return Result.success(store.rows("SELECT * FROM payment_record WHERE community_id=? ORDER BY id DESC",CommunityScope.require()));
    }
    @GetMapping("/notices") public Result<?> notices(){return Result.success(notices.list(Constants.ROLE_RESIDENT_CODE.equals(UserContext.require().getRoleCode())));}
    @PostMapping("/notices") public Result<?> notice(@RequestBody Map<String,Object>b){return Result.success(notices.save(b));}
    @PostMapping("/notices/{id}/read") public Result<?> noticeRead(@PathVariable long id){notices.read(id);return Result.success("已读");}
    @GetMapping("/messages") public Result<?> messages(){return Result.success(messages.messages());}
    @PostMapping("/messages/{id}/read") public Result<?> read(@PathVariable long id){messages.read(id);return Result.success("已读");}
    @DeleteMapping("/content/{kind}/{id}") public Result<?> remove(@PathVariable String kind,@PathVariable long id){moderation.remove(kind,id);return Result.success("已撤回");}
    @PostMapping("/content/{kind}/{id}/report") public Result<?> report(@PathVariable String kind,@PathVariable long id,@RequestBody Map<String,Object>b){moderation.report(kind,id,BusinessStore.text(b,"reason",500));return Result.success("举报已提交");}
    @GetMapping("/reports") public Result<?> reports(){return Result.success(moderation.reports());}
    @PostMapping("/reports/{id}/handle") public Result<?> reportHandle(@PathVariable long id,@RequestBody Map<String,Object>b){moderation.handle(id,Boolean.TRUE.equals(b.get("hide")),BusinessStore.text(b,"reason",500));return Result.success("举报已处理");}
    @GetMapping("/facilities") public Result<?> facilities(){return Result.success(inspections.facilities());}
    @PostMapping("/facilities") public Result<?> facility(@RequestBody Map<String,Object>b){return Result.success(inspections.facility(b));}
    @GetMapping("/inspections") public Result<?> tasks(){return Result.success(inspections.tasks());}
    @PostMapping("/inspections") public Result<?> task(@RequestBody Map<String,Object>b){return Result.success(inspections.task(b));}
    @PostMapping("/inspections/{id}/complete") public Result<?> inspection(@PathVariable long id,@RequestBody Map<String,Object>b){inspections.complete(id,b);return Result.success("巡检结果已保存");}
    @PostMapping("/password") public Result<?> password(@RequestBody Map<String,Object>b){accounts.password(b);return Result.success("密码已更新，请重新登录");}
    @PostMapping("/resident-status/{id}") public Result<?> residentStatus(@PathVariable long id,@RequestBody Map<String,Object>b){accounts.residentStatus(id,((Number)b.get("status")).intValue());return Result.success("账号状态已更新");}
    @PostMapping("/resident-password/{id}") public Result<?> residentPassword(@PathVariable long id,@RequestBody Map<String,Object>b){accounts.resetResident(id,b);return Result.success("住户密码已重置");}
}
