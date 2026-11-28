package com.example.zipfit.dto.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 비밀번호 변경 요청 (PUT /users/me/password)
 * 현재 비밀번호를 같이 받아서 본인인지 한 번 더 확인함 (로그인된 화면을 남이 잠깐 써도 못 바꾸게)
 * 새 비밀번호 확인 칸은 화면에서만 비교하고 서버로는 안 보냄 (회원가입과 같은 방식)
 */
public record ChangePasswordRequestDto(
        @NotBlank(message = "현재 비밀번호를 입력해 주세요.")
        String currentPassword,

        @NotBlank(message = "새 비밀번호를 입력해 주세요.")
        @Size(min = 8, max = 64, message = "비밀번호는 8~64자로 입력해 주세요.")
        String newPassword
) {
}
