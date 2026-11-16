CREATE TABLE IF NOT EXISTS sys_user (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键id',
    username VARCHAR(50) NOT NULL COMMENT '登录账号',
    password VARCHAR(100) NOT NULL COMMENT '登录密码',
    real_name VARCHAR(20) COMMENT '真实姓名',
    phone VARCHAR(11) COMMENT '手机号',
    wx_openid VARCHAR(64) NULL COMMENT '微信小程序openid',
    role_id BIGINT COMMENT '角色id',
    status TINYINT DEFAULT 1 COMMENT '0禁用 1正常',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_sys_user_username (username),
    UNIQUE KEY uk_sys_user_wx_openid (wx_openid)
) COMMENT='住户用户表';

CREATE TABLE IF NOT EXISTS house (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    building_id BIGINT,
    unit VARCHAR(20),
    room_num VARCHAR(20),
    area DECIMAL(10,2),
    status TINYINT DEFAULT 1,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP
) COMMENT='房屋表';

CREATE TABLE IF NOT EXISTS resident_profile (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    house_id BIGINT,
    building_owner VARCHAR(50) COMMENT '住户姓名',
    building_no VARCHAR(30) COMMENT '楼号',
    unit VARCHAR(20),
    room_num VARCHAR(20),
    phone VARCHAR(20),
    emergency_phone VARCHAR(20),
    email VARCHAR(80),
    check_in_time DATE,
    area DECIMAL(10,2),
    owner_name VARCHAR(50),
    id_card VARCHAR(32),
    modify_quota INT DEFAULT 0,
    profile_completed TINYINT DEFAULT 0,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_resident_user (user_id)
) COMMENT='住户资料';

CREATE TABLE IF NOT EXISTS fee_bill (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    house_id BIGINT,
    fee_type VARCHAR(50),
    money DECIMAL(10,2),
    `year_month` VARCHAR(7),
    pay_status TINYINT DEFAULT 0,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP
) COMMENT='缴费账单';

CREATE TABLE IF NOT EXISTS repair (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT,
    house_id BIGINT,
    repair_type VARCHAR(50),
    description VARCHAR(500),
    img_url VARCHAR(500),
    status TINYINT DEFAULT 0,
    handler_user BIGINT,
    evaluate VARCHAR(200),
    feedback_img VARCHAR(500),
    feedback_text VARCHAR(500),
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    finish_time DATETIME
) COMMENT='报修';

CREATE TABLE IF NOT EXISTS complaint (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT,
    content VARCHAR(500),
    reply VARCHAR(500),
    status TINYINT DEFAULT 0,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP
) COMMENT='投诉';

CREATE TABLE IF NOT EXISTS community_post (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT,
    content VARCHAR(1000),
    like_count INT DEFAULT 0,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP
) COMMENT='住户交流帖';

CREATE TABLE IF NOT EXISTS community_comment (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    post_id BIGINT,
    user_id BIGINT,
    content VARCHAR(500),
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP
) COMMENT='交流评论';

CREATE TABLE IF NOT EXISTS post_like (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    post_id BIGINT,
    user_id BIGINT
) COMMENT='点赞';

CREATE TABLE IF NOT EXISTS page_config (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    config_key VARCHAR(50),
    config_value VARCHAR(500)
) COMMENT='页面配置';

CREATE TABLE IF NOT EXISTS sms_verify_code (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    phone VARCHAR(20) NOT NULL COMMENT '手机号',
    scene VARCHAR(32) NOT NULL COMMENT '业务场景，不同场景相互隔离',
    code_hash VARCHAR(64) NOT NULL COMMENT '验证码摘要，不存明文',
    tries INT DEFAULT 0 COMMENT '已校验失败次数',
    expire_at DATETIME NOT NULL COMMENT '过期时间',
    sent_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发送时间',
    request_ip VARCHAR(64) COMMENT '发送来源IP',
    user_id BIGINT NULL COMMENT '发送时绑定的账号，可为空',
    UNIQUE KEY uk_sms_code_phone_scene (phone, scene),
    KEY idx_sms_code_expire (expire_at)
) COMMENT='短信验证码：按手机号+场景唯一，校验成功后立即删除';
