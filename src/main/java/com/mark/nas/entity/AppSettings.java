package com.mark.nas.entity;

import java.util.List;
import lombok.Data;

@Data
public class AppSettings {
	private Double cpuUsageValue;
	private String tvDir;
	private List<String> deleteText;
	private String downloadDir;
	private String movieDir;
}