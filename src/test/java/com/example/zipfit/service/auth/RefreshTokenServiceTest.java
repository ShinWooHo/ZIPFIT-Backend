package com.example.zipfit.service.auth;

import com.example.zipfit.entity.RefreshToken;
import com.example.zipfit.repository.auth.RefreshTokenRepository;
import com.example.zipfit.security.JwtProperties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.time.Duration;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatStream;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;


public class RefreshTokenServiceTest {

    private final RefreshTokenRepository refreshTokenRepository = mock(RefreshTokenRepository.class);
    private final JwtProperties properties = new JwtProperties("unsed", Duration.ofMinutes(30), Duration.ofDays(14));
    private final RefreshTokenService service = new RefreshTokenService(refreshTokenRepository, properties);

    @Test
    void 발급하면_원문은_돌려주고_DB에는_해시만_저장한다() {
        String raw = service.issue(7L);

        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(saved.capture());
        RefreshToken token = saved.getValue();

        assertThat(token.getUserId()).isEqualTo(7L);
        assertThat(token.getTokenHash()).isNotEqualTo(raw);
        assertThat(token.getTokenHash()).isEqualTo(RefreshTokenService.hash(raw));
        assertThat(token.getTokenHash()).hasSize(64);
        assertThat(token.getExpiresAt())
                .isAfter(LocalDateTime.now().plusDays(13))
                .isBefore(LocalDateTime.now().plusDays(15));
    }

    @Test
    void 발급할_때마다_다른_토큰이_나온다() {
        assertThat(service.issue(7L)).isNotEqualTo(service.issue(7L));
    }

    @Test
    void 같은_원문은_항상_같은_해시가_나온다() {
        assertThat(RefreshTokenService.hash("abc")).isEqualTo(RefreshTokenService.hash("abc"));
        assertThat(RefreshTokenService.hash("abc")).isNotEqualTo(RefreshTokenService.hash("abd"));
    }
}
