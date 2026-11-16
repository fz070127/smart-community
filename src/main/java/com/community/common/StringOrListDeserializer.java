package com.community.common;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class StringOrListDeserializer extends JsonDeserializer<String> {

    @Override
    public String deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
        JsonToken token = p.currentToken();
        if (token == JsonToken.VALUE_NULL) {
            return null;
        }
        if (token == JsonToken.VALUE_STRING || token == JsonToken.VALUE_NUMBER_INT) {
            String value = p.getValueAsString();
            return StringUtils.hasText(value) ? value.trim() : null;
        }
        if (token == JsonToken.START_ARRAY) {
            List<String> parts = new ArrayList<>();
            while (p.nextToken() != JsonToken.END_ARRAY) {
                String value = p.getValueAsString();
                if (StringUtils.hasText(value)) {
                    parts.add(value.trim());
                }
            }
            return parts.isEmpty() ? null : String.join(",", parts);
        }
        return null;
    }
}
