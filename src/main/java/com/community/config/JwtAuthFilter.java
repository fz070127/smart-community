package com.community.config;

import com.community.common.Ds;
import cn.hutool.jwt.JWT;
import com.community.common.BizException;
import com.community.common.Constants;
import com.community.common.HttpJson;
import com.community.common.JwtUtils;
import com.community.common.LoginUser;
import com.community.common.UserContext;
import com.community.common.CommunityScope;
import com.community.service.HousingService;
import com.community.entity.PropertyGrant;
import com.community.entity.SysUser;
import com.community.mapper.PropertyGrantMapper;
import com.community.service.SysUserService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.Set;
import javax.annotation.Resource;
import javax.servlet.FilterChain;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.ServletException;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final Set<String> WHITE = Set.of(
            "/api/admin/login", "/api/admin/site",
            "/api/property/login", "/api/property/site",
            "/api/resident/login", "/api/resident/register", "/api/resident/site",
            "/api/resident/login-by-code", "/api/resident/sms-code/send",
            "/api/resident/forgot/send", "/api/resident/forgot/reset",
            "/api/health", "/api/resident/catalog"
    );

    @Resource
    private JwtUtils jwtUtils;
    @Resource
    private SysUserService sysUserService;
    @Resource
    private PropertyGrantMapper propertyGrantMapper;
    @Resource
    private ObjectMapper objectMapper;
    @Resource private HousingService housingService;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !path.startsWith("/api/")
                || WHITE.contains(path)
                || path.startsWith("/api/front/")
                || path.startsWith("/api/mp/wx/")
                || "/api/mp/schema".equals(path)
                || "OPTIONS".equalsIgnoreCase(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        try {
            String header = request.getHeader(Constants.TOKEN_HEADER);
            if (!StringUtils.hasText(header) || !header.startsWith(Constants.TOKEN_PREFIX)) {
                write(response, 401, "请先登录");
                return;
            }
            String token = header.substring(Constants.TOKEN_PREFIX.length());
            JWT jwt = jwtUtils.parse(token);
            String roleCode = jwtUtils.roleCode(jwt);
            String path = request.getRequestURI();
            if (!roleMatchesPath(roleCode, path)) {
                write(response, 403, "请从对应系统登录");
                return;
            }
            Ds.run(Ds.ofRole(roleCode), () -> bindUser(jwtUtils.userId(jwt), roleCode));
            if (UserContext.get() != null) {
                SysUser account = Ds.use(Ds.ofRole(roleCode), () -> sysUserService.getById(jwtUtils.userId(jwt)));
                int version=account.getAuthVersion()==null?0:account.getAuthVersion();
                Object tokenVersion=jwt.getPayload("version");
                if (version != (tokenVersion==null?0:Integer.parseInt(String.valueOf(tokenVersion)))) throw BizException.unauthorized("密码已变更，请重新登录");
            }
            if (UserContext.get() == null) {
                write(response, 401, "账号不可用");
                return;
            }
            housingService.bind(UserContext.require(),request.getHeader("X-Community-Id"),request.getHeader("X-House-Id"));
            filterChain.doFilter(request, response);
        } catch (BizException e) {
            write(response, e.getCode(), e.getMessage());
        } catch (Exception e) {
            write(response, 401, "登录无效，请重新登录");
        } finally {
            CommunityScope.clear();
            UserContext.clear();
        }
    }

    private void bindUser(Long userId, String roleCode) {
        SysUser user = sysUserService.getById(userId);
        if (user == null || !Constants.on(user.getStatus()) || !roleCode.equals(Constants.roleCode(user.getRoleId()))) {
            return;
        }
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(user.getId());
        loginUser.setUsername(user.getUsername());
        loginUser.setRoleId(user.getRoleId());
        loginUser.setRoleCode(Constants.roleCode(user.getRoleId()));
        if (Constants.ROLE_PROPERTY_CODE.equals(loginUser.getRoleCode())) {
            PropertyGrant grant = propertyGrantMapper.selectByUserId(user.getId());
            if (grant != null) {
                loginUser.setCanProcessResident(Constants.on(grant.getCanProcessResident()));
                loginUser.setCanEditPage(Constants.on(grant.getCanEditPage()));
                loginUser.setCanCharge(Constants.on(grant.getCanCharge()));
                loginUser.setCanPublish(Constants.on(grant.getCanPublish()));
                loginUser.setCanViewResident(Constants.on(grant.getCanViewResident()));
                loginUser.setCanHandleWork(Constants.on(grant.getCanHandleWork()));
            }
        }
        UserContext.set(loginUser);
    }

    private boolean roleMatchesPath(String roleCode, String path) {
        if (path.startsWith("/api/upload")) {
            return true;
        }
        if (path.startsWith("/api/mp/")) {
            return Constants.ROLE_RESIDENT_CODE.equals(roleCode);
        }
        if (path.startsWith("/api/admin")) {
            return Constants.ROLE_SUPER_ADMIN_CODE.equals(roleCode);
        }
        if (path.startsWith("/api/property")) {
            return Constants.ROLE_PROPERTY_CODE.equals(roleCode);
        }
        return Constants.ROLE_RESIDENT_CODE.equals(roleCode);
    }

    private void write(HttpServletResponse response, int code, String msg) throws IOException {
        HttpJson.write(response, objectMapper, code, msg);
    }
}
