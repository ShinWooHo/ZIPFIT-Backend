package com.example.zipfit.dto.notice;

import java.util.List;

public record ShNoticeDetails(List<Schedule> schedules, List<Supply> supplies) {
    public record Schedule(String start, String end, String quote, int quotePage) {}
    public record Supply(String complexName, String location, String houseType, Integer supplyCount,
                         String quote, int quotePage) {}
}
