package com.example.zipfit.repository;

import com.example.zipfit.domain.InputField;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    /**
     * ExtraQuestionService가 넘긴 공고 번호로 DB에서 추가 질문을 찾는다.
     * eligibility_rule은 공고에 적용할 조건, rule_field는 조건 코드와 입력 코드의 연결,
     * input_field는 질문 문구와 입력 방식의 정의다.
     *
     * 예를 들어 공고 123번의 검증된 청약통장 조건이 납입 횟수 입력 코드와 연결돼 있으면
     * 그 입력 코드의 질문 행을 가져온다. is_basic = FALSE로 기본 입력은 제외한다.
     * EXISTS는 질문에 연결된 조건이 하나라도 있는지 확인하므로 여러 조건이 같은 질문에
     * 연결돼도 질문 행은 한 번만 반환된다. 결과는 입력 코드 순서로 서비스에 돌아간다.
     *
     * nativeQuery는 아래 SQL을 그대로 실행한다는 뜻이다. @Param으로 받은 값이 :noticeId에 들어간다.
     */
    @Query(value = """
            SELECT input.*
            FROM input_field input
            WHERE input.is_basic = FALSE
              AND EXISTS (
                  SELECT 1
                  FROM eligibility_rule rule
                  JOIN rule_field field ON field.field_code = rule.field_code
                  WHERE rule.notice_id = :noticeId
                    AND rule.verified_yn = TRUE
                    AND field.input_code = input.input_code
              )
            ORDER BY input.input_code
            """, nativeQuery = true)
    // 조회 결과는 ExtraQuestionService의 findByNoticeId()로 돌아가고, 같은 서비스의 toResponse()로 이어진다.
    List<InputField> findExtraQuestionsByNoticeId(@Param("noticeId") long noticeId);
}
