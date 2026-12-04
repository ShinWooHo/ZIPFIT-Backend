package com.example.zipfit.service;

import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

// 신청현황 파일의 단지명을 우리 공고에 잇는다. 신청현황 글에는 공고 번호가 없어서 공고일과 단지명으로 찾는다.
// 틀린 공고에 숫자를 붙이느니 안 붙이는 쪽을 고른다: 후보가 하나로 좁혀지지 않으면 잇지 않는다.
final class ApplyStatusMatcher {
    private static final int MIN_PREFIX = 4; // 이보다 짧게 겹치면 우연히 같은 지역 이름일 수 있음
    private static final int MIN_TITLE = 3; // 공고 제목에서 찾을 단지명의 최소 길이("수서1")
    private static final int NO_DATE_DAYS = 60; // 공고일을 모를 때: 글이 올라오기 전 이 기간 안의 공고만 본다

    // 공고의 단지 하나. noticeDate는 모집공고일, title은 공고 제목(단지명이 제목에만 맞게 적힌 공고가 있음)
    record Candidate(long noticeId, LocalDate noticeDate, String complexName, String title) {
    }

    private ApplyStatusMatcher() {
    }

    // 단지명에서 표기 차이를 걷어 냄: "증평송산 3단지 국민임대주택 640호" → "증평송산3", "경산삼주봉황1차" → "경산삼주봉황1"
    static String normalize(String name) {
        if (name == null) {
            return "";
        }
        return NoticeExtractService.compact(name)
                .replaceAll("\\([^)]*\\)", "")
                .replaceAll("\\d+호$", "")
                .replaceAll("국민임대주택|영구임대주택|행복주택|통합공공임대주택|공공임대주택|임대주택", "")
                .replaceAll("국민임대|영구임대|통합공공임대|공공임대|휴먼시아|아파트|LH", "")
                .replaceAll("(\\d)(단지|차|블록|BL|bl)", "$1")
                .replaceAll("단지$", "");
    }

    // rowComplex: 파일의 단지명, announceDate: 파일·제목에서 읽은 공고일(모르면 null),
    // postedDate: 신청현황 글 게시일, postTitle: 신청현황 글 제목. 못 찾으면 null
    static Long match(String rowComplex, LocalDate announceDate, LocalDate postedDate, String postTitle,
                      List<Candidate> candidates) {
        String target = normalize(rowComplex);
        if (target.length() < 2) {
            return null;
        }
        String compactTitle = NoticeExtractService.compact(postTitle);
        List<Candidate> pool = pool(announceDate, postedDate, candidates);
        Set<Long> exact = new LinkedHashSet<>();
        int best = 0;
        Set<Long> byPrefix = new LinkedHashSet<>();
        for (Candidate candidate : pool) {
            String name = normalize(candidate.complexName());
            if (name.isEmpty()) {
                continue;
            }
            // 단지명이 같거나, 공고 제목에 그 단지명이 그대로 들어 있으면 같은 단지로 본다
            // ("대구신서1"이 제목의 "대구신서13"에 걸리지 않게, 번호가 이어지는 자리는 치지 않는다)
            if (name.equals(target) || (target.length() >= MIN_TITLE
                    && indexOfWhole(NoticeExtractService.compact(candidate.title()), target, 0) >= 0)) {
                exact.add(candidate.noticeId());
            }
            // 파일이 지역 이름을 뗀 단지명("물금1")만 적은 경우: 공고 단지명("양산물금1")에서 그 앞부분("양산")이
            // 글 제목에 있으면 같은 단지로 본다
            int at = indexOfWhole(name, target, 2);
            if (at >= 2 && compactTitle.contains(name.substring(0, at))) {
                exact.add(candidate.noticeId());
            }
            int common = commonPrefix(name, target);
            String nameRest = name.substring(common);
            String targetRest = target.substring(common);
            // "양산물금2"와 "양산물금5", "양산물금1"과 "양산물금11"처럼 번호가 다른 단지는 앞 글자가 같아도 다른 단지
            if (differentNumber(nameRest, targetRest)
                    || digitsMeet(name.substring(0, common), nameRest)
                    || digitsMeet(target.substring(0, common), targetRest)) {
                continue;
            }
            if (common > best) {
                best = common;
                byPrefix.clear();
            }
            if (common == best && common >= MIN_PREFIX) {
                byPrefix.add(candidate.noticeId());
            }
        }
        if (exact.size() == 1) {
            return exact.iterator().next();
        }
        if (exact.isEmpty() && byPrefix.size() == 1) {
            return byPrefix.iterator().next(); // "대구신서13"과 "대구신서 A-5BL"처럼 번호 표기만 다른 경우
        }
        return null;
    }

