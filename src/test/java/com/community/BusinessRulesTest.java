package com.community;
import com.community.common.*;
import com.community.config.CommunityTenantHandler;
import com.community.service.BillingService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
class BusinessRulesTest {
    @AfterEach void clear() { UserContext.clear();CommunityScope.clear(); }
    @Test void completedOrdersCannotBeReopenedByProperty() {
        assertThrows(BizException.class,()->WorkOrderRules.handle(3,1));
        assertThrows(BizException.class,()->WorkOrderRules.handle(2,1));
    }
    @Test void cannotSkipAcceptanceOrResetPending() {
        assertThrows(BizException.class,()->WorkOrderRules.handle(0,2));
        assertThrows(BizException.class,()->WorkOrderRules.handle(1,0));
        assertDoesNotThrow(()->WorkOrderRules.handle(0,1));
        assertDoesNotThrow(()->WorkOrderRules.handle(1,2));
    }
    @Test void confirmationRequiresCompletedFeedback() {
        assertThrows(BizException.class,()->WorkOrderRules.confirm(0));
        assertThrows(BizException.class,()->WorkOrderRules.confirm(1));
        assertDoesNotThrow(()->WorkOrderRules.confirm(2));
    }
    @Test void moneyRejectsNegativeZeroAndFractionalCents() {
        assertThrows(BizException.class,()->BillingService.money("0"));
        assertThrows(BizException.class,()->BillingService.money("-1"));
        assertThrows(BizException.class,()->BillingService.money("0.001"));
        assertThrows(BizException.class,()->BillingService.money("NaN"));
        assertEquals(new BigDecimal("2.50"),BillingService.money("2.50"));
    }
    @Test void tenantFiltersFailClosedWithoutSelectedCommunity() {
        LoginUser user=new LoginUser();user.setUserId(1L);user.setRoleCode("PROPERTY");UserContext.set(user);
        CommunityTenantHandler handler=new CommunityTenantHandler();
        assertFalse(handler.ignoreTable("repair"));assertEquals("0",handler.getTenantId().toString());
        assertThrows(BizException.class,CommunityScope::require);
        CommunityScope.bind(12,21L);assertEquals("12",handler.getTenantId().toString());
    }
    @Test void personalAccountLookupIsNotTenantFiltered() {
        UserContext.set(new LoginUser());CommunityTenantHandler handler=new CommunityTenantHandler();
        assertTrue(handler.ignoreTable("sys_user"));assertTrue(handler.ignoreTable("resident_profile"));
        assertFalse(handler.ignoreTable("fee_bill"));assertFalse(handler.ignoreTable("community_comment"));
    }
    @Test void identityFormatAllowsXAndPreservesLegacyProfiles() {
        assertTrue(ProfileRules.isIdentityNumber("11010520000101001X"));
        assertTrue(ProfileRules.isIdentityNumber("123456789012345678901"));
        assertFalse(ProfileRules.isIdentityNumber("11010520000101001"));
    }
}
