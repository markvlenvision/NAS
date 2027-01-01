package com.mark.nas.entity.xunleiSubtitles;


import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
public class XunleiSubResponse {
    /** 字幕候选列表 */
    private List<XunleiSubItem> sublist;
}
