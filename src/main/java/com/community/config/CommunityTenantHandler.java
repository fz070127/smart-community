package com.community.config;

import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.community.common.CommunityScope;
import com.community.common.UserContext;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import org.springframework.stereotype.Component;
import java.util.Set;

@Component
public class CommunityTenantHandler implements TenantLineHandler {
    private static final Set<String> SCOPED=Set.of("house","fee_bill","repair","complaint","notice","community_post","community_comment","post_like");
    public Expression getTenantId() { return new LongValue(CommunityScope.communityId()); }
    public String getTenantIdColumn() { return "community_id"; }
    public boolean ignoreTable(String table) {
        return UserContext.get()==null || !SCOPED.contains(table.replace("`", "").toLowerCase(java.util.Locale.ROOT));
    }
}
