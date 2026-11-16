package com.community.common;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.community.entity.ResidentProfile;
import com.community.entity.SysUser;
import com.community.mapper.ResidentProfileMapper;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class ResidentViews {

    private ResidentViews() {
    }

    public static Map<String, Object> propertyRow(ResidentProfile profile, SysUser user, boolean fullContact) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("userId", profile.getUserId());
        row.put("username", user == null ? "" : user.getUsername());
        row.put("buildingOwner", profile.getBuildingOwner());
        row.put("buildingNo", profile.getBuildingNo());
        row.put("unit", profile.getUnit());
        row.put("roomNum", profile.getRoomNum());
        row.put("phone", fullContact ? profile.getPhone() : PrivacyUtils.maskPhone(profile.getPhone()));
        row.put("emergencyPhone", fullContact ? profile.getEmergencyPhone() : PrivacyUtils.maskPhone(profile.getEmergencyPhone()));
        row.put("email", fullContact ? profile.getEmail() : PrivacyUtils.maskEmail(profile.getEmail()));
        row.put("ownerName", profile.getOwnerName());
        row.put("checkInTime", profile.getCheckInTime());
        row.put("area", profile.getArea());
        row.put("houseId", profile.getHouseId());
        return row;
    }

    public static Map<String, Object> adminRow(ResidentProfile profile, SysUser user) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("userId", profile.getUserId());
        row.put("username", user == null ? "" : user.getUsername());
        row.put("ownerName", profile.getOwnerName());
        row.put("roomNum", profile.getRoomNum());
        row.put("buildingNo", profile.getBuildingNo());
        row.put("modifyQuota", profile.getModifyQuota());
        row.put("profileCompleted", profile.getProfileCompleted());
        return row;
    }

    public static Map<String, Object> selfRow(ResidentProfile profile) {
        Map<String, Object> map = new HashMap<>();
        map.put("buildingOwner", profile.getBuildingOwner());
        map.put("buildingNo", profile.getBuildingNo());
        map.put("unit", profile.getUnit());
        map.put("roomNum", profile.getRoomNum());
        map.put("phone", profile.getPhone());
        map.put("emergencyPhone", profile.getEmergencyPhone());
        map.put("email", profile.getEmail());
        map.put("checkInTime", profile.getCheckInTime());
        map.put("area", profile.getArea());
        map.put("ownerName", profile.getOwnerName());
        map.put("idCard", (profile.getModifyQuota() != null && profile.getModifyQuota() > 0)
                ? profile.getIdCard()
                : PrivacyUtils.maskIdCard(profile.getIdCard()));
        map.put("idCardMasked", PrivacyUtils.maskIdCard(profile.getIdCard()));
        map.put("modifyQuota", profile.getModifyQuota() == null ? 0 : profile.getModifyQuota());
        map.put("locked", profile.getModifyQuota() == null || profile.getModifyQuota() <= 0);
        map.put("houseId", profile.getHouseId());
        return map;
    }

    public static <T> void enrichNames(List<T> items, Function<T, Long> userIdFn,
                                       ResidentProfileMapper mapper,
                                       BiConsumer<T, String> name, BiConsumer<T, String> house) {
        if (items == null || items.isEmpty()) {
            return;
        }
        Map<Long, ResidentProfile> profiles = mapByUserIds(mapper,
                items.stream().map(userIdFn).collect(Collectors.toSet()));
        for (T item : items) {
            ResidentProfile profile = profiles.get(userIdFn.apply(item));
            if (profile != null) {
                name.accept(item, profile.getOwnerName());
                house.accept(item, profile.houseLabel());
            }
        }
    }

    private static Map<Long, ResidentProfile> mapByUserIds(ResidentProfileMapper mapper, Set<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<ResidentProfile> profiles = mapper.selectList(
                new LambdaQueryWrapper<ResidentProfile>().in(ResidentProfile::getUserId, userIds));
        if (profiles == null || profiles.isEmpty()) {
            return Collections.emptyMap();
        }
        return profiles.stream().collect(Collectors.toMap(ResidentProfile::getUserId, p -> p, (a, b) -> a));
    }
}
