package com.mark.nas.entity.Zimuku;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class DownloadPayload {

    public String fileName;
    public byte[] data;
}
