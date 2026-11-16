CREATE TABLE IF NOT EXISTS sys_user (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键id',
    username VARCHAR(50) NOT NULL COMMENT '登录账号',
    password VARCHAR(100) NOT NULL COMMENT '登录密码',
    real_name VARCHAR(20) COMMENT '真实姓名',
    phone VARCHAR(11) COMMENT '手机号',
    role_id BIGINT COMMENT '角色id',
    status TINYINT DEFAULT 1 COMMENT '0禁用 1正常',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_sys_user_username (username)
) COMMENT='物业用户表';

CREATE TABLE IF NOT EXISTS property_grant (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    can_process_resident TINYINT DEFAULT 0,
    can_edit_page TINYINT DEFAULT 0,
    account_password VARCHAR(64) COMMENT '超管可见的物业登录密码'
) COMMENT='物业授权';

CREATE TABLE IF NOT EXISTS notice (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    title VARCHAR(100),
    content TEXT,
    publish_user BIGINT,
    publish_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    status TINYINT DEFAULT 1
) COMMENT='通知公告';

CREATE TABLE IF NOT EXISTS page_config (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    config_key VARCHAR(50),
    config_value VARCHAR(500)
) COMMENT='页面配置';
