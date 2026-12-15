package com.teamflow.common.json;

import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

/** JSON 编解码：Outbox payload 与通知 payload 共用，避免各处重复配置 ObjectMapper。 */
@Component
public class JsonCodec {

    private final ObjectMapper mapper = JsonMapper.builder().build();

    public String write(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("JSON encode failed", ex);
        }
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> readMap(String json) {
        try {
            return mapper.readValue(json, Map.class);
        } catch (Exception ex) {
            throw new IllegalStateException("JSON decode failed", ex);
        }
    }

    /** 将任意对象归一化为 Map/List/标量树，供审计脱敏等通用结构处理。 */
    public Object normalize(Object value) {
        try {
            return mapper.readValue(mapper.writeValueAsString(value), Object.class);
        } catch (Exception ex) {
            throw new IllegalStateException("JSON normalize failed", ex);
        }
    }
}
