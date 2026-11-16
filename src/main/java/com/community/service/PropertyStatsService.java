package com.community.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.community.common.Constants;
import com.community.entity.Complaint;
import com.community.entity.FeeBill;
import com.community.entity.Repair;
import com.community.entity.ResidentProfile;
import com.community.mapper.CommunityPostMapper;
import com.community.mapper.ResidentProfileMapper;
import com.baomidou.dynamic.datasource.annotation.DS;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.annotation.Resource;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

@Service
@DS("resident")
public class PropertyStatsService {

    @Resource
    private ResidentProfileMapper residentProfileMapper;
    @Resource
    private RepairService repairService;
    @Resource
    private ComplaintService complaintService;
    @Resource
    private FeeBillService feeBillService;
    @Resource
    private CommunityPostMapper communityPostMapper;
    @Resource private BusinessStore businessStore;

    public Map<String, Object> overview() {
        List<ResidentProfile> profiles=new ArrayList<>();
        for(Map<String,Object> h:businessStore.rows("SELECT h.area,h.building_no,MIN(m.approved_at) approved_at FROM house h JOIN house_membership m ON m.house_id=h.id AND m.community_id=h.community_id WHERE h.community_id=? AND h.status=1 AND m.status=1 AND (m.expires_at IS NULL OR m.expires_at>NOW()) GROUP BY h.id,h.area,h.building_no",com.community.common.CommunityScope.require())) {
            ResidentProfile profile=new ResidentProfile();profile.setBuildingNo((String)h.get("buildingNo"));profile.setArea((java.math.BigDecimal)h.get("area"));
            if(h.get("approvedAt")!=null)profile.setCheckInTime(((LocalDateTime)h.get("approvedAt")).toLocalDate());profiles.add(profile);
        }
        List<Repair> repairs = repairService.list(new LambdaQueryWrapper<Repair>()
                .select(Repair::getStatus, Repair::getCreateTime, Repair::getEvaluate));
        List<Complaint> complaints = complaintService.list(new LambdaQueryWrapper<Complaint>()
                .select(Complaint::getStatus, Complaint::getCreateTime));
        List<FeeBill> bills = feeBillService.list(new LambdaQueryWrapper<FeeBill>()
                .select(FeeBill::getPayStatus));

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("households", businessStore.count("SELECT COUNT(DISTINCT house_id) FROM house_membership WHERE community_id=? AND status=1 AND (expires_at IS NULL OR expires_at>NOW())",com.community.common.CommunityScope.require()));
        data.put("repairs", repairs.size());
        data.put("complaints", complaints.size());
        data.put("bills", bills.size());
        data.put("posts", communityPostMapper.selectCount(null));
        data.put("buildings", countBy(profiles, this::buildingKey));
        data.put("houseTypes", countBy(profiles, this::areaType));
        data.put("checkInYears", countBy(profiles, this::checkInYear));
        data.put("repairStatus", statusCounts(repairs, Repair::getStatus));
        data.put("complaintStatus", statusCounts(complaints, Complaint::getStatus));
        data.put("billStatus", billSeries(bills));
        data.put("monthlyVolume", monthlyVolume(repairs, complaints));
        data.put("satisfaction", satisfaction(repairs, complaints));
        return data;
    }

