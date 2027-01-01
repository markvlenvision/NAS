package com.mark.nas.entity.Assrt;

import lombok.Data;

/**
 * ASSRT API 通用顶层响应实体
 */
@Data
public class AssrtResponse {

    /** 状态码：0 为成功，非 0 为业务/系统错误 */
    private Integer status;

    /** 错误信息（status 非 0 时返回） */
    private String errmsg;

    /** 字幕相关业务数据（sub/search、sub/detail、sub/similar 返回） */
    private AssrtSubData sub;

    /** 用户配额相关数据（user/quota 返回） */
    private AssrtUserQuota user;
}