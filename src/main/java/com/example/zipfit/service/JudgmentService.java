package com.example.zipfit.service;

import com.example.zipfit.domain.UserProfile;
import com.example.zipfit.dto.judgment.JudgmentSummary;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.JudgmentRepository;
import com.example.zipfit.repository.JudgmentRepository.Rule;
import com.example.zipfit.repository.UserProfileRepository;
import com.example.zipfit.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class JudgmentService {
    private final JudgmentRepository judgmentRepository;
    private final UserProfileRepository profileRepository;
    private final UserRepository userRepository;

    // 기본 정보와 공고 조건을 한 트랜잭션에서 읽고, 매 요청마다 목록을 다시 판정한다.
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<JudgmentSummary> findAll(long userId) {
        // 토큰에서 받은 회원 번호로 users를 조회한다. User에 가입 시 저장한 혼인 여부와 혼인일이 있다.
        var user = userRepository.findById(userId)
                // 회원이 삭제되어 조회 결과가 없으면 인증 오류를 반환한다.
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));

        // 같은 회원 번호로 user_profile을 조회한다. 미등록 상태는 null로 넘겨 조건별로 처리한다.
        UserProfile profile = profileRepository.findById(userId).orElse(null);
        // 판정할 공고와 각 공고의 모집공고일·검증 상태를 가져온다.
        var notices = judgmentRepository.findNotices();
        if (notices.isEmpty()) {
            // 판정할 공고가 없으면 빈 목록으로 응답한다.
            return List.of();
        }

        // 공고마다 별도 쿼리를 실행하지 않도록 규칙을 한 번에 읽고 공고 번호로 묶는다.
        var rulesByNotice = judgmentRepository.findRules().stream().collect(Collectors.groupingBy(Rule::noticeId));

        // 공고 한 건마다 규칙을 평가하고 응답 항목 한 건으로 변환한다.
        return notices.stream().map(notice -> {
            // 현재 공고의 규칙만 꺼낸다. 등록된 규칙이 없으면 빈 목록을 넘긴다.
            var rules = rulesByNotice.getOrDefault(notice.noticeId(), List.of());
            // profile은 가입 후 기본정보, user는 가입 시 혼인 정보다. 같은 공고 판정에 둘 다 전달한다.
            var status = BasicJudgment.evaluate(notice, rules, profile, user);
            // 판정 결과를 공고 번호 및 제목과 묶어 GET /judgments 응답에 담는다.
            return new JudgmentSummary(notice.noticeId(), notice.title(), status);
        }).toList();
    }
}
