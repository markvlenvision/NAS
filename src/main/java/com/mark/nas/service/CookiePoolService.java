package com.mark.nas.service;

import cn.hutool.http.HttpResponse;

import java.util.Map;

/**
 * 描述：按 host 复用的 Cookie 池
 * @author markvlenvision
 */
public interface CookiePoolService {

    void captureFromResponse(String host, HttpResponse resp);

    Map<String, String> getCookieMap(String host);

    String formatHeader(String host);

    void markValid(String host);

    void markNeedRefresh(String host);
}