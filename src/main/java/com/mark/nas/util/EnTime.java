//
// Source code recreated from a .class file by IntelliJ IDEA
// (powered by Fernflower decompiler)
//

package com.mark.nas.util;

import org.joda.time.DateTime;
import org.joda.time.format.DateTimeFormat;
import org.joda.time.format.DateTimeFormatter;

import java.io.Serializable;
import java.util.Date;

public final class EnTime implements Serializable {
    private static final long serialVersionUID = 1L;
    public static final String DEFAULT_FORMAT = "yyyy-MM-dd HH:mm:ss";
    public static final String TIGHT_FORMAT = "yyyyMMddHHmmss";
    public static final String TIME_FORMAT = "HH:mm:ss";
    public static final String DATE_FORMAT = "yyyy-MM-dd";
    public static final String MINUTE_FORMAT = "yyyy-MM-dd HH:mm";
    public static final String TIGHT_DATE_FORMAT = "yyyyMMdd";
    public static final String ISO8601 = "yyyy-MM-dd'T'HH:mm:ss+08:00";
    public static final String MIN_FORMAT = "yyyy-MM-dd HH:mm";
    public static final String FULL_FORMAT = "yyyy-MM-dd HH:mm:ss.SSS";
    public static final long DAY_MILLI = 86400000L;
    public static final long HOUR_MILLI = 3600000L;
    public static final long MINUTE_MILLI = 60000L;
    public static final long HALF_HOUR_MILLI = 1800000L;
    private long timestamp;

    public EnTime() {
        this(System.currentTimeMillis());
    }

    public EnTime(long timestamp) {
        this.timestamp = timestamp / 1000L * 1000L;
    }

    public EnTime(int year, int month, int day) {
        DateTime dateTime = new DateTime(year, month, day, 0, 0, 0, 0);
        this.timestamp = dateTime.getMillis() / 1000L * 1000L;
    }

    public EnTime(String time) {
        DateTimeFormatter timeFormat = DateTimeFormat.forPattern("yyyy-MM-dd HH:mm:ss");
        String[] splittedTime = time.split("\\.");
        if (splittedTime.length > 1) {
            time = splittedTime[0];
        }

        DateTime dateTime = DateTime.parse(time, timeFormat);
        this.timestamp = dateTime.getMillis();
    }

    public EnTime(Date date) {
        this.timestamp = date.getTime();
    }

    public EnTime(String time, String format) {
        DateTimeFormatter timeFormat = DateTimeFormat.forPattern(format);
        DateTime dateTime = DateTime.parse(time, timeFormat);
        this.timestamp = dateTime.getMillis();
    }

    public long getTimestamp() {
        return this.timestamp;
    }

    public int getYear() {
        DateTime dateTime = new DateTime(this.timestamp);
        return dateTime.getYear();
    }

    public int getMonth() {
        DateTime dateTime = new DateTime(this.timestamp);
        return dateTime.getMonthOfYear();
    }

    public int getDayOfYear() {
        DateTime dateTime = new DateTime(this.timestamp);
        return dateTime.getDayOfYear();
    }

    public int getDayOfMonth() {
        DateTime dateTime = new DateTime(this.timestamp);
        return dateTime.getDayOfMonth();
    }

    public int getDayOfWeek() {
        DateTime dateTime = new DateTime(this.timestamp);
        return dateTime.getDayOfWeek();
    }

    public int getHour() {
        DateTime dateTime = new DateTime(this.timestamp);
        return dateTime.getHourOfDay() % 12;
    }

    public int getHourOfDay() {
        DateTime dateTime = new DateTime(this.timestamp);
        return dateTime.getHourOfDay();
    }
    public int getMinute() {
        DateTime dateTime = new DateTime(this.timestamp);
        return dateTime.getMinuteOfDay();
    }

    public boolean eq(EnTime that) {
        return this.timestamp == that.timestamp;
    }

    public boolean le(EnTime that) {
        return this.timestamp <= that.timestamp;
    }

    public boolean lt(EnTime that) {
        return this.timestamp < that.timestamp;
    }

    public boolean ge(EnTime that) {
        return this.timestamp >= that.timestamp;
    }

    public boolean gt(EnTime that) {
        return this.timestamp > that.timestamp;
    }

    public EnTime toHourBegin() {
        DateTime dateTime = new DateTime(this.timestamp);
        DateTime newDateTime = new DateTime(dateTime.getYear(), dateTime.getMonthOfYear(), dateTime.getDayOfMonth(), dateTime.getHourOfDay(), 0, 0, 0);
        return new EnTime(newDateTime.getMillis());
    }

    public EnTime toHourEnd() {
        DateTime dateTime = new DateTime(this.timestamp);
        DateTime newDateTime = new DateTime(dateTime.getYear(), dateTime.getMonthOfYear(), dateTime.getDayOfMonth(), dateTime.getHourOfDay(), 59, 59, 0);
        return new EnTime(newDateTime.getMillis());
    }

    public EnTime toTodayBegin() {
        DateTime dateTime = new DateTime(this.timestamp);
        DateTime newDateTime = new DateTime(dateTime.getYear(), dateTime.getMonthOfYear(), dateTime.getDayOfMonth(), 0, 0, 0, 0);
        return new EnTime(newDateTime.getMillis());
    }

