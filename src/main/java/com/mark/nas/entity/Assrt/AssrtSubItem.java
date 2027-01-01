package com.mark.nas.entity.Assrt;

import com.google.gson.TypeAdapter;
import com.google.gson.annotations.JsonAdapter;
import com.google.gson.annotations.SerializedName;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;
import lombok.Data;

import java.io.IOException;
import java.lang.reflect.Type;
import java.util.List;

@Data
public class AssrtSubItem {
    private Integer id;
    private Integer revision;
    private String filename;
    @SerializedName("native_name")
    private String nativeName;
    private String videoname;
    private String subtype;
    private String title;
    @SerializedName("release_site")
    private String releaseSite;
    @SerializedName("upload_time")
    private String uploadTime;
    private Long size;
    private String url;
    @SerializedName("view_count")
    private Integer viewCount;
    @SerializedName("down_count")
    private Integer downCount;
    @SerializedName("vote_score")
    private Integer voteScore;
    @SerializedName("vote_machine_translate")
    private Object voteMachineTranslate;

    private AssrtLangInfo lang;
    private AssrtProducerInfo producer;

    /**
     * 兼容 PHP 空数组返回 {} 的情况：
     * 数组 -> 正常解析为 List<AssrtSubFile>
     * 对象({}) / null -> 安全返回空集合
     */
    @JsonAdapter(SafeFileListAdapter.class)
    private List<AssrtSubFile> filelist;

    public static class SafeFileListAdapter extends TypeAdapter<List<AssrtSubFile>> {
        private static final Type LIST_TYPE = new TypeToken<List<AssrtSubFile>>() {}.getType();

        @Override
        public void write(JsonWriter out, List<AssrtSubFile> value) throws IOException {
            new com.google.gson.Gson().toJson(value, LIST_TYPE, out);
        }

        @Override
        public List<AssrtSubFile> read(JsonReader in) throws IOException {
            if (in.peek() == JsonToken.BEGIN_ARRAY) {
                return new com.google.gson.Gson().fromJson(in, LIST_TYPE);
            }
            // 如果是 "{}" (BEGIN_OBJECT) 或其他非数组值，直接跳过当前节点并返回空列表
            in.skipValue();
            return List.of();
        }
    }
}