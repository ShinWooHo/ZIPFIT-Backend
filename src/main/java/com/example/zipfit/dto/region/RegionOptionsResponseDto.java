package com.example.zipfit.dto.region;

import java.util.List;

public record RegionOptionsResponseDto(List<Group> groups) {

    public record Group(String name, List<Option> regions) {}

    public record Option(String name, List<String> children) {}
}