    private List<Map<String, Object>> countBy(List<ResidentProfile> profiles, Function<ResidentProfile, String> keyFn) {
        Map<String, Integer> map = new LinkedHashMap<>();
        for (ResidentProfile profile : profiles) {
            String key = keyFn.apply(profile);
            map.put(key, map.getOrDefault(key, 0) + 1);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        map.forEach((name, value) -> rows.add(item(name, value)));
        return rows;
    }

    private String buildingKey(ResidentProfile profile) {
        return StringUtils.hasText(profile.getBuildingNo()) ? profile.getBuildingNo() : "未填写楼号";
    }

    private String areaType(ResidentProfile profile) {
        if (profile.getArea() == null) {
            return "未填写面积";
        }
        double area = profile.getArea().doubleValue();
        if (area < 80) {
            return "小户型";
        }
        if (area <= 120) {
            return "中户型";
        }
        return "大户型";
    }

    private String checkInYear(ResidentProfile profile) {
        LocalDate time = profile.getCheckInTime();
        return time == null ? "未填写" : String.valueOf(time.getYear());
    }

    private <T> List<Map<String, Object>> statusCounts(List<T> list, Function<T, Integer> statusFn) {
        int pending = 0, accepted = 0, done = 0;
        for (T item : list) {
            Integer status = statusFn.apply(item);
            if (Constants.is(status, Constants.STATUS_DONE)) {
                done++;
            } else if (Constants.is(status, Constants.STATUS_ACCEPTED)) {
                accepted++;
            } else {
                pending++;
            }
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(item("未受理", pending));
        rows.add(item("已受理", accepted));
        rows.add(item("已完成", done));
        return rows;
    }

    private List<Map<String, Object>> billSeries(List<FeeBill> bills) {
        int unpaid = 0, paid = 0;
        for (FeeBill bill : bills) {
            if (Constants.is(bill.getPayStatus(), Constants.PAY_PAID)) {
                paid++;
            } else {
                unpaid++;
            }
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(item("未支付", unpaid));
        rows.add(item("已支付", paid));
        return rows;
    }

    private List<Map<String, Object>> monthlyVolume(List<Repair> repairs, List<Complaint> complaints) {
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM");
        Map<String, Integer> map = new LinkedHashMap<>();
        YearMonth now = YearMonth.now();
        for (int i = 5; i >= 0; i--) {
            map.put(now.minusMonths(i).format(fmt), 0);
        }
        for (Repair repair : repairs) {
            addMonth(map, repair.getCreateTime(), fmt);
        }
        for (Complaint complaint : complaints) {
            addMonth(map, complaint.getCreateTime(), fmt);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        map.forEach((name, value) -> rows.add(item(name, value)));
        return rows;
    }

    private void addMonth(Map<String, Integer> map, LocalDateTime time, DateTimeFormatter fmt) {
        if (time == null) {
            return;
        }
        String key = YearMonth.from(time).format(fmt);
        if (map.containsKey(key)) {
            map.put(key, map.get(key) + 1);
        }
    }

    private Map<String, Object> satisfaction(List<Repair> repairs, List<Complaint> complaints) {
        int[] stars = new int[5];
        int rated = 0;
        int sum = 0;
        int repairDone = 0;
        for (Repair repair : repairs) {
            if (Constants.is(repair.getStatus(), Constants.STATUS_DONE)) {
                repairDone++;
            }
            Integer score = parseScore(repair.getEvaluate());
            if (score != null) {
                stars[score - 1]++;
                rated++;
                sum += score;
            }
        }
        int complaintDone = 0;
        for (Complaint complaint : complaints) {
            if (Constants.is(complaint.getStatus(), Constants.STATUS_DONE)) {
                complaintDone++;
            }
        }
        double repairRate = repairs.isEmpty() ? 0 : repairDone * 100.0 / repairs.size();
        double complaintRate = complaints.isEmpty() ? 0 : complaintDone * 100.0 / complaints.size();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("avgScore", rated == 0 ? 0 : Math.round(sum * 10.0 / rated) / 10.0);
        map.put("ratedCount", rated);
        map.put("repairDoneRate", Math.round(repairRate));
        map.put("complaintDoneRate", Math.round(complaintRate));
        List<Map<String, Object>> dist = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            dist.add(item((i + 1) + "分", stars[i]));
        }
        map.put("scoreDist", dist);
        return map;
    }

    private Integer parseScore(String evaluate) {
        if (!StringUtils.hasText(evaluate)) {
            return null;
        }
        try {
            int score = Integer.parseInt(evaluate.trim());
            return score >= 1 && score <= 5 ? score : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Map<String, Object> item(String name, int value) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("name", name);
        row.put("value", value);
        return row;
    }
}
