package com.community.service;
import com.community.common.*;
import com.community.entity.SysUser;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.util.Map;
@Service
public class AccountBusinessService {
    @Resource private SysUserService accounts;
    @Resource private BusinessEventService events;
    @Resource private SmsCodeService smsCodeService;
    public void password(Map<String,Object> body) {
        LoginUser login=UserContext.require(); String old=BusinessStore.text(body,"oldPassword",32),next=BusinessStore.text(body,"password",32);ProfileRules.requireAccount("passwordchange",next);
        if(Constants.ROLE_RESIDENT_CODE.equals(login.getRoleCode())){
            // 住户改密在旧密码之外再要一次短信验证码；管理员与物业沿用旧密码校验
            Object rawCode=body.get("code");
            smsCodeService.verifyRequiredForUser(SmsScene.PASSWORD_CHANGE,login.getUserId(),rawCode==null?null:String.valueOf(rawCode).trim());
        }
        Ds.run(Ds.ofRole(login.getRoleCode()),()->{
            SysUser user=accounts.getById(login.getUserId());if(!accounts.matchesPassword(old,user.getPassword()))throw new BizException("原密码不正确");
            if(old.equals(next))throw new BizException("新密码不能与原密码相同");SysUser patch=new SysUser();patch.setId(user.getId());patch.setPassword(next);patch.setAuthVersion((user.getAuthVersion()==null?0:user.getAuthVersion())+1);accounts.updateById(patch);
        });
        events.auditAt(CommunityScope.communityId(),"本人修改密码","ACCOUNT",login.getUserId(),"密码已更新，旧登录凭证失效");
    }
    public void residentStatus(long id,int status) {
        Authz.requireAdmin();if(status!=0&&status!=1)throw new BizException("状态无效");
        Ds.run(Ds.RESIDENT,()->{SysUser user=accounts.getById(id);if(user==null||!Constants.roleIs(user.getRoleId(),Constants.ROLE_RESIDENT))throw new BizException("住户账号不存在");SysUser patch=new SysUser();patch.setId(id);patch.setStatus(status);patch.setAuthVersion((user.getAuthVersion()==null?0:user.getAuthVersion())+1);accounts.updateById(patch);});
        events.auditAt(CommunityScope.communityId(),"住户状态变更","ACCOUNT",id,status==1?"恢复账号":"停用账号");
    }
    public void resetResident(long id,Map<String,Object> body) {
        Authz.requireAdmin();String password=BusinessStore.text(body,"password",32);ProfileRules.requireAccount("resident-reset",password);
        Ds.run(Ds.RESIDENT,()->{SysUser user=accounts.getById(id);if(user==null||!Constants.roleIs(user.getRoleId(),Constants.ROLE_RESIDENT))throw new BizException("住户账号不存在");SysUser patch=new SysUser();patch.setId(id);patch.setPassword(password);patch.setAuthVersion((user.getAuthVersion()==null?0:user.getAuthVersion())+1);accounts.updateById(patch);});
        events.auditAt(CommunityScope.communityId(),"管理员重置密码","ACCOUNT",id,"重置住户密码，旧登录凭证失效");
    }
}
