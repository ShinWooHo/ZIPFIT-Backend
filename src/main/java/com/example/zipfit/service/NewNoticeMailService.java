package com.example.zipfit.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import com.example.zipfit.config.NewNoticeMailProperties;
import com.example.zipfit.constant.NotificationType;
import com.example.zipfit.constant.RegionCatalog;
import com.example.zipfit.repository.NewNoticeMailRepository;
import com.example.zipfit.repository.NewNoticeMailRepository.Interest;
import com.example.zipfit.repository.NewNoticeMailRepository.NewNotice;
import com.example.zipfit.repository.NewNoticeMailRepository.Recipient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import lombok.extern.slf4j.Slf4j;

/**
 * 41번 새 공고 알림 (내부 배치)
 * 알림에 동의한 사용자에게만, 관심 지역 · 유형에 맞는 새 공고를 메일로 보냄.
 * 같은 공고는 다시 보내지 않고(notification_log), 회원 한 명에게는 메일 한 통으로 묶어서 보냄
 */
@Slf4j
@Service
public class NewNoticeMailService {

    static final int MAX_LIST = 20; // 메일 한 통에 적는 공고 수. 넘으면 '외 N건'

    // 새 공고 · 받을 회원 · 관심 조건 조회, 발송 기록
    private final NewNoticeMailRepository newNoticeMailRepository;

    // 메일 보내기 (yaml의 spring.mail 설정으로 스프링이 만들어 줌)
    private final JavaMailSender javaMailSender;

    // 켜기 · 기간 · 프론트 주소
    private final NewNoticeMailProperties newNoticeMailProperties;

    // 보내는 주소 = 메일 계정 (Gmail은 계정 주소로만 보낼 수 있음)
    private final String from;

    /**
     * 롬복 @RequiredArgsConstructor 대신 직접 만든 이유:
     * 보내는 주소(from)는 yaml 값(spring.mail.username)을 @Value로 받아야 해서.
     * 테스트에서도 이 생성자로 가짜(mock) 객체를 넣어 확인함
     */
    public NewNoticeMailService(NewNoticeMailRepository newNoticeMailRepository,
                                JavaMailSender javaMailSender,
                                NewNoticeMailProperties newNoticeMailProperties,
                                @Value("${spring.mail.username:}") String from) {
        this.newNoticeMailRepository = newNoticeMailRepository;
        this.javaMailSender = javaMailSender;
        this.newNoticeMailProperties = newNoticeMailProperties;
        this.from = from;
    }

    /** 정해진 시간마다 실행 (기본: 매시 5분). enabled가 false면 아무것도 안 함 */
    @Scheduled(cron = "${zipfit.new-notice-mail.cron:0 5 * * * *}")
    public void runScheduled() {
        if (!newNoticeMailProperties.enabled()) {
            return;
        }
        int sent = run(LocalDateTime.now());
        log.info("새 공고 알림: 메일 {}통 보냄", sent);
    }

    /** now 기준 최근 lookbackHours 안에 처음 수집된 공고를 알림. 보낸 메일 수를 돌려줌 */
    public int run(LocalDateTime now) {
        if (from == null || from.isBlank()) {
            log.warn("새 공고 알림: MAIL_USERNAME이 없어 메일을 보내지 않음");
            return 0;
        }
        List<NewNotice> notices = newNoticeMailRepository.findNewNotices(
                now.minusHours(newNoticeMailProperties.lookbackHours()));
        if (notices.isEmpty()) {
            return 0;
        }
        List<Long> noticeIds = notices.stream().map(NewNotice::noticeId).toList();
        Map<Long, List<Interest>> interestsByUser = newNoticeMailRepository.findInterests().stream()
                .collect(Collectors.groupingBy(Interest::userId));
        String type = NotificationType.NEW_NOTICE.name();

        int sent = 0;
        for (Recipient recipient : newNoticeMailRepository.findRecipients()) {
            Set<Long> already = newNoticeMailRepository.findSentNoticeIds(recipient.userId(), type, noticeIds);
            List<Interest> interests = interestsByUser.getOrDefault(recipient.userId(), List.of());
            List<NewNotice> matched = notices.stream()
                    .filter(n -> !already.contains(n.noticeId())) // 이미 보낸 공고는 빼고
                    .filter(n -> matches(n, interests))           // 관심 조건에 맞는 것만
                    .toList();
            if (matched.isEmpty()) {
                continue;
            }
            try {
                javaMailSender.send(message(recipient.address(), matched));
                // 보낸 뒤에만 기록 → 실패하면 다음 실행 때 다시 시도
                newNoticeMailRepository.insertSentLogs(recipient.userId(), type,
                        matched.stream().map(NewNotice::noticeId).toList(), now);
                sent++;
            } catch (MailException e) {
                // 주소는 개인정보라 로그에 남기지 않고 회원 번호만
                log.warn("새 공고 알림 실패: 회원 {} {}", recipient.userId(), e.getClass().getSimpleName());
            }
        }
        return sent;
    }

