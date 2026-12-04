package com.example.zipfit.service;

import com.example.zipfit.domain.SupplyUnit;
import com.example.zipfit.dto.notice.NoticeRankRequestDto;
import com.example.zipfit.dto.notice.NoticeRankResponseDto;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.NoticeRankRepository;
import com.example.zipfit.repository.NoticeRankRepository.RankRule;
import com.example.zipfit.repository.NoticeRepository;
import com.example.zipfit.repository.SupplyUnitRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * 공고의 선정 순위 기준과 단지·주택형별 내 순위 조회.
 * 회원이 보낸 거주지와 납입 횟수는 계산에만 쓰고 저장하지 않는다.
 */
@Service
@RequiredArgsConstructor
public class NoticeRankService {
    private final NoticeRepository noticeRepository;
    private final SupplyUnitRepository supplyUnitRepository;
    private final NoticeRankRepository rankRepository;

    @Transactional(readOnly = true)
    public NoticeRankResponseDto getRanks(Long noticeId, NoticeRankRequestDto request) {
        if (!noticeRepository.existsById(noticeId)) {
            throw new BusinessException(ErrorCode.NOTICE_NOT_FOUND);
        }
        String residence = request == null || request.residence() == null || request.residence().isBlank()
                ? null : request.residence().strip();
        Integer subscriptionCount = request == null ? null : request.subscriptionCount();
        // 형식이 어긋난 거주지로 계산하면 엉뚱한 순위가 나와서(시·군·구를 못 찾아 맨 아래 순위로 감) 계산 전에 돌려보낸다
        if (residence != null && !ResidenceRegionMatcher.isComparable(residence)) {
            throw new BusinessException(ErrorCode.INVALID_RANK_RESIDENCE);
        }

        List<RankRule> rules = rankRepository.findByNoticeId(noticeId);
        List<RankRule> ranked = rules.stream().filter(rule -> rule.rankNo() != null).toList();
        RankRule marker = rules.stream()
                .filter(rule -> rule.rankNo() == null && !NoticeRankSchema.PRIOR.equals(rule.kind())).findFirst().orElse(null);
        // 이 공고의 순위보다 먼저 적용되는 다른 순위 체계(입주자격완화 순위 등)가 있으면 그 안내
        RankRule prior = rules.stream().filter(rule -> NoticeRankSchema.PRIOR.equals(rule.kind())).findFirst().orElse(null);

        String selection;
        String selectionText;
        if (!ranked.isEmpty()) {
            selection = "RANKED";
            selectionText = prior != null ? prior.text()
                    : "순위에 따라 입주자를 뽑는 공고입니다. 순위는 신청 자격이 아니라 당첨 우선순위입니다.";
        } else if (marker != null) {
            selection = marker.kind();
            selectionText = marker.text();
        } else {
            selection = "NOT_EXTRACTED";
            selectionText = "이 공고는 아직 순위 기준을 확인하지 않았습니다.";
        }

        List<NoticeRankResponseDto.Criterion> criteria = ranked.stream()
                .map(rule -> new NoticeRankResponseDto.Criterion(rule.complexName(), rule.segment(), rule.areaFrom(), rule.areaBelow(),
                        rule.rankNo(), rule.kind(), rule.regions(), rule.minCount(), rule.text(),
                        rule.quote(), rule.quotePage()))
                .toList();

        // 순위로 뽑지 않는 공고는 순위를 계산하지 않는다
        List<NoticeRankResponseDto.UnitRank> units = ranked.isEmpty() ? List.of()
                : unitRanks(noticeId, ranked, residence, subscriptionCount);

        // 근거 문구: 순위로 뽑지 않는 공고는 그 판단 근거, 순위 체계가 둘인 공고는 적용 순서가 적힌 문구
        RankRule quoted = ranked.isEmpty() ? marker : prior;
        return new NoticeRankResponseDto(noticeId, selection, selectionText,
                quoted == null ? null : quoted.quote(), quoted == null ? null : quoted.quotePage(), criteria, units);
    }

    // 내 순위 줄. 계층(청년, 신혼부부 등)마다 기준이 다른 공고는 계층마다 따로 계산한다.
    // 단지나 면적으로 갈리지 않는 공고(매입·전세임대 등)는 주택형마다 답이 같아서 계층마다 한 줄만 만든다
    private List<NoticeRankResponseDto.UnitRank> unitRanks(Long noticeId, List<RankRule> ranked,
                                                           String residence, Integer subscriptionCount) {
        List<String> segments = ranked.stream().map(RankRule::segment).filter(Objects::nonNull).distinct().toList();
        if (segments.isEmpty()) {
            segments = Collections.singletonList(null); // 계층 구분이 없는 공고
        }
        boolean bySupply = ranked.stream()
                .anyMatch(rule -> rule.complexName() != null || rule.areaFrom() != null || rule.areaBelow() != null);
        List<SupplyUnit> supplies = bySupply ? supplyUnitRepository.findByNoticeIdOrderByIdAsc(noticeId) : List.of();

        List<NoticeRankResponseDto.UnitRank> units = new ArrayList<>();
        for (String segment : segments) {
            List<RankRule> mine = ranked.stream()
                    .filter(rule -> rule.segment() == null || rule.segment().equals(segment)).toList();
            if (supplies.isEmpty()) {
                NoticeRankCalculator.Result result = NoticeRankCalculator.rank(mine, null, null,
                        residence, subscriptionCount);
                units.add(new NoticeRankResponseDto.UnitRank(null, segment, null, null, null, null,
                        result.status().name(), result.rankNo(), result.missingInputs(), result.reason()));
                continue;
            }
            for (SupplyUnit unit : supplies) {
                NoticeRankCalculator.Result result = NoticeRankCalculator.rank(mine, unit.getComplexName(),
                        unit.getHouseType(), residence, subscriptionCount);
                units.add(new NoticeRankResponseDto.UnitRank(unit.getComplexName(), segment, unit.getHouseType(),
                        NoticeRankCalculator.areaOf(unit.getHouseType()), unit.getSupplyCount(),
                        unit.getLocation(), result.status().name(), result.rankNo(),
                        result.missingInputs(), result.reason()));
            }
        }
        return units;
    }
}
