package com.example.zipfit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import com.example.zipfit.config.NewNoticeMailProperties;
import com.example.zipfit.repository.NewNoticeMailRepository;
import com.example.zipfit.repository.NewNoticeMailRepository.Interest;
import com.example.zipfit.repository.NewNoticeMailRepository.NewNotice;
import com.example.zipfit.repository.NewNoticeMailRepository.Recipient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

class NewNoticeMailServiceTest { // 41번 새 공고 알림: 관심 조건 맞추기 · 중복 방지 · 메일 내용 확인 (DB · 메일 서버 없이)

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 28, 10, 5);
    private static final String TYPE = "NEW_NOTICE";

    private NewNoticeMailRepository repository;
    private JavaMailSender mailSender;
    private NewNoticeMailService service;

    private static NewNotice notice(long id, String region, String supplyType) {
        return new NewNotice(id, "LH", "테스트 공고 " + id, region, supplyType,
                LocalDateTime.of(2026, 12, 1, 0, 0), LocalDateTime.of(2026, 12, 5, 0, 0), false);
    }

    private static Interest interest(long userId, String region, String supplyType) {
        return new Interest(userId, region, supplyType);
    }

    @BeforeEach
    void setUp() {
        repository = mock(NewNoticeMailRepository.class);
        mailSender = mock(JavaMailSender.class);
        service = new NewNoticeMailService(repository, mailSender,
                new NewNoticeMailProperties(true, 24, "http://localhost:5173"), "zipfit.test@example.com");
    }

    @Test
    void 관심_조건이_없으면_모든_새_공고를_알린다() {
        assertTrue(NewNoticeMailService.matches(notice(1, "서울특별시", "행복주택"), List.of()));
    }

    @Test
    void 지역은_서울과_서울특별시를_같은_것으로_본다() {
        var seoul = List.of(interest(7, "서울", "ALL"));
        assertTrue(NewNoticeMailService.matches(notice(1, "서울특별시", "행복주택"), seoul));
        assertFalse(NewNoticeMailService.matches(notice(2, "부산광역시", "행복주택"), seoul));
        assertTrue(NewNoticeMailService.matches(notice(3, "서울", "행복주택"),
                List.of(interest(7, "서울특별시", "ALL"))));
    }

    @Test
    void 지역과_유형이_둘_다_맞아야_한다() {
        var interests = List.of(interest(7, "경기", "국민임대"));
        assertTrue(NewNoticeMailService.matches(notice(1, "경기도", "국민임대"), interests));
        assertFalse(NewNoticeMailService.matches(notice(2, "경기도", "행복주택"), interests));
    }

    @Test
    void 관심_조건_여러_줄_중_하나만_맞아도_알린다() {
        var interests = List.of(interest(7, "서울", "ALL"), interest(7, "ALL", "행복주택"));
        assertTrue(NewNoticeMailService.matches(notice(1, "부산광역시", "행복주택"), interests));
    }

    @Test
    void 지역이_비어_있는_공고는_전체를_고른_사람에게만_간다() {
        assertFalse(NewNoticeMailService.matches(notice(1, null, null), List.of(interest(7, "서울", "ALL"))));
        assertTrue(NewNoticeMailService.matches(notice(1, null, null), List.of(interest(7, "ALL", "ALL"))));
    }

    @Test
    void 회원마다_메일_한_통으로_묶어_보내고_기록한다() {
        when(repository.findNewNotices(NOW.minusHours(24)))
                .thenReturn(List.of(notice(1, "서울특별시", "행복주택"), notice(2, "부산광역시", "국민임대")));
        when(repository.findInterests()).thenReturn(List.of(interest(7, "서울", "ALL")));
        when(repository.findRecipients()).thenReturn(List.of(new Recipient(7, "a@example.com"),
                new Recipient(8, "b@example.com")));
        when(repository.findSentNoticeIds(anyLong(), anyString(), anyList())).thenReturn(Set.of());

        assertEquals(2, service.run(NOW));

        ArgumentCaptor<SimpleMailMessage> mails = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(2)).send(mails.capture());
        assertEquals("[집핏] 관심 조건에 맞는 새 공고 1건", mails.getAllValues().get(0).getSubject()); // 7번: 서울만
        assertEquals("[집핏] 관심 조건에 맞는 새 공고 2건", mails.getAllValues().get(1).getSubject()); // 8번: 관심 조건 없음 → 전부
        verify(repository).insertSentLogs(7, TYPE, List.of(1L), NOW);
        verify(repository).insertSentLogs(8, TYPE, List.of(1L, 2L), NOW);
    }

    @Test
    void 이미_보낸_공고는_다시_보내지_않는다() {
        when(repository.findNewNotices(any())).thenReturn(List.of(notice(1, "서울특별시", "행복주택")));
        when(repository.findInterests()).thenReturn(List.of());
        when(repository.findRecipients()).thenReturn(List.of(new Recipient(7, "a@example.com")));
        when(repository.findSentNoticeIds(7, TYPE, List.of(1L))).thenReturn(Set.of(1L));

        assertEquals(0, service.run(NOW));
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
        verify(repository, never()).insertSentLogs(anyLong(), anyString(), anyList(), any());
    }

    @Test
    void 보내기에_실패하면_기록하지_않아_다음에_다시_보낸다() {
        when(repository.findNewNotices(any())).thenReturn(List.of(notice(1, "서울특별시", "행복주택")));
        when(repository.findInterests()).thenReturn(List.of());
        when(repository.findRecipients()).thenReturn(List.of(new Recipient(7, "a@example.com")));
        when(repository.findSentNoticeIds(anyLong(), anyString(), anyList())).thenReturn(Set.of());
        doThrow(new MailSendException("연결 실패")).when(mailSender).send(any(SimpleMailMessage.class));

        assertEquals(0, service.run(NOW));
        verify(repository, never()).insertSentLogs(anyLong(), anyString(), anyList(), any());
    }

    @Test
    void 메일_계정이_없으면_아무것도_하지_않는다() {
        var noAccount = new NewNoticeMailService(repository, mailSender,
                new NewNoticeMailProperties(true, 24, "http://localhost:5173"), "");

        assertEquals(0, noAccount.run(NOW));
        verifyNoInteractions(repository, mailSender);
    }

    @Test
    void 새_공고가_없으면_회원을_조회하지_않는다() {
        when(repository.findNewNotices(any())).thenReturn(List.of());

        assertEquals(0, service.run(NOW));
        verify(repository, never()).findRecipients();
    }

    @Test
    void 본문에_공고_정보와_집핏_상세_링크를_넣는다() {
        var correction = new NewNotice(5, "SH", "신혼부부 매입임대", "서울특별시", null, null, null, true);
        String body = NewNoticeMailService.body(List.of(notice(1, "서울특별시", "행복주택"), correction),
                "http://localhost:5173");

        assertTrue(body.contains("1. [LH] 테스트 공고 1"));
        assertTrue(body.contains("지역: 서울특별시 · 유형: 행복주택 · 접수: 2026-12-01 ~ 2026-12-05"));
        assertTrue(body.contains("자세히 보기: http://localhost:5173/notices/1"));
        assertTrue(body.contains("2. [SH] 신혼부부 매입임대 (정정공고)"));
        assertTrue(body.contains("유형: - · 접수: 공고문 확인"));
        assertTrue(body.contains("사전 참고용"));
    }

    @Test
    void 공고가_많으면_20건까지만_적고_나머지는_건수만_적는다() {
        List<NewNotice> many = new ArrayList<>();
        for (long i = 1; i <= 23; i++) {
            many.add(notice(i, "서울특별시", "행복주택"));
        }
        String body = NewNoticeMailService.body(many, "http://localhost:5173");

        assertTrue(body.contains("20. [LH] 테스트 공고 20"));
        assertFalse(body.contains("21. [LH]"));
        assertTrue(body.contains("외 3건은"));
    }

    @Test
    void 받는_주소와_보내는_주소를_넣는다() {
        SimpleMailMessage mail = service.message("a@example.com", List.of(notice(1, "서울특별시", "행복주택")));

        assertEquals("zipfit.test@example.com", mail.getFrom());
        assertEquals("a@example.com", mail.getTo()[0]);
        verify(mailSender, never()).send(eq(mail));
    }
}