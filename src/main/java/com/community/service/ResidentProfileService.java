package com.community.service;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.community.common.BizException;
import com.community.common.ResidentViews;
import com.community.entity.ResidentProfile;
import com.community.entity.SysUser;
import com.community.mapper.ResidentProfileMapper;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@DS("resident")
public class ResidentProfileService {

    @Resource
    private ResidentProfileMapper residentProfileMapper;
    @Resource
    private SysUserService sysUserService;
    @Resource private BusinessStore businessStore;
    private boolean hasMembership(Long uid) { return businessStore.count("SELECT COUNT(*) FROM house_membership WHERE user_id=? AND community_id=? AND status=1 AND (expires_at IS NULL OR expires_at>NOW())",uid,com.community.common.CommunityScope.require())>0; }

    public ResidentProfile requireByUserId(Long userId) {
        ResidentProfile profile = residentProfileMapper.selectByUserId(userId);
        if (profile == null || !hasMembership(userId)) {
            throw new BizException("住户资料不存在");
        }
        return profile;
    }

    public List<Map<String, Object>> listAdminRows() {
        return listRows(ResidentViews::adminRow);
    }

    public List<Map<String, Object>> listPropertyRows(boolean fullContact) {
        return listRows((profile, user) -> ResidentViews.propertyRow(profile, user, fullContact));
    }

    public Map<String, Object> propertyDetail(Long userId) {
        ResidentProfile profile = residentProfileMapper.selectByUserId(userId);
        if (profile == null || !hasMembership(userId)) {
            throw new BizException("住户不存在");
        }
        return ResidentViews.propertyRow(forCurrentHouse(profile), sysUserService.getById(userId), true);
    }

    public void updateQuota(Long userId, Integer quota) {
        ResidentProfile profile = requireByUserId(userId);
        profile.setModifyQuota(quota == null ? 0 : quota);
        residentProfileMapper.updateById(profile);
    }

    public boolean houseExists(Long houseId) {
        return businessStore.count("SELECT COUNT(*) FROM house WHERE id=? AND community_id=? AND status=1",houseId,com.community.common.CommunityScope.require())>0;
    }

    public Map<Long, ResidentProfile> mapByHouseIds(Set<Long> houseIds) {
        if (houseIds == null || houseIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long,ResidentProfile> result=new java.util.HashMap<>();
        for(Long houseId:houseIds) {
            List<Map<String,Object>> members=businessStore.rows("SELECT user_id FROM house_membership WHERE house_id=? AND community_id=? AND status=1 AND (expires_at IS NULL OR expires_at>NOW()) ORDER BY CASE relation WHEN 'OWNER' THEN 0 ELSE 1 END,id",houseId,com.community.common.CommunityScope.require());
            if(!members.isEmpty()){ResidentProfile profile=residentProfileMapper.selectByUserId(BusinessStore.id(members.get(0).get("userId")));if(profile!=null){applyHouse(profile,businessStore.one("SELECT * FROM house WHERE id=? AND community_id=?",houseId,com.community.common.CommunityScope.require()));result.put(houseId,profile);}}
        }
        return result;
    }

    public <T> void enrichNames(List<T> items, Function<T, Long> userIdFn,
                                BiConsumer<T, String> name, BiConsumer<T, String> house) {
        ResidentViews.enrichNames(items, userIdFn, residentProfileMapper, name, house);
    }

    private ResidentProfile forCurrentHouse(ResidentProfile profile) {
        Map<String,Object> house=businessStore.one("SELECT h.* FROM house h JOIN house_membership m ON m.house_id=h.id WHERE m.user_id=? AND m.community_id=? AND m.status=1 AND (m.expires_at IS NULL OR m.expires_at>NOW()) ORDER BY m.id LIMIT 1",profile.getUserId(),com.community.common.CommunityScope.require());
        applyHouse(profile,house);return profile;
    }
    private void applyHouse(ResidentProfile profile,Map<String,Object> house) {
        profile.setHouseId(BusinessStore.id(house.get("id")));profile.setBuildingNo((String)house.get("buildingNo"));profile.setUnit((String)house.get("unit"));profile.setRoomNum((String)house.get("roomNum"));profile.setArea((java.math.BigDecimal)house.get("area"));
    }
    private List<Map<String, Object>> listRows(BiFunction<ResidentProfile, SysUser, Map<String, Object>> rowFn) {
        List<ResidentProfile> profiles = residentProfileMapper.selectList(null).stream().filter(p -> hasMembership(p.getUserId())).collect(Collectors.toList());
        Map<Long, SysUser> users = sysUserService.mapByIds(profiles.stream()
                .map(ResidentProfile::getUserId).collect(Collectors.toSet()));
        List<Map<String, Object>> rows = new ArrayList<>(profiles.size());
        for (ResidentProfile profile : profiles) {
            for(Map<String,Object> h:businessStore.rows("SELECT h.* FROM house h JOIN house_membership m ON m.house_id=h.id WHERE m.user_id=? AND m.community_id=? AND m.status=1 AND (m.expires_at IS NULL OR m.expires_at>NOW()) ORDER BY m.id",profile.getUserId(),com.community.common.CommunityScope.require())) {
                ResidentProfile copy=new ResidentProfile();org.springframework.beans.BeanUtils.copyProperties(profile,copy);applyHouse(copy,h);
                rows.add(rowFn.apply(copy, users.get(profile.getUserId())));
            }
        }
        return rows;
    }
}
