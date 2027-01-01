package com.mark.nas.entity.BaiduOcr;

import com.google.gson.annotations.SerializedName;
import lombok.Data;

import java.util.List;


@Data
public class OcrResponse {
    @SerializedName("words_result")
    private List<OcrWord> wordsResult;
}
