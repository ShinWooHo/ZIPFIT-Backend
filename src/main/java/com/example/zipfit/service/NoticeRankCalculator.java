package com.example.zipfit.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.example.zipfit.constant.JudgmentStatus;
import com.example.zipfit.repository.NoticeRankRepository.RankRule;

// 공고의 순위 기준과 회원 입력으로 "이 단지·주택형에서 나는 몇 순위인지" 계산한다.
// 순위는 신청 자격이 아니라 당첨 우선순위라서 자격 판정(BasicJudgment)과 따로 계산한다.
final class NoticeRankCalculator {
    static final String RESIDENCE_INPUT = "RESIDENCE_REGION"; // 거주 지역 입력 코드
    static final String SUBSCRIPTION_INPUT = "SUBSCRIPTION_PAYMENT_COUNT"; // 청약통장 납입 횟수 입력 코드

    // "16형(36.44㎡)"처럼 ㎡가 적혀 있으면 그 숫자, 아니면 "46(주거약자)"처럼 맨 앞 숫자를 전용면적으로 본다
    private static final Pattern SQUARE_METER = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*㎡");
    private static final Pattern LEADING_NUMBER = Pattern.compile("^\\s*(\\d+(?:\\.\\d+)?)");

    enum Status {
        RANKED, // 순위가 정해짐
        NEEDS_INPUT, // 거주지나 납입 횟수를 입력해야 알 수 있음
        NEEDS_REVIEW, // 자동으로 비교할 수 없는 기준
        NOT_RANKED, // 어느 순위에도 해당하지 않음
        NO_CRITERIA // 이 단지·면적에 적용할 순위 기준이 없음
    }

    record Result(Status status, Integer rankNo, List<String> missingInputs, String reason) {
        static Result of(Status status, String reason) {
            return new Result(status, null, List.of(), reason);
        }
    }

    private NoticeRankCalculator() {
    }

    // 주택형 글자에서 전용면적(㎡)을 읽음. 숫자가 없으면 null
    static BigDecimal areaOf(String houseType) {
        if (houseType == null) {
            return null;
        }
        Matcher squareMeter = SQUARE_METER.matcher(houseType);
        if (squareMeter.find()) {
            return new BigDecimal(squareMeter.group(1));
        }
        Matcher leading = LEADING_NUMBER.matcher(houseType);
        return leading.find() ? new BigDecimal(leading.group(1)) : null;
    }

