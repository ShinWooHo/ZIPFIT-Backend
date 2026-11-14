package com.example.zipfit.jwt;

import com.example.zipfit.constant.Role;

/**
 * "지금 요청을 보낸 사람" 정보
 * JwtFilter가 액세스 토큰을 풀어서 만들고 Spring Security에 넣어 둠
 * 컨트롤러에서 @AuthenticationPrinipal JwtPrincipal loginUser로 바로 꺼내 씀
 * 토큰에 들어 있는 값만 담아서, 요청마다 DB를 다시 조회하지 않아도 됨
 */
public record JwtPrincipal(Long userId, Role role) {

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
