package com.example.zipfit.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// 공고문 글에서 인터넷 접수 마감 시각 찾기.
// LH API는 접수 마감 "날짜"만 주고 시각은 공고문에만 있다. 모델을 부르지 않고, API가 준 마감 날짜를
// 공고문에서 찾아 바로 옆에 적힌 끝 시각을 읽는다. 못 찾으면 비워 둔다(지어내지 않는다)
public class NoticeDeadlineParser {

    // 접수 창구. 현장 접수는 인터넷보다 일찍 끝나는 경우가 많아서 인터넷 마감만 쓴다
    public enum Channel { INTERNET, VISIT, UNKNOWN }

    // 찾은 마감 시각 하나: 시각, 창구, 그 시각이 적힌 앞뒤 글(확인용)
    public record Pick(LocalTime time, Channel channel, String context) {
    }

    private NoticeDeadlineParser() {
    }

    // "16:00", "16시", "16시 30분". "24시간 신청 가능"의 24시는 시각이 아니다
    private static final String TIME = "(\\d{1,2})\\s*(?::\\s*(\\d{2})|시(?!간)(?:\\s*(\\d{1,2})\\s*분)?)";
    private static final String RANGE = "[~∼～\\-]";
    private static final int LOOK_BACK = 60; // 시각 앞에서 창구 이름을 찾을 글자 수
    private static final int LOOK_AHEAD = 30;
    private static final List<String> INTERNET_WORDS = List.of("인터넷", "모바일", "온라인", "PC");
    private static final List<String> VISIT_WORDS = List.of("현장", "방문");

    // 인터넷 접수 마감 시각. 인터넷이라고 적힌 시각이 있으면 그중 가장 늦은 것.
    // 없으면 창구를 알 수 없는 시각 중 가장 늦은 것인데, 인터넷으로만 받는 공고일 때만 쓴다
    // (방문 접수도 받는 공고에서 창구를 모르는 시각은 더 일찍 끝나는 현장 접수 시각일 수 있다). 현장 접수 시각은 쓰지 않는다
    public static Optional<Pick> internetDeadline(String text, LocalDate endDate, String applyMethod) {
        List<Pick> all = candidates(text, endDate);
        List<Pick> internet = all.stream().filter(pick -> pick.channel() == Channel.INTERNET).toList();
        if (!internet.isEmpty()) {
            return internet.stream().max(Comparator.comparing(Pick::time));
        }
        boolean onlineOnly = applyMethod != null && !applyMethod.contains("방문")
                && (applyMethod.contains("인터넷") || applyMethod.contains("모바일"));
        if (!onlineOnly) {
            return Optional.empty();
        }
        return all.stream().filter(pick -> pick.channel() == Channel.UNKNOWN).max(Comparator.comparing(Pick::time));
    }

    // 마감 날짜 옆에 적힌 끝 시각을 모두 찾는다. 세 가지 모양만 인정한다
    // (가) "12.3(목) 10:00 ~ 12.4(금) 16:00"  → 16:00   (나) "12.4(금) 10:00 ~ 16:00" → 16:00   (다) "12.4(금) 16:00까지" → 16:00
    static List<Pick> candidates(String rawText, LocalDate endDate) {
        String text = rawText.replaceAll("\\s+", " ");
        String date = datePattern(endDate);
        List<Pick> picks = new ArrayList<>();
        List<int[]> used = new ArrayList<>(); // (나)로 읽은 자리. 같은 자리를 (가)로 다시 읽으면 시작 시각을 끝 시각으로 착각한다

        Matcher sameDay = Pattern.compile(date + "\\s*" + TIME + "\\s*" + RANGE + "\\s*" + TIME).matcher(text);
        while (sameDay.find()) {
            add(picks, text, sameDay, 4);
            used.add(new int[]{sameDay.start(), sameDay.end()});
        }
        Matcher acrossDays = Pattern.compile(RANGE + "\\s*" + date + "\\s*" + TIME).matcher(text);
        while (acrossDays.find()) {
            if (!overlaps(used, acrossDays.start(), acrossDays.end())) {
                add(picks, text, acrossDays, 1);
            }
        }
        Matcher until = Pattern.compile(date + "\\s*" + TIME + "\\s*(?:까지|마감)").matcher(text);
        while (until.find()) {
            if (!overlaps(used, until.start(), until.end())) {
                add(picks, text, until, 1);
            }
        }
        return picks;
    }

