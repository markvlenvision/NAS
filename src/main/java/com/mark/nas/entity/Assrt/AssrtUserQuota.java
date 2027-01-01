package com.mark.nas.entity.Assrt;

import lombok.Data;

/**
 * ASSRT API 用户配额数据 (/v1/user/quota)
 */
@Data
public class AssrtUserQuota {
    private String result;
    private String action;
    /** 每分钟剩余可用请求次数 */
    private Integer quota;
}