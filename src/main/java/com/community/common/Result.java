package com.community.common;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "统一返回体。code=200 表示成功，data 为业务数据")
public class Result<T> {
    @Schema(description = "状态码，200 成功，401 未登录，403 无权限，429 限流")
    private Integer code;
    @Schema(description = "提示信息")
    private String msg;
    @Schema(description = "业务数据")
    private T data;

    public static <T> Result<T> success(T data){
        Result<T> r = new Result<>();
        r.setCode(200);
        r.setMsg("操作成功");
        r.setData(data);
        return r;
    }
    public static <T> Result<T> fail(String msg){
        return fail(500, msg);
    }

    public static <T> Result<T> fail(int code, String msg){
        Result<T> r = new Result<>();
        r.setCode(code);
        r.setMsg(msg);
        return r;
    }
}