    // rules: 공고 하나의 순위 기준 전부. residence·subscriptionCount는 입력하지 않았으면 null
    static Result rank(List<RankRule> rules, String complexName, String houseType,
                       String residence, Integer subscriptionCount) {
        List<RankRule> mine = rules.stream()
                .filter(rule -> rule.rankNo() != null) // 표시 줄(선착순 등)은 순위 기준이 아님
                .filter(rule -> rule.complexName() == null || rule.complexName().equals(complexName))
                .toList();
        if (mine.isEmpty()) {
            return Result.of(Status.NO_CRITERIA, "이 단지에 적용되는 순위 기준이 없습니다.");
        }
        BigDecimal area = areaOf(houseType);
        boolean byArea = mine.stream().anyMatch(rule -> rule.areaFrom() != null || rule.areaBelow() != null);
        if (byArea && area == null) {
            return Result.of(Status.NEEDS_REVIEW, "주택형에서 전용면적을 알 수 없어 순위 기준을 고르지 못했습니다.");
        }
        Map<Integer, List<RankRule>> byRank = new TreeMap<>(); // 높은 순위(작은 숫자)부터 확인
        for (RankRule rule : mine) {
            boolean inArea = (rule.areaFrom() == null || area.compareTo(rule.areaFrom()) >= 0)
                    && (rule.areaBelow() == null || area.compareTo(rule.areaBelow()) < 0);
            if (inArea) {
                byRank.computeIfAbsent(rule.rankNo(), key -> new ArrayList<>()).add(rule);
            }
        }
        if (byRank.isEmpty()) {
            return Result.of(Status.NO_CRITERIA, "이 면적에 적용되는 순위 기준이 없습니다.");
        }

        boolean hasResidence = residence != null && !residence.isBlank();
        Integer higher = null; // 거주지로는 아니지만 대학·직장 소재지로 해당할 수 있는 가장 높은 순위
        int expected = 1; // 1순위부터 빠짐없이 이어져야 한다
        for (Map.Entry<Integer, List<RankRule>> entry : byRank.entrySet()) {
            int rankNo = entry.getKey();
            // 윗순위 기준이 빠져 있으면(추출 누락 등) 아래 순위로 확정하지 않는다
            if (rankNo != expected) {
                return Result.of(Status.NEEDS_REVIEW, expected + "순위 기준을 찾지 못해 순위를 정할 수 없습니다. "
                        + "아래 기준과 공고문을 확인해 주세요.");
            }
            expected++;
            Set<String> missing = new LinkedHashSet<>();
            boolean unclear = false;
            boolean otherPlace = false; // 거주지는 그 지역이 아니지만 대학·직장 소재지로도 인정되는 순위
            for (RankRule rule : entry.getValue()) { // 같은 순위에 줄이 여럿이면 하나만 맞아도 그 순위
                switch (rule.kind()) {
                    case "RESIDENCE" -> {
                        if (!hasResidence) {
                            missing.add(RESIDENCE_INPUT);
                        } else {
                            JudgmentStatus matched = ResidenceRegionMatcher.judge(rule.regions(), residence);
                            if (matched == JudgmentStatus.ELIGIBLE) {
                                return ranked(rankNo, higher);
                            }
                            unclear |= matched == JudgmentStatus.NEEDS_REVIEW;
                        }
                    }
                    case "PLACE" -> {
                        if (!hasResidence) {
                            missing.add(RESIDENCE_INPUT);
                        } else {
                            JudgmentStatus matched = ResidenceRegionMatcher.judge(rule.regions(), residence);
                            if (matched == JudgmentStatus.ELIGIBLE) {
                                return ranked(rankNo, higher);
                            }
                            unclear |= matched == JudgmentStatus.NEEDS_REVIEW; // 구까지 적힌 지역인데 입력은 시까지인 경우 등
                            otherPlace = true; // 거주지가 아니어도 대학·직장 소재지로 이 순위일 수 있다
                        }
                    }
                    case "SUBSCRIPTION" -> {
                        if (subscriptionCount == null) {
                            missing.add(SUBSCRIPTION_INPUT);
                        } else if (rule.minCount() != null && subscriptionCount >= rule.minCount()) {
                            return ranked(rankNo, higher);
                        } else {
                            unclear |= rule.minCount() == null;
                        }
                    }
                    case "REST" -> {
                        return ranked(rankNo, higher);
                    }
                    default -> unclear = true; // 문장으로만 적힌 기준
                }
            }
            // 이 순위에 해당하는지 가릴 수 없으면 아래 순위로 내려가지 않는다 (더 낮은 순위로 잘못 안내하지 않으려고)
            if (!missing.isEmpty()) {
                return new Result(Status.NEEDS_INPUT, null, List.copyOf(missing),
                        rankNo + "순위에 해당하는지 보려면 입력이 필요합니다.");
            }
            if (unclear) {
                return Result.of(Status.NEEDS_REVIEW,
                        rankNo + "순위 기준은 자동으로 비교할 수 없습니다. 아래 기준과 공고문을 확인해 주세요.");
            }
            if (otherPlace && higher == null) {
                higher = rankNo; // 거주지 기준으로는 아래 순위를 더 찾아본다
            }
        }
        if (higher != null) {
            return Result.of(Status.NEEDS_REVIEW, "거주지로는 해당하는 순위가 없지만, 대학·직장 소재지 등이 " + higher
                    + "순위 지역이면 " + higher + "순위가 될 수 있습니다. 아래 기준을 확인해 주세요.");
        }
        return Result.of(Status.NOT_RANKED, "입력한 내용으로는 해당하는 순위가 없습니다.");
    }

    // 순위가 정해짐. higher가 있으면 "대학·직장 소재지로는 더 높은 순위일 수 있다"는 안내를 붙인다
    private static Result ranked(int rankNo, Integer higher) {
        return new Result(Status.RANKED, rankNo, List.of(), higher == null ? null
                : "거주지 기준 순위입니다. 대학·직장 소재지 등이 " + higher + "순위 지역이면 " + higher + "순위가 될 수 있습니다.");
    }
}
