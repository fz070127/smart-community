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
) COMMENT='超管用户表';

CREATE TABLE IF NOT EXISTS page_config (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    config_key VARCHAR(50),
    config_value VARCHAR(500)
) COMMENT='页面配置';

CREATE TABLE IF NOT EXISTS query_log (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT,
    username VARCHAR(50),
    role_code VARCHAR(30),
    ip VARCHAR(64),
    method VARCHAR(10),
    path VARCHAR(200),
    query_string VARCHAR(300),
    module VARCHAR(40),
    action VARCHAR(80),
    is_sensitive TINYINT DEFAULT 0,
    status INT,
    detail VARCHAR(200),
    user_agent VARCHAR(300),
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_query_log_time (create_time),
    INDEX idx_query_log_user (user_id)
) COMMENT='查询审计日志';
