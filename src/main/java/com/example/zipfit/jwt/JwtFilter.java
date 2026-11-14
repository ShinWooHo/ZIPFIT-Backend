package com.example.zipfit.jwt;

import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.repository.UserRepository;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.List;

/**
 * 요청마다 액세스 토큰을 검사하는 필터 (컨트롤러보다 먼저 실행)
 * 1. Authorization: Bearer {토큰} 헤더가 없다면 -> 그냥 통과 (로그인 안 한 상태)
 * 2. 토큰이 맞다면 -> 이 요청은 회원 (USER/ADMIN)이라고 Spring Security에 등록
 * 3. 토큰이 틀리거나 만료면 -> 등록하지 않고 이유만 적어 둠
 *      -> 로그인이 필요한 주소면 SecurityErrorResponder가 그 이유로 401 응답
 * 필터에서 예외를 던지면 GlobalExceptionHandler가 못 잡아서, 여기서는 던지지 않음
 *
 */
@Component
@RequiredArgsConstructor
public class JwtFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";
    /**
     * 토큰이 왜 실패하는지 SecurityErrorRssponder에 넘길 때 쓰는 이름
     */
    public static final String AUTH_ERROR_ATTRIBUTE = "authErrorCode";

    private final JwtProvider jwtProvider;
    private final UserRepository userRepository;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);

        /**
         * 탈퇴 등으로 회원이 없어졌으면 토큰이 살아있어도 막음
         */
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            String token = header.substring(BEARER_PREFIX.length());
            try {
                JwtProvider.AccessTokenInfo info = jwtProvider.parseAccessToken(token);

                if (userRepository.existsById(info.userId())) {
                    authenticate(info);
                } else {
                    request.setAttribute(AUTH_ERROR_ATTRIBUTE, ErrorCode.INVALID_ACCESS_TOKEN);
                }
            } catch (ExpiredJwtException e) {
                /**
                 * 만료: 프론트가 이 코드를 보고 /auth/refresh로 재발급 받음
                 */
                request.setAttribute(AUTH_ERROR_ATTRIBUTE, ErrorCode.EXPIRED_ACCESS_TOKEN);
            } catch (JwtException | IllegalArgumentException e) {
                /**
                 * 서명 틀림, 형식 이상, 내용 이상 등
                 */
                request.setAttribute(AUTH_ERROR_ATTRIBUTE, ErrorCode.INVALID_ACCESS_TOKEN);
            }
        }
        filterChain.doFilter(request, response);
    }

    /**
     * Spring Security에 "로그인한 사용자"로 등록
     * principal(누구): 회원 번호 -> 컨트롤러에서 @AuthenticationPrincipal Long userId로 꺼냄
     * 권한: ROLE_USER / ROLE_ADMIN -> hasRole("ADMIN") 같은 검사에 사용
     */
    private void authenticate(JwtProvider.AccessTokenInfo info) {
        JwtPrincipal principal = new JwtPrincipal(info.userId(), info.role());
        List<SimpleGrantedAuthority> authorities = List.of(new SimpleGrantedAuthority("ROLE_" + info.role().name()));
        UsernamePasswordAuthenticationToken authenticationToken = new UsernamePasswordAuthenticationToken(principal, null, authorities);
        SecurityContextHolder.getContext().setAuthentication(authenticationToken);
    }
}
