package com.example.zipfit.controller;

import com.example.zipfit.constant.RegionCatalog;
import com.example.zipfit.constant.SuccessCode;
import com.example.zipfit.dto.ApiResponse;
import com.example.zipfit.dto.region.RegionOptionsResponseDto;
import com.example.zipfit.util.ResponseUtil;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RegionController {

    @GetMapping("/regions")
    public ResponseEntity<ApiResponse<RegionOptionsResponseDto>> getRegions() {
        return ResponseUtil.success(SuccessCode.REGIONS_FETCHED, RegionCatalog.options());
    }
}