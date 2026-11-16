package com.community.config;

import com.community.common.Ds;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import javax.annotation.Resource;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.stereotype.Component;

@Component
@Order(1)
public class SchemaInitializer implements CommandLineRunner {

    @Resource
    private DataSource dataSource;

    @Value("${community.db.legacy-url:}")
    private String legacyUrl;

    @Value("${community.db.username:root}")
    private String dbUser;

    @Value("${community.db.password:}")
    private String dbPassword;

    @Override
    public void run(String... args) {
        Ds.run(Ds.ADMIN, () -> exec("schema-admin.sql"));
        Ds.run(Ds.PROPERTY, () -> exec("schema-property.sql"));
        Ds.run(Ds.RESIDENT, () -> exec("schema-resident.sql"));
        Ds.run(Ds.ADMIN, this::ensureWxOpenid);
        Ds.run(Ds.PROPERTY, this::ensureWxOpenid);
        Ds.run(Ds.RESIDENT, this::ensureWxOpenid);
        migrateLegacy();
    }

    private void exec(String classpathSql) {
        try {
            Connection conn = DataSourceUtils.getConnection(dataSource);
            try {
                ScriptUtils.executeSqlScript(conn, new ClassPathResource(classpathSql));
            } finally {
                DataSourceUtils.releaseConnection(conn, dataSource);
            }
        } catch (Exception e) {
            throw new IllegalStateException("初始化数据库脚本失败: " + classpathSql, e);
        }
    }

    private void ensureWxOpenid() {
        Connection conn = DataSourceUtils.getConnection(dataSource);
        boolean exists = false;
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SHOW COLUMNS FROM sys_user LIKE 'wx_openid'")) {
            exists = rs.next();
        } catch (Exception e) {
            DataSourceUtils.releaseConnection(conn, dataSource);
            throw new IllegalStateException("检查微信字段失败", e);
        }
        if (exists) {
            DataSourceUtils.releaseConnection(conn, dataSource);
            return;
        }
        try (Statement st = conn.createStatement()) {
            st.executeUpdate("ALTER TABLE sys_user ADD COLUMN wx_openid VARCHAR(64) NULL COMMENT '微信小程序openid'");
            try {
                st.executeUpdate("ALTER TABLE sys_user ADD UNIQUE KEY uk_sys_user_wx_openid (wx_openid)");
            } catch (Exception ignored) {
            }
        } catch (Exception e) {
            throw new IllegalStateException("初始化微信字段失败", e);
        } finally {
            DataSourceUtils.releaseConnection(conn, dataSource);
        }
    }

    private void migrateLegacy() {
        if (legacyUrl == null || legacyUrl.isEmpty()) {
            return;
        }
        try (Connection legacy = DriverManager.getConnection(legacyUrl, dbUser, dbPassword);
             Statement st = legacy.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM sys_user")) {
            if (!rs.next() || rs.getInt(1) <= 0) {
                return;
            }
            boolean adminEmpty = Ds.use(Ds.ADMIN, this::userEmpty);
            boolean propertyEmpty = Ds.use(Ds.PROPERTY, this::userEmpty);
            boolean residentEmpty = Ds.use(Ds.RESIDENT, this::userEmpty);
            if (adminEmpty) {
                st.executeUpdate("INSERT IGNORE INTO smart_community_admin.sys_user SELECT * FROM `smart-community`.sys_user WHERE role_id = 1");
                st.executeUpdate("INSERT IGNORE INTO smart_community_admin.page_config SELECT * FROM `smart-community`.page_config");
                try {
                    st.executeUpdate("INSERT IGNORE INTO smart_community_admin.query_log SELECT * FROM `smart-community`.query_log");
                } catch (Exception ignored) {
                }
            }
            if (propertyEmpty) {
                st.executeUpdate("INSERT IGNORE INTO smart_community_property.sys_user SELECT * FROM `smart-community`.sys_user WHERE role_id = 2");
                st.executeUpdate("INSERT IGNORE INTO smart_community_property.property_grant SELECT * FROM `smart-community`.property_grant");
                st.executeUpdate("INSERT IGNORE INTO smart_community_property.notice SELECT * FROM `smart-community`.notice");
            }
            if (residentEmpty) {
                st.executeUpdate("INSERT IGNORE INTO smart_community_resident.sys_user SELECT * FROM `smart-community`.sys_user WHERE role_id = 3");
                st.executeUpdate("INSERT IGNORE INTO smart_community_resident.house SELECT * FROM `smart-community`.house");
                st.executeUpdate("INSERT IGNORE INTO smart_community_resident.resident_profile SELECT * FROM `smart-community`.resident_profile");
                st.executeUpdate("INSERT IGNORE INTO smart_community_resident.fee_bill SELECT * FROM `smart-community`.fee_bill");
                st.executeUpdate("INSERT IGNORE INTO smart_community_resident.repair SELECT * FROM `smart-community`.repair");
                st.executeUpdate("INSERT IGNORE INTO smart_community_resident.complaint SELECT * FROM `smart-community`.complaint");
                st.executeUpdate("INSERT IGNORE INTO smart_community_resident.community_post SELECT * FROM `smart-community`.community_post");
                st.executeUpdate("INSERT IGNORE INTO smart_community_resident.community_comment SELECT * FROM `smart-community`.community_comment");
                st.executeUpdate("INSERT IGNORE INTO smart_community_resident.post_like SELECT * FROM `smart-community`.post_like");
            }
        } catch (Exception ignored) {
        }
    }

    private boolean userEmpty() {
        try {
            Connection conn = DataSourceUtils.getConnection(dataSource);
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM sys_user")) {
                return !rs.next() || rs.getInt(1) <= 0;
            } finally {
                DataSourceUtils.releaseConnection(conn, dataSource);
            }
        } catch (Exception e) {
            return true;
        }
    }
}
