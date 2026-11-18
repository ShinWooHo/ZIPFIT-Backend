package com.example.zipfit.service;

import com.example.zipfit.constant.JudgmentStatus;
import com.example.zipfit.domain.UserProfile;
import com.example.zipfit.dto.judgment.JudgmentSummary;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.JudgmentRepository;
import com.example.zipfit.repository.JudgmentRepository.NoticeSnapshot;
import com.example.zipfit.repository.JudgmentRepository.Rule;
import com.example.zipfit.repository.UserProfileRepository;
import com.example.zipfit.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
// 공고별 저장 결과의 유효성을 확인하고 필요하면 기본 판정을 수행한다.
public class JudgmentService {
    // 공고, 저장된 최종 결과, 공고 조건을 조회한다.
    private final JudgmentRepository judgmentRepository;
    // 기본 판정에 사용할 회원 프로필을 읽는다.
    private final UserProfileRepository profileRepository;
    // 프로필과 별도로 회원 계정의 혼인 상태를 읽는다.
    private final UserRepository userRepository;
    // 규칙 버전을 계산할 스냅샷을 JSON 바이트로 변환한다.
    private final JsonMapper jsonMapper;

    // 프로필과 공고 조건을 여러 번 조회해도 한 트랜잭션의 같은 스냅샷을 읽는다.
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<JudgmentSummary> findAll(long userId) {
        // 현재 프로필 버전을 읽어 저장된 최종 판정의 버전과 비교할 준비를 한다.
        String profileVersion = judgmentRepository.findProfileVersion(userId);
        // 버전 조회로 회원을 찾지 못하면 로그인 오류로 처리한다.
        if (profileVersion == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        // 기본 판정에 필요한 계정 정보를 조회한다.
        var user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        // 기본 정보를 아직 등록하지 않은 회원은 프로필 없이 판정한다.
        UserProfile profile = profileRepository.findById(userId).orElse(null);
        // 전체 공고에 로그인 회원의 저장 결과를 함께 조회한다.
        var notices = judgmentRepository.findNotices(userId);
        // 공고가 없으면 규칙 조회를 생략하고 빈 목록을 반환한다.
        if (notices.isEmpty()) {
            return List.of();
        }
        // 규칙을 한 번에 조회한 뒤 공고 번호로 묶는다.
        var rulesByNotice = judgmentRepository.findRules().stream().collect(Collectors.groupingBy(Rule::noticeId));

        // 공고마다 최종 결과의 재사용 여부를 결정하고 목록 응답을 만든다.
        return notices.stream().map(notice -> {
            // 공고에 연결된 규칙이 없으면 빈 규칙 목록을 사용한다.
            var rules = rulesByNotice.getOrDefault(notice.noticeId(), List.of());
            // 저장된 상태가 존재하고 프로필·규칙 버전이 모두 일치해야 최종 결과를 재사용한다.
            boolean useFinal = notice.savedStatus() != null
                    && profileVersion.equals(notice.profileVersion())
                    && rulesVersion(notice, rules).equals(notice.rulesVersion());
            // 유효한 최종 결과가 없으면 현재 회원 정보와 공고 조건으로 기본 판정한다.
            JudgmentStatus status = useFinal ? notice.savedStatus() : BasicJudgment.evaluate(notice, rules, user, profile);
            // 선택한 상태와 최종 결과 사용 여부를 함께 내려준다.
            return new JudgmentSummary(notice.noticeId(), notice.title(), status, useFinal);
        }).toList();
    }

    // 16번에서 결과를 저장할 때도 실제 판정에 사용한 규칙 스냅샷을 넘겨 이 버전을 계산해야 한다.
    String rulesVersion(NoticeSnapshot notice, List<Rule> rules) {
        try {
            // 판정 로직 버전, 나이 계산 기준일, 추출 상태와 정렬된 규칙을 해시 입력으로 묶는다.
            var snapshot = new CriteriaSnapshot(1, notice.noticeDate(), notice.extractStatus(), rules);
            // JSON 바이트를 SHA-256으로 해시하고 DB에 저장할 64자리 16진수 문자열로 변환한다.
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(jsonMapper.writeValueAsBytes(snapshot)));
        // 표준 SHA-256 알고리즘(데이터를 고정 길이의 ‘지문’으로 바꿔주는 해시 알고리즘)
            // 을 사용할 수 없으면 실행 환경 오류로 처리한다.
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    // 규칙 버전 계산에 포함할 데이터를 직렬화하는 내부 자료형이다.
    private record CriteriaSnapshot(int evaluatorVersion, java.time.LocalDate noticeDate,
                                    String extractStatus, List<Rule> rules) {
    }
}