    /**
     * 관심 조건이 하나도 없으면 모든 새 공고를 알림 (가입 때 관심 지역·유형은 선택 항목이라서)
     * 있으면 지역끼리 OR, 유형끼리 OR로 비교하고, 지역 조건과 유형 조건은 모두 충족해야 알림
     */
    public static boolean matches(NewNotice notice, List<Interest> interests) {
        boolean hasAnyCondition = interests.stream().anyMatch(interest ->
                hasValue(interest.region()) || hasValue(interest.supplyType()));
        if (!hasAnyCondition) {
            return true; // false에서 바꿈: 고른게 없으면 '전부'로 봄
        }
        List<String> regions = interests.stream()
                .map(Interest::region)
                .filter(NewNoticeMailService::hasValue)
                .toList();
        List<String> supplyTypes = interests.stream()
                .map(Interest::supplyType)
                .filter(NewNoticeMailService::hasValue)
                .toList();
        boolean matchesRegion = regions.isEmpty() || regions.stream()
                .anyMatch(region -> isAll(region)
                        || RegionCatalog.matches(region, notice.region(), notice.locations()));
        boolean matchesSupplyType = supplyTypes.isEmpty() || supplyTypes.stream()
                .anyMatch(supplyType -> isAll(supplyType) || fits(supplyType, notice.supplyType()));
        return matchesRegion && matchesSupplyType;
    }

    private static boolean hasValue(String value) {
        return value != null && !value.isBlank();
    }

    private static boolean isAll(String value) {
        return "ALL".equalsIgnoreCase(value.strip());
    }

    /**
     * 'ALL'(또는 빈 값)이면 통과. 아니면 한쪽 글자가 다른 쪽에 들어 있으면 같은 것으로 봄.
     * 공고는 '서울특별시', 화면은 '서울'처럼 지역 표기가 아직 안 맞아서 둘 다 맞게 하려고
     */
    static boolean fits(String wanted, String actual) {
        if (wanted == null || wanted.isBlank() || "ALL".equalsIgnoreCase(wanted.strip())) {
            return true;
        }
        if (actual == null || actual.isBlank()) {
            return false; // 지역 · 유형이 비어 있는 공고는 '전체'를 고른 사람에게만
        }
        String w = wanted.replaceAll("\\s+", "");
        String a = actual.replaceAll("\\s+", "");
        return a.contains(w) || w.contains(a);
    }

    /** 메일 한 통 만들기 */
    SimpleMailMessage message(String to, List<NewNotice> notices) {
        SimpleMailMessage mail = new SimpleMailMessage();
        mail.setFrom(from);
        mail.setTo(to);
        mail.setSubject("[집핏] 관심 조건에 맞는 새 공고 " + notices.size() + "건");
        mail.setText(body(notices, newNoticeMailProperties.frontUrl()));
        return mail;
    }

    /** 메일 본문 (글자만). 공고마다 제목 · 지역 · 유형 · 접수 기간 · 집핏 상세 링크 */
    static String body(List<NewNotice> notices, String frontUrl) {
        StringBuilder text = new StringBuilder();
        text.append("안녕하세요, 집핏입니다.\n");
        text.append("관심 지역·유형에 맞는 새 공고가 올라왔습니다.\n\n");
        int count = Math.min(notices.size(), MAX_LIST);
        for (int i = 0; i < count; i++) {
            NewNotice n = notices.get(i);
            text.append(i + 1).append(". ");
            if (n.source() != null) {
                text.append('[').append(n.source()).append("] ");
            }
            text.append(n.title());
            if (n.correction()) {
                text.append(" (정정공고)");
            }
            text.append('\n');
            text.append("   지역: ").append(orDash(n.region()))
                    .append(" · 유형: ").append(orDash(n.supplyType()))
                    .append(" · 접수: ").append(period(n.applyStart(), n.applyEnd())).append('\n');
            text.append("   자세히 보기: ").append(frontUrl).append("/notices/").append(n.noticeId()).append("\n\n");
        }
        if (notices.size() > count) {
            text.append("외 ").append(notices.size() - count).append("건은 집핏 공고 찾기에서 볼 수 있습니다.\n\n");
        }
        text.append("신청할 수 있는지는 집핏에서 내 정보로 판정해 볼 수 있습니다. ");
        text.append("판정 결과는 실제 청약 심사와 다를 수 있는 사전 참고용입니다.\n");
        text.append("이 알림은 집핏 my → 알림 설정에서 끌 수 있습니다.\n");
        return text.toString();
    }

    // 값이 비어 있으면 '-'로 보여 줌 (메일에 'null'이 찍히지 않게)
    private static String orDash(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }

    // 접수 기간: '2026-12-01 ~ 2026-12-05', 둘 다 없으면 공고문에서 확인
    private static String period(LocalDateTime start, LocalDateTime end) {
        if (start == null && end == null) {
            return "공고문 확인";
        }
        return (start == null ? "?" : start.toLocalDate().toString()) + " ~ "
                + (end == null ? "?" : end.toLocalDate().toString());
    }
}