package com.example.zipfit.service;

import com.example.zipfit.constant.CommonCode;
import com.example.zipfit.constant.MaritalStatus;
import com.example.zipfit.dto.common.CommonCodeDto;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import org.springframework.stereotype.Service;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 공통 코드 조회 (GET /common/code/{commTypCd}, API 42)
 * 코드 목록은 DB 표가 아닌 enum에 둠
 * 새 목록을 열 때는 아래 CODES에 한 줄만 추가
 */
@Service
public class CommonCodeService {

    // 공통 코드 종류(commTypCd) -> 그 목록의 enum 값들
    private static final Map<String, CommonCode[]> CODES = Map.of(
            "MARITAL_STATUS", MaritalStatus.values()
    );

    public List<CommonCodeDto> getCodes(String commTypCd) {
        CommonCode[] codes = CODES.get(commTypCd.toUpperCase(Locale.ROOT));
        if (codes == null) {
            throw new BusinessException(ErrorCode.COMMON_CODE_NOT_FOUND);
        }
        return Arrays.stream(codes)
                .map(code -> new CommonCodeDto(code.getCode(), code.getLabel()))
                .toList();
    }
}