    // 파일의 단지명으로 못 찾았을 때 쓴다: 글 제목에 단지명이 그대로 적힌 공고가 하나뿐이면 그 공고.
    // 파일은 "증평송산A-5(B1BL)", 공고는 "증평송산5단지"처럼 블록 이름과 단지 번호로 서로 다르게 적는 경우가 있다
    // 제목에 다른 단지가 같이 적힌 글에서 엉뚱한 파일을 붙이지 않게, 파일의 단지명과 앞 두 글자는 같아야 한다
    static Long matchByTitle(String postTitle, String rowComplex, LocalDate announceDate, LocalDate postedDate,
                             List<Candidate> candidates) {
        String compactTitle = NoticeExtractService.compact(postTitle);
        String target = normalize(rowComplex);
        Set<Long> found = new LinkedHashSet<>();
        for (Candidate candidate : pool(announceDate, postedDate, candidates)) {
            String name = normalize(candidate.complexName());
            if (name.length() >= MIN_PREFIX && commonPrefix(name, target) >= 2
                    && indexOfWhole(compactTitle, name, 0) >= 0) {
                found.add(candidate.noticeId());
            }
        }
        return found.size() == 1 ? found.iterator().next() : null;
    }

    // 공고일을 알면 그날 공고만 본다. 그날 공고가 없으면 우리가 모으지 않은 공고이므로 잇지 않는다
    // (다른 날 올라온 같은 단지 공고에 숫자를 잘못 붙이지 않으려고).
    // 공고일을 모르면 글이 올라오기 전 60일 안의 공고만 본다(작년 같은 단지 공고에 붙지 않게)
    private static List<Candidate> pool(LocalDate announceDate, LocalDate postedDate, List<Candidate> candidates) {
        if (announceDate != null) {
            return candidates.stream().filter(candidate -> announceDate.equals(candidate.noticeDate())).toList();
        }
        if (postedDate == null) {
            return candidates;
        }
        return candidates.stream()
                .filter(candidate -> candidate.noticeDate() != null && !candidate.noticeDate().isAfter(postedDate)
                        && !candidate.noticeDate().isBefore(postedDate.minusDays(NO_DATE_DAYS)))
                .toList();
    }

    // text에서 word가 번호째로 온전히 나오는 첫 자리(from부터). "물금1"은 "물금11" 안의 자리로 치지 않는다. 없으면 -1
    private static int indexOfWhole(String text, String word, int from) {
        for (int at = text.indexOf(word, from); at >= 0; at = text.indexOf(word, at + 1)) {
            if (!digitsMeet(word, text.substring(at + word.length()))) {
                return at;
            }
        }
        return -1;
    }

    // 앞 글이 숫자로 끝나고 이어지는 글이 숫자로 시작하면 다른 번호("물금1" 뒤에 "1"이 오면 "물금11")
    private static boolean digitsMeet(String head, String rest) {
        return !head.isEmpty() && !rest.isEmpty()
                && Character.isDigit(head.charAt(head.length() - 1)) && Character.isDigit(rest.charAt(0));
    }

    // 겹치는 앞부분 바로 뒤가 둘 다 숫자인데 서로 다르면 다른 단지
    private static boolean differentNumber(String restA, String restB) {
        return !restA.isEmpty() && !restB.isEmpty()
                && Character.isDigit(restA.charAt(0)) && Character.isDigit(restB.charAt(0));
    }

    private static int commonPrefix(String a, String b) {
        int length = Math.min(a.length(), b.length());
        int i = 0;
        while (i < length && a.charAt(i) == b.charAt(i)) {
            i++;
        }
        return i;
    }
}
