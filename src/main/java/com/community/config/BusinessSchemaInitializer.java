package com.community.config;

import com.community.common.Ds;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.stereotype.Component;
import javax.annotation.Resource;
import javax.sql.DataSource;
import java.sql.Connection;
import java.util.List;

/** Additive, versioned upgrade. It never drops existing business tables. */
@Component
@Order(2)
public class BusinessSchemaInitializer implements CommandLineRunner {
    @Resource private DataSource dataSource;
    @Resource private JdbcTemplate jdbc;
    private void column(String table,String name,String definition) {
        List<String> found=jdbc.query("SHOW COLUMNS FROM "+table+" LIKE ?",(rs,n)->rs.getString(1),name);
        if(found.isEmpty()) jdbc.execute("ALTER TABLE "+table+" ADD COLUMN "+name+" "+definition);
    }
    public void run(String...args) {
        Ds.run(Ds.RESIDENT,()->{
            Connection c=DataSourceUtils.getConnection(dataSource);
            try { ScriptUtils.executeSqlScript(c,new ClassPathResource("schema-business.sql")); }
            finally { DataSourceUtils.releaseConnection(c,dataSource); }
            for(String table:List.of("house","fee_bill","repair","complaint","community_post","community_comment","post_like"))
                column(table,"community_id","BIGINT NOT NULL DEFAULT 1");
            column("house","building_no","VARCHAR(30) NULL");
            column("house","address_key","VARCHAR(180) NULL");
            column("fee_bill","due_date","DATE NULL");
            column("fee_bill","billing_key","VARCHAR(180) NULL");
            column("repair","accepted_at","DATETIME NULL"); column("repair","confirmed_at","DATETIME NULL");
            column("repair","appointment_at","DATETIME NULL");
            column("complaint","house_id","BIGINT NULL"); column("complaint","category","VARCHAR(30) NOT NULL DEFAULT '其他'");
            column("complaint","attachments","VARCHAR(500) NOT NULL DEFAULT ''");
            column("complaint","handler_user","BIGINT NULL"); column("complaint","accepted_at","DATETIME NULL");
            column("complaint","finish_time","DATETIME NULL"); column("complaint","confirmed_at","DATETIME NULL");
            column("community_post","status","INT NOT NULL DEFAULT 1");
            column("community_comment","status","INT NOT NULL DEFAULT 1");
            jdbc.update("INSERT IGNORE INTO community_site(id,name,address) VALUES(1,'原有小区','请在小区管理中完善地址')");
            if(jdbc.queryForObject("SELECT COUNT(*) FROM business_migration WHERE version='multi-community-v1'",Integer.class)==0) {
                jdbc.update("UPDATE house h JOIN resident_profile p ON p.house_id=h.id SET h.building_no=p.building_no WHERE h.building_no IS NULL");
                jdbc.update("UPDATE house SET building_no=COALESCE(building_no,'未分楼栋'),unit=COALESCE(unit,''),room_num=COALESCE(room_num,CONCAT('历史房屋',id))");
                jdbc.update("INSERT IGNORE INTO building(community_id,name) SELECT DISTINCT community_id,building_no FROM house");
                jdbc.update("UPDATE house h JOIN building b ON b.community_id=h.community_id AND b.name=h.building_no SET h.building_id=b.id");
                // Keep duplicate legacy rows for traceability; bind active profiles to a canonical address.
                jdbc.update("UPDATE resident_profile p JOIN house h ON p.house_id=h.id JOIN (SELECT COALESCE(MIN(IF(status=1,id,NULL)),MIN(id)) id,community_id,building_no,unit,room_num FROM house GROUP BY community_id,building_no,unit,room_num) c ON c.community_id=h.community_id AND c.building_no=h.building_no AND c.unit=h.unit AND c.room_num=h.room_num SET p.house_id=c.id");
                jdbc.update("UPDATE house h JOIN (SELECT COALESCE(MIN(IF(status=1,id,NULL)),MIN(id)) id,community_id,building_no,unit,room_num FROM house GROUP BY community_id,building_no,unit,room_num) c ON c.community_id=h.community_id AND c.building_no=h.building_no AND c.unit=h.unit AND c.room_num=h.room_num SET h.address_key=IF(h.id=c.id,CONCAT(h.community_id,':',h.building_no,':',h.unit,':',h.room_num),NULL),h.status=IF(h.id=c.id,h.status,0)");
                for(String table:List.of("fee_bill","repair")) jdbc.update("UPDATE "+table+" x JOIN house h ON x.house_id=h.id JOIN house c ON c.address_key=CONCAT(h.community_id,':',h.building_no,':',h.unit,':',h.room_num) SET x.house_id=c.id");
                jdbc.update("INSERT IGNORE INTO house_membership(community_id,user_id,house_id,status,approved_at,reason) SELECT h.community_id,p.user_id,p.house_id,1,NOW(),'旧版本已认证资料迁移' FROM resident_profile p JOIN house h ON h.id=p.house_id WHERE p.profile_completed=1");
                jdbc.update("UPDATE complaint c JOIN resident_profile p ON p.user_id=c.user_id SET c.house_id=p.house_id");
                jdbc.update("UPDATE repair SET status=3 WHERE status=2");
                jdbc.update("UPDATE complaint SET status=3 WHERE status=2");
                jdbc.update("INSERT INTO business_migration(version) VALUES('multi-community-v1')");
            }
            index("house","uk_house_address","address_key"); index("fee_bill","uk_bill_key","billing_key");
        });
        Ds.run(Ds.PROPERTY,()->{
            column("notice","community_id","BIGINT NOT NULL DEFAULT 1"); column("notice","building_no","VARCHAR(30) NULL");
            column("notice","pinned","INT NOT NULL DEFAULT 0"); column("notice","expires_at","DATETIME NULL");
            column("property_grant","can_charge","INT NOT NULL DEFAULT 1"); column("property_grant","can_publish","INT NOT NULL DEFAULT 1");
            column("property_grant","can_view_resident","INT NULL"); column("property_grant","can_handle_work","INT NULL");
            jdbc.update("UPDATE property_grant SET can_view_resident=can_process_resident WHERE can_view_resident IS NULL");
            jdbc.update("UPDATE property_grant SET can_handle_work=can_process_resident WHERE can_handle_work IS NULL");
            jdbc.update("UPDATE property_grant SET account_password=NULL WHERE account_password IS NOT NULL");
            if(Ds.use(Ds.RESIDENT,()->jdbc.queryForObject("SELECT COUNT(*) FROM business_migration WHERE version='property-scope-v1'",Integer.class))==0) {
                List<Long> users=jdbc.query("SELECT id FROM sys_user WHERE role_id=2",(rs,n)->rs.getLong(1));
                Ds.run(Ds.RESIDENT,()->{ for(Long user:users) jdbc.update("INSERT IGNORE INTO property_scope VALUES(?,1)",user); jdbc.update("INSERT INTO business_migration(version) VALUES('property-scope-v1')"); });
            }
        });
        for(String ds:List.of(Ds.ADMIN,Ds.PROPERTY,Ds.RESIDENT)) Ds.run(ds,()->column("sys_user","auth_version","INT NOT NULL DEFAULT 0"));
    }
    private void index(String table,String name,String columns) {
        if(jdbc.query("SHOW INDEX FROM "+table+" WHERE Key_name=?",(rs,n)->rs.getString(3),name).isEmpty())
            jdbc.execute("CREATE UNIQUE INDEX "+name+" ON "+table+"("+columns+")");
    }
}
