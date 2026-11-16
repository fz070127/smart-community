package com.community.service;

import com.community.common.BizException;
import com.community.common.Ds;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import javax.annotation.Resource;
import java.sql.Statement;
import java.util.*;

/** New business tables live in the resident database; account databases remain unchanged. */
@Repository
public class BusinessStore {
    @Resource private JdbcTemplate jdbc;
    public List<Map<String,Object>> rows(String sql, Object... args) {
        return rowsIn(Ds.RESIDENT,sql,args);
    }
    public List<Map<String,Object>> rowsIn(String ds,String sql,Object...args) {
        return Ds.use(ds, () -> jdbc.query(sql, (rs, n) -> {
            Map<String,Object> row = new LinkedHashMap<>();
            for (int i=1;i<=rs.getMetaData().getColumnCount();i++) {
                String key = rs.getMetaData().getColumnLabel(i).toLowerCase(Locale.ROOT);
                StringBuilder name = new StringBuilder(); boolean upper = false;
                for(char ch:key.toCharArray()) { if(ch=='_') upper=true; else { name.append(upper?Character.toUpperCase(ch):ch); upper=false; } }
                Object value = rs.getObject(i);
                if(value instanceof java.sql.Timestamp) value=((java.sql.Timestamp)value).toLocalDateTime();
                if(value instanceof java.sql.Date) value=((java.sql.Date)value).toLocalDate();
                row.put(name.toString(), value);
            }
            return row;
        }, args));
    }
    public Map<String,Object> one(String sql,Object...args) {
        List<Map<String,Object>> rows=rows(sql,args);
        if(rows.isEmpty()) throw new BizException("记录不存在或无权访问");
        return rows.get(0);
    }
    public long count(String sql,Object...args) { return Ds.use(Ds.RESIDENT, () -> jdbc.queryForObject(sql,Long.class,args)); }
    public int update(String sql,Object...args) { return Ds.use(Ds.RESIDENT, () -> jdbc.update(sql,args)); }
    public int updateIn(String ds,String sql,Object...args) { return Ds.use(ds, () -> jdbc.update(sql,args)); }
    public long insert(String sql,Object...args) {
        return insertIn(Ds.RESIDENT,sql,args);
    }
    public long insertIn(String ds,String sql,Object...args) {
        return Ds.use(ds, () -> {
            GeneratedKeyHolder key=new GeneratedKeyHolder();
            jdbc.update(conn -> {
                java.sql.PreparedStatement st=conn.prepareStatement(sql,Statement.RETURN_GENERATED_KEYS);
                for(int i=0;i<args.length;i++) st.setObject(i+1,args[i]);
                return st;
            },key);
            return Objects.requireNonNull(key.getKey()).longValue();
        });
    }
    public static long id(Object value) {
        try { long n=Long.parseLong(String.valueOf(value)); if(n>0) return n; } catch(Exception ignored) {}
        throw new BizException("请选择有效记录");
    }
    public static String text(Map<String,Object> body,String key,int max) {
        Object value=body.get(key); String text=value==null?"":String.valueOf(value).trim();
        if(text.isEmpty()||text.length()>max) throw new BizException("请填写"+key+"（最多"+max+"字）");
        return text;
    }
    public Map<String,Object> page(String sql,String countSql,List<Object> args,int page,int size) {
        int current=Math.max(page,1),limit=Math.max(1,Math.min(size,100));
        List<Object> params=new ArrayList<>(args); params.add(limit); params.add((long)(current-1)*limit);
        Map<String,Object> result=new LinkedHashMap<>();
        result.put("records",rows(sql+" LIMIT ? OFFSET ?",params.toArray()));
        result.put("total",count(countSql,args.toArray())); result.put("current",current); result.put("size",limit);
        return result;
    }
}
