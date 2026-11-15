package com.example.zipfit.controller.input;

import com.example.zipfit.common.response.ApiResponse;
import com.example.zipfit.common.response.SuccessCode;
import com.example.zipfit.dto.input.response.BasicInputFieldResponse;
import com.example.zipfit.service.input.InputFieldService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class InputFieldController {

    private final InputFieldService inputFieldService;

    // GET /input-fields 요청을 처리
    @GetMapping("/input-fields")
    public ApiResponse<List<BasicInputFieldResponse>> getBasicInputFields() {

        // 기본 입력 항목 8개를 조회하고 공통 응답으로 반환
        return ApiResponse.success(
                SuccessCode.BASIC_INPUT_FIELDS_FETCHED,
                inputFieldService.getBasicInputFields()
        );
    }
}