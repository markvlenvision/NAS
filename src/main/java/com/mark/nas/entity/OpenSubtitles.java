package com.mark.nas.entity;

import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class OpenSubtitles{
	private String baseUrl;
	private String password;
	private String apiKey;
	private String username;
}