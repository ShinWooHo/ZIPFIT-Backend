package com.example.zipfit.util;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 추가 정보의 금액(월소득·총자산·자동차 가액)을 암호화해서 DB에 저장하는 변환기
 * 엔티티 칸에 @Convert(converter = ProfileCryptoConverter.class)를 붙이면
 * 저장할 때 암호화, 읽을 때 복호화를 JPA가 자동으로 해 줌
 * 방식: AES-256-GCM. 같은 값이어도 저장할 때마다 다른 글자가 됨 (무작위 IV 사용)
 * DB에는 Base64(IV 12바이트 + 암호문) 글자로 저장
 * (VARCHAR(255) 안에 들어감)
 * 키는 코드에 적지 않고 환경변수 PROFILE_ENCRYPTION_KEY(32바이트를 Base64로 바꾼 값)로 받음
 * 키가 없어도 서버가 켜지고, 금액을 저장·조회할 때만 오류가 남 (다른 기능 개발은 계속할 수 있게)
 */
@Component
@Converter
public class ProfileCryptoConverter implements AttributeConverter<Long, String> {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    // GCM 권장 IV 길이
    private static final int IV_BYTES = 12;
    // 위·변조 확인용 태그 길이
    private static final int TAG_BITS = 128;
    private static final String WON_PREFIX = "KRW:";
    private static final SecureRandom RANDOM = new SecureRandom();

    // 환경변수가 없으면 null
    private final SecretKeySpec key;

    public ProfileCryptoConverter(@Value("${zipfit.crypto.profile-key:}") String base64Key) {
        if (base64Key == null || base64Key.isBlank()) {
            this.key = null;
            return;
        }
        byte[] keyBytes = Base64.getDecoder().decode(base64Key.trim());
        if (keyBytes.length != 32) {
            throw new IllegalStateException("PROFILE_ENCRYPTION_KEY는 32바이트 키를 Base64로 바꾼 값이어야 한다.");
        }
        this.key = new SecretKeySpec(keyBytes, "AES");
    }

    /**
     * 엔티티 값(Long) -> DB 글자(암호문). '모름'(null)은 그대로 null
     */
    @Override
    public String convertToDatabaseColumn(Long value) {
        if (value == null) {
            return null;
        }

        try {
            byte[] iv = new byte[IV_BYTES];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, requireKey(), new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal((WON_PREFIX + value).getBytes(StandardCharsets.UTF_8));
            byte[] ivAndEncrypted = ByteBuffer.allocate(IV_BYTES + encrypted.length).put(iv).put(encrypted).array();
            return Base64.getEncoder().encodeToString(ivAndEncrypted);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("추가 정보를 암호화하지 못했습니다.", e);
        }
    }

    /**
     * DB글자(암호문) -> 엔티티 값(Long). 빈 칸이면 null
     */
    @Override
    public Long convertToEntityAttribute(String dbData) {
        if (dbData == null || dbData.isBlank()) {
            return null;
        }
        try {
            byte[] ivAndEncrypted = Base64.getDecoder().decode(dbData);
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, requireKey(), new GCMParameterSpec(TAG_BITS, ivAndEncrypted, 0, IV_BYTES));
            byte[] plain = cipher.doFinal(ivAndEncrypted, IV_BYTES, ivAndEncrypted.length - IV_BYTES);
            String amount = new String(plain, StandardCharsets.UTF_8);
            if (amount.startsWith(WON_PREFIX)) {
                return Long.valueOf(amount.substring(WON_PREFIX.length()));
            }
            // 단위 표기가 없는 기존 프로필은 만원 단위로 저장되었다.
            return Math.multiplyExact(Long.parseLong(amount), 10_000L);
        } catch (GeneralSecurityException | IllegalArgumentException | ArithmeticException e) {
            // 키가 바뀌었거나 DB 값이 깨진 경우
            throw new IllegalStateException("추가 정보를 복호화하지 못했습니다. 암호화 키를 확인해 주세요.", e);
        }
    }

    private SecretKeySpec requireKey() {
        if (key == null) {
            throw new IllegalStateException("환경변수 PROFILE_ENCRYPTION_KEY가 없습니다. IntelliJ 실행 설정에 추가해 주세요.");
        }
        return key;
    }
}
