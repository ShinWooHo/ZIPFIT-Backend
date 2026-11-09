package com.example.zipfit.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.example.zipfit.entity.enums.Role;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.security.WeakKeyException;
import org.junit.jupiter.api.Test;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;

/**
 * JwtProvider 단위 테스트 (Spring·DB 없이 바로 실행)
 * 테스트마다 무작위 키를 새로 만들어 씀. 진짜 JWT_SECRET은 쓰지 않음
 */
public class JwtProviderTest {

    private static String randomKey(int bytes) {
        byte[] b = new byte[bytes];
        new SecureRandom().nextBytes(b);
        return Base64.getEncoder().encodeToString(b);
    }

    private static JwtProvider provider(String key, Duration validity) {
        return new JwtProvider(new JwtProperties(key, validity, Duration.ofDays(14)));
    }

    @Test
    void 만든_토큰을_검사하면_회원번호와_역할이_나온다() {
        JwtProvider jwt = provider(randomKey(32), Duration.ofMinutes(30));

        String token = jwt.createAccessToken(7L, Role.USER);
        JwtProvider.AccessTokenInfo info = jwt.parseAccessToken(token);

        assertThat(info.userId()).isEqualTo(7L);
        assertThat(info.role()).isEqualTo(Role.USER);
    }

    @Test
    void 만료된_토큰은_거부된다() {
        JwtProvider jwt = provider(randomKey(32), Duration.ofSeconds(-1));

        String token = jwt.createAccessToken(7L, Role.USER);

        assertThatThrownBy(() -> jwt.parseAccessToken(token))
                .isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void 다른_키로_만든_토큰은_거부된다() {
        JwtProvider mine = provider(randomKey(32), Duration.ofMinutes(30));
        JwtProvider other = provider(randomKey(32), Duration.ofMinutes(30));

        String forged = other.createAccessToken(7L, Role.ADMIN);

        assertThatThrownBy(() -> mine.parseAccessToken(forged))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void 내용을_바꾼_토큰은_거부된다() {
        JwtProvider jwt = provider(randomKey(32), Duration.ofMinutes(30));
        String token = jwt.createAccessToken(7L, Role.USER);

        String[] parts = token.split("[.]");
        char c = parts[1].charAt(5);
        parts[1] = parts[1].substring(0, 5) + (c == 'A' ? 'B' : 'A') + parts[1].substring(6);
        String tampered = String.join(".", parts);

        assertThatThrownBy(() -> jwt.parseAccessToken(tampered))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void 키가_32바이트보다_짧으면_만들_때부터_거부된다() {
        assertThatThrownBy(() -> provider(randomKey(16), Duration.ofMinutes(30)))
                .isInstanceOf(WeakKeyException.class);
    }
}
