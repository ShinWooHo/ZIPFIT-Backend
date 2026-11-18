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
        // 탈퇴한 계정의 토큰으로 들어온 요청은 거절한다. 혼인 정보는 읽지 않는다.
        if (!userRepository.existsById(userId)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }

        // 아직 기본 정보를 등록하지 않았다면 판정에 필요한 값이 없는 상태로 처리한다.
        UserProfile profile = profileRepository.findById(userId).orElse(null);
        var notices = judgmentRepository.findNotices();
        if (notices.isEmpty()) {
            return List.of();
        }

        // 공고마다 별도 쿼리를 실행하지 않도록 규칙을 한 번에 읽고 공고 번호로 묶는다.
        var rulesByNotice = judgmentRepository.findRules().stream().collect(Collectors.groupingBy(Rule::noticeId));

        return notices.stream().map(notice -> {
            var rules = rulesByNotice.getOrDefault(notice.noticeId(), List.of());
            var status = BasicJudgment.evaluate(notice, rules, profile);
            return new JudgmentSummary(notice.noticeId(), notice.title(), status);
        }).toList();
    }
}