    // "2026.12.04.(금)", "'26.12.4(금)", "12. 4.(금)", "12월 4일". 연도가 적혀 있으면 같은 해여야 하고,
    // "3.12.4"나 "12.41"처럼 다른 숫자의 일부인 것은 날짜로 보지 않는다
    private static String datePattern(LocalDate date) {
        String year = String.format("%02d", date.getYear() % 100);
        return "(?<![0-9][.\\-/년] ?)(?<![0-9])"
                + "(?:(?:20|['’‘`])?" + year + "\\s*[.\\-/년]\\s*)?"
                + "0?" + date.getMonthValue() + "\\s*[.\\-/월]\\s*0?" + date.getDayOfMonth() + "(?![0-9])"
                + "\\s*[.일]?\\s*(?:\\(\\s*[월화수목금토일]\\s*\\))?";
    }

    private static boolean overlaps(List<int[]> spans, int start, int end) {
        return spans.stream().anyMatch(span -> start < span[1] && span[0] < end);
    }

    // group: 시(時) 숫자가 든 묶음 번호. 그 뒤 두 묶음이 분(":30" 또는 "30분")
    private static void add(List<Pick> picks, String text, Matcher matcher, int group) {
        LocalTime time = toTime(matcher.group(group), matcher.group(group + 1), matcher.group(group + 2));
        if (time == null) {
            return;
        }
        String context = text.substring(Math.max(0, matcher.start() - LOOK_BACK), Math.min(text.length(), matcher.end() + LOOK_AHEAD));
        picks.add(new Pick(time, channelOf(text, matcher.start(), matcher.end()), context));
    }

    private static LocalTime toTime(String hourText, String colonMinute, String wordMinute) {
        int hour = Integer.parseInt(hourText);
        String minuteText = colonMinute != null ? colonMinute : wordMinute;
        int minute = minuteText == null ? 0 : Integer.parseInt(minuteText);
        if (hour == 24 && minute == 0) {
            return LocalTime.of(23, 59, 59); // "24:00"은 그날 끝
        }
        if (hour > 23 || minute > 59) {
            return null;
        }
        return LocalTime.of(hour, minute);
    }

    // 시각 바로 뒤에 "24시간 (신청) 가능"이 붙어 있으면 인터넷이다(현장 접수에는 붙지 않는 말).
    // 아니면 시각 바로 앞에서 가장 가까운 창구 이름으로 정한다.
    // 표가 한 줄로 풀려 글자 사이가 벌어지기도 해서("인 터 넷") 띄어쓰기를 빼고 찾는다
    private static Channel channelOf(String text, int start, int end) {
        String after = text.substring(end, Math.min(text.length(), end + LOOK_AHEAD)).replace(" ", "");
        if (after.contains("24시간")) {
            return Channel.INTERNET;
        }
        String before = text.substring(Math.max(0, start - LOOK_BACK), start).replace(" ", "");
        int internet = lastIndex(before, INTERNET_WORDS);
        int visit = lastIndex(before, VISIT_WORDS);
        if (internet < 0 && visit < 0) {
            return Channel.UNKNOWN;
        }
        return internet > visit ? Channel.INTERNET : Channel.VISIT;
    }

    private static int lastIndex(String text, List<String> words) {
        return words.stream().mapToInt(text::lastIndexOf).max().orElse(-1);
    }
}