    public EnTime toTodayEnd() {
        DateTime dateTime = new DateTime(this.timestamp);
        DateTime newDateTime = new DateTime(dateTime.getYear(), dateTime.getMonthOfYear(), dateTime.getDayOfMonth(), 23, 59, 59, 0);
        return new EnTime(newDateTime.getMillis());
    }

    public EnTime toYesterdayBegin() {
        DateTime dateTime = new DateTime(this.timestamp);
        DateTime newDateTime = new DateTime(dateTime.getYear(), dateTime.getMonthOfYear(), dateTime.getDayOfMonth(), 0, 0, 0, 0);
        return new EnTime(newDateTime.minusDays(1).getMillis());
    }

    public EnTime toYesterdayEnd() {
        DateTime dateTime = new DateTime(this.timestamp);
        DateTime newDateTime = new DateTime(dateTime.getYear(), dateTime.getMonthOfYear(), dateTime.getDayOfMonth(), 23, 59, 59, 0);
        return new EnTime(newDateTime.minusDays(1).getMillis());
    }

    public EnTime toTomorrowBegin() {
        DateTime dateTime = new DateTime(this.timestamp);
        DateTime newDateTime = new DateTime(dateTime.getYear(), dateTime.getMonthOfYear(), dateTime.getDayOfMonth(), 0, 0, 0, 0);
        return new EnTime(newDateTime.plusDays(1).getMillis());
    }

    public EnTime toTomorrowEnd() {
        DateTime dateTime = new DateTime(this.timestamp);
        DateTime newDateTime = new DateTime(dateTime.getYear(), dateTime.getMonthOfYear(), dateTime.getDayOfMonth(), 23, 59, 59, 0);
        return new EnTime(newDateTime.plusDays(1).getMillis());
    }

    public EnTime toMonthBegin() {
        DateTime dateTime = new DateTime(this.timestamp);
        DateTime newDateTime = new DateTime(dateTime.getYear(), dateTime.getMonthOfYear(), 1, 0, 0, 0, 0);
        return new EnTime(newDateTime.getMillis());
    }

    public EnTime toMonthEnd() {
        DateTime dateTime = new DateTime(this.timestamp);
        DateTime newDateTime = new DateTime(dateTime.getYear(), dateTime.getMonthOfYear(), 1, 0, 0, 0, 0);
        return new EnTime(newDateTime.plusMonths(1).minusDays(1).getMillis());
    }

    public EnTime toYearBegin() {
        DateTime dateTime = new DateTime(this.timestamp);
        DateTime newDateTime = new DateTime(dateTime.getYear(), 1, 1, 0, 0, 0, 0);
        return new EnTime(newDateTime.getMillis());
    }

    public EnTime toLastMonth() {
        DateTime dateTime = new DateTime(this.timestamp);
        return new EnTime(dateTime.minusMonths(1).getMillis());
    }

    public EnTime toNextMonth() {
        DateTime dateTime = new DateTime(this.timestamp);
        return new EnTime(dateTime.plusMonths(1).getMillis());
    }

    public EnTime toLastYear() {
        DateTime dateTime = new DateTime(this.timestamp);
        return new EnTime(dateTime.minusYears(1).getMillis());
    }

    public EnTime toNextYear() {
        DateTime dateTime = new DateTime(this.timestamp);
        return new EnTime(dateTime.plusYears(1).getMillis());
    }

    public EnTime add(long duration) {
        return new EnTime(this.timestamp + duration);
    }

    public EnTime get8() {
        return new EnTime(this.timestamp + HOUR_MILLI * 8L);
    }

    public EnTime minus(long duration) {
        return new EnTime(this.timestamp - duration);
    }

    public EnTime adjust(long milliseconds) {
        return new EnTime(this.timestamp - this.timestamp % milliseconds);
    }

    public String format() {
        return (new DateTime(this.timestamp)).toString("yyyy-MM-dd HH:mm:ss");
    }

    public String format(String format) {
        return (new DateTime(this.timestamp)).toString(format);
    }

    public String getTime() {
        return (new DateTime(this.timestamp)).toString("HH:mm:ss");
    }

    public String getDate() {
        return (new DateTime(this.timestamp)).toString("yyyy-MM-dd");
    }


    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        } else if (obj == null) {
            return false;
        } else if (this.getClass() != obj.getClass()) {
            return false;
        } else {
            EnTime other = (EnTime) obj;
            return this.timestamp == other.timestamp;
        }
    }

    public static void main(String[] args) {
        EnTime enTime = new EnTime("2018-01-01 02:23:24");
        System.out.println(enTime.format());
        System.out.println(enTime.adjust(5L).format());
        System.out.println(enTime.adjust(5L).toTodayBegin().format());
        System.out.println(enTime.adjust(5L).toTodayEnd().format());
        System.out.println(enTime.adjust(5L).toTomorrowBegin().format());
        System.out.println(enTime.add(86400000L).adjust(5L).format());
        System.out.println(enTime.add(240000L).adjust(5L).format());
        System.out.println(enTime.toMonthBegin().format());
        System.out.println(enTime.toMonthEnd().format());
        System.out.println(enTime.toNextMonth().format());
        System.out.println(enTime.toLastMonth().format());
        System.out.println(enTime.toNextYear().format());
        System.out.println(enTime.toLastYear().format());
        System.out.println(enTime.getMonth());
        System.out.println(enTime.getDayOfMonth());
        System.out.println(enTime.getYear());
        System.out.println((new EnTime(2017, 5, 24)).format());
    }
}
