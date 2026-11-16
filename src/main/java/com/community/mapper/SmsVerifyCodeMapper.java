package com.community.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.community.entity.SmsVerifyCode;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 短信验证码存储。该表不在多租户白名单内（验证码校验发生在登录之前，没有小区上下文），
 * 因此不会被租户拦截器追加 community_id 条件。
 */
@Mapper
public interface SmsVerifyCodeMapper extends BaseMapper<SmsVerifyCode> {

    /** 同一手机号同一场景只保留一条记录，重发即覆盖，旧验证码立刻失效。 */
    @Insert("insert into sms_verify_code(phone,scene,code_hash,tries,expire_at,sent_at,request_ip,user_id) "
            + "values(#{phone},#{scene},#{codeHash},0,#{expireAt},now(),#{requestIp},#{userId}) "
            + "on duplicate key update code_hash=#{codeHash},tries=0,expire_at=#{expireAt},sent_at=now(),"
            + "request_ip=#{requestIp},user_id=#{userId}")
    int upsert(SmsVerifyCode row);

    @Select("select * from sms_verify_code where phone=#{phone} and scene=#{scene} limit 1")
    SmsVerifyCode selectByPhoneAndScene(@Param("phone") String phone, @Param("scene") String scene);

    @Update("update sms_verify_code set tries=tries+1 where id=#{id}")
    int bumpTries(@Param("id") Long id);

    /**
     * 一次性消费：仅当摘要匹配时才删除，返回 1 表示本次请求成功占用了该验证码。
     * 并发下只有一个请求能拿到 1，天然避免同一验证码被重复使用。
     */
    @Delete("delete from sms_verify_code where phone=#{phone} and scene=#{scene} and code_hash=#{codeHash}")
    int consumeOnce(@Param("phone") String phone, @Param("scene") String scene, @Param("codeHash") String codeHash);

    @Delete("delete from sms_verify_code where expire_at < now()")
    int purgeExpired();
}
