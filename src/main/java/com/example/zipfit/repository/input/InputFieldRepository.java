package com.example.zipfit.repository.input;

import com.example.zipfit.entity.InputField;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

/**
 * input_field 조회를 담당하는 Spring Data JPA Repository.
 * JpaRepository의 String은 InputField 기본키인 input_code의 Java 타입이다.
 */
public interface InputFieldRepository extends JpaRepository<InputField, String> {
    // Spring Data JPA가 메서드 이름을 읽고 is_basic = TRUE와 input_code IN 조건을 만든다.
    // 결과의 순서는 서비스에서 화면 표시 순서에 맞춰 정렬한다.
    List<InputField> findByBasicTrueAndInputCodeIn(Collection<String> inputCodes);
}
