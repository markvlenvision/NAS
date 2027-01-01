package com.mark.nas.entity.Assrt;

import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.annotations.JsonAdapter;
import lombok.Data;

import java.lang.reflect.Type;
import java.util.Collections;
import java.util.List;

@Data
public class AssrtSubData {
    private String result;
    private String action;
    private String keyword;

    @JsonAdapter(SafeSubListDeserializer.class)
    private List<AssrtSubItem> subs;

    /**
     * 兼容 ASSRT（PHP）空结果返回 {} 的情况：
     * 数组 -> 正常解析；{} / null / 其它 -> 空集合
     */
    public static class SafeSubListDeserializer implements JsonDeserializer<List<AssrtSubItem>> {
        @Override
        public List<AssrtSubItem> deserialize(JsonElement json, Type typeOfT,
                                              JsonDeserializationContext ctx) {
            if (json == null || json.isJsonNull() || json.isJsonObject()) {
                return Collections.emptyList();
            }
            if (json.isJsonArray()) {
                return ctx.deserialize(json, typeOfT);
            }
            return Collections.emptyList();
        }
    }
}