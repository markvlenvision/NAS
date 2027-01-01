package com.mark.nas.util;

import cn.hutool.core.util.StrUtil;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.Reader;
import java.lang.reflect.Type;
import java.util.Collections;
import java.util.Map;

public class JsonUtil {
    private static final Gson GSON = new Gson();

    public JsonUtil() {
    }

    public static <T> T fromJson(String json, Class<T> clazz) {
        return GSON.fromJson(json, clazz);
    }

    public static <T> T fromJson(String json, TypeToken<T> typeToken) {
        return GSON.fromJson(json, typeToken.getType());
    }

    public static <T> T fromJson(Reader json, Class<T> classOfT) {
        return GSON.fromJson(json, classOfT);
    }

    public static String toJson(Object object) {
        return GSON.toJson(object);
    }

    // JsonUtil.java
    public static <K, V> Map<K, V> fromJsonToMap(String json, Class<K> keyType, Class<V> valueType) {
        if (StrUtil.isBlank(json)) {
            return Collections.emptyMap();
        }
        Type mapType = TypeToken.getParameterized(Map.class, keyType, valueType).getType();
        Map<K, V> result = GSON.fromJson(json, mapType);
        return result == null ? Collections.emptyMap() : result;
    }

}
