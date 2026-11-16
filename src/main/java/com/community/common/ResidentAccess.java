package com.community.common;

import com.community.entity.ResidentProfile;
import com.community.mapper.ResidentProfileMapper;

public final class ResidentAccess {

    private ResidentAccess() {
    }

    public static ResidentProfile requireCompleted(ResidentProfileMapper mapper) {
        LoginUser loginUser = Authz.requireResident();
        ResidentProfile profile = mapper.selectByUserId(loginUser.getUserId());
        if (profile == null) {
            throw new BizException("请先完善房间和个人信息");
        }
        profile.setHouseId(CommunityScope.requireHouse());
        profile.setProfileCompleted(1);
        return profile;
    }
}
