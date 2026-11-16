package com.community.common;

import com.fasterxml.jackson.databind.ObjectMapper;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

public final class HttpJson {

    private HttpJson() {
    }

    public static void write(HttpServletResponse response, ObjectMapper mapper, int code, String msg)
            throws IOException {
        if (code == 401 || code == 403 || code == 429) {
            response.setStatus(code);
        } else {
            response.setStatus(200);
        }
        response.setContentType("application/json;charset=UTF-8");
        mapper.writeValue(response.getWriter(), Result.fail(code, msg));
    }
}
