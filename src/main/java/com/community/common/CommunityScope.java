package com.community.common;

/** Request scope is populated only after checking current database authorizations. */
public final class CommunityScope {
    private static final ThreadLocal<Long> COMMUNITY = new ThreadLocal<>();
    private static final ThreadLocal<Long> HOUSE = new ThreadLocal<>();
    private CommunityScope() {}
    public static long communityId() { return COMMUNITY.get() == null ? 0L : COMMUNITY.get(); }
    public static Long houseId() { return HOUSE.get(); }
    public static void bind(long communityId, Long houseId) { COMMUNITY.set(communityId); HOUSE.set(houseId); }
    public static long require() {
        if (communityId() <= 0) throw BizException.forbidden("请选择已授权的小区");
        return communityId();
    }
    public static long requireHouse() {
        if (houseId() == null) throw BizException.forbidden("请先提交房屋认证申请并等待审核");
        return houseId();
    }
    public static void clear() { COMMUNITY.remove(); HOUSE.remove(); }
}
