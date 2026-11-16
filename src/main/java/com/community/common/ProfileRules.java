package com.community.common;

import com.community.dto.RegisterRequest;
import org.springframework.util.StringUtils;

public final class ProfileRules {

    private ProfileRules() {
    }

    private static String requireUsername(String username) {
        if (!filled(username)) {
            throw new BizException("用户名不能为空");
        }
        String name = username.trim();
        if (name.length() < 3 || name.length() > 20) {
            throw new BizException("用户名需为 3 至 20 位");
        }
        return name;
    }

    public static void requireAccount(String username, String password) {
        requireUsername(username);
        if (!filled(password)) {
            throw new BizException("账号和密码不能为空");
        }
        if (password.length() < 6 || password.length() > 32) {
            throw new BizException("密码需为 6 至 32 位");
        }
    }

    public static void requirePersonal(RegisterRequest req) {
        if (req == null || !filled(req.getPhone()) || !filled(req.getEmergencyPhone())
                || !filled(req.getEmail()) || req.getCheckInTime() == null || req.getArea() == null
                || !filled(req.getOwnerName()) || !filled(req.getIdCard())) {
            throw new BizException("请完整填写个人信息");
        }
        if (!isHanName(req.getOwnerName())) {
            throw new BizException("房主姓名需为2至20个汉字");
        }
        if (!isDigitLen(req.getPhone(), 11) || !isDigitLen(req.getEmergencyPhone(), 11)) {
            throw new BizException("联系电话和紧急联系电话需为11位数字");
        }
        if (!isIdentityNumber(req.getIdCard())) {
            throw new BizException("身份证号需为18位，末位可为X");
        }
        if (!req.getEmail().contains("@")) {
            throw new BizException("请输入正确邮箱");
        }
    }

    public static void require(RegisterRequest req) {
        if (req == null || !filled(req.getBuildingOwner()) || !filled(req.getBuildingNo())
                || !filled(req.getUnit()) || !filled(req.getRoomNum())) {
            throw new BizException("请完整填写我的房间与个人信息后才能进入系统");
        }
        if (!isHanName(req.getBuildingOwner())) {
            throw new BizException("住户姓名需为2至20个汉字");
        }
        requirePersonal(req);
    }

    public static String requirePhone(String rawPhone) {
        if (!isDigitLen(rawPhone, 11)) {
            throw new BizException("请输入注册时填写的 11 位联系电话");
        }
        return rawPhone.trim();
    }

    public static boolean isHanName(String value) {
        return value != null && value.matches("^[\\u4e00-\\u9fa5]{2,20}$");
    }

    public static boolean isIdentityNumber(String value) {
        return value != null && value.matches("^(?:\\d{17}[\\dXx]|\\d{21})$");
    }

    public static boolean isDigitLen(String value, int len) {
        return value != null && value.matches("^\\d{" + len + "}$");
    }

    private static boolean filled(String value) {
        return StringUtils.hasText(value);
    }
}
