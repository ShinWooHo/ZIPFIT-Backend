package com.example.zipfit.service;

import com.example.zipfit.service.NoticeDeadlineParser.Channel;
import com.example.zipfit.service.NoticeDeadlineParser.Pick;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class NoticeDeadlineParserTest { // 공고문 글에서 인터넷 접수 마감 시각 찾기. 문장은 실제 LH 공고문에서 옮김

    private static final String ONLINE = "인터넷, 모바일";
    private static final String ONLINE_AND_VISIT = "인터넷, 모바일, 방문";

    private static Optional<Pick> pick(String text, LocalDate endDate, String applyMethod) {
        return NoticeDeadlineParser.internetDeadline(text, endDate, applyMethod);
    }

    @Test
    void 여러_날에_걸친_인터넷_접수는_마감_날짜_옆의_시각을_고른다() {
        String text = "서류제출(① 또는 ②중 선택) ‘26.12.03.(목) 10:00 ~ 12.04.(금) 16:00 ※ 24시간 신청가능 (단, 시작일과 마감일제외)";

        Pick pick = pick(text, LocalDate.of(2026, 12, 4), ONLINE).orElseThrow();

        assertThat(pick.time()).isEqualTo(LocalTime.of(16, 0));
        assertThat(pick.channel()).isEqualTo(Channel.INTERNET); // 뒤에 "24시간 신청가능"이 붙음
    }

    @Test
    void 시_로_적은_시각도_읽고_다른_날짜의_시각은_고르지_않는다() {
        String text = "※ 인터넷(PC‧모바일) 접수 ’26.11.30.(월) 10시 ~ 12.2.(수) 16시 ‘26.12.4.(금) 17시 이후 (확인방법) LH";

        Pick pick = pick(text, LocalDate.of(2026, 12, 2), ONLINE).orElseThrow();

        assertThat(pick.time()).isEqualTo(LocalTime.of(16, 0)); // 17시는 12.4. 발표 시각
    }

    @Test
    void 현장_접수가_더_일찍_끝나도_인터넷_시각을_고른다() {
        String text = "음성감곡 39 1, 2, 3 순 위 현장 2026.12.02.(수) 10:00∼15:00 / 인터넷/모바일 2026.12.02.(수) 09:00~16:00 "
                + "2026.12.23.(수) 14:00 이후 LH청약플러스";

        Pick pick = pick(text, LocalDate.of(2026, 12, 2), ONLINE_AND_VISIT).orElseThrow();

        assertThat(pick.time()).isEqualTo(LocalTime.of(16, 0));
        assertThat(pick.channel()).isEqualTo(Channel.INTERNET);
    }

    @Test
    void 이십사시는_그날_끝으로_읽는다() {
        String text = "1,2,3순위 [인터넷/모바일] 2026. 12. 03(목) 10:00∼24:00 [현장] 2026. 12. 03(목) (13:30∼15:00)";

        Pick pick = pick(text, LocalDate.of(2026, 12, 3), ONLINE_AND_VISIT).orElseThrow();

        assertThat(pick.time()).isEqualTo(LocalTime.of(23, 59, 59));
    }

    @Test
    void 창구가_안_적힌_시각은_인터넷으로만_받는_공고일_때만_쓴다() {
        String text = "■ 신청기간 : 2026. 03. 24.(화) 10:00 ~ 2026. 12. 31.(목) 18:00 ■ 신청방법 : LH 청약플러스";
        LocalDate endDate = LocalDate.of(2026, 12, 31);

        assertThat(pick(text, endDate, "인터넷")).map(Pick::time).contains(LocalTime.of(18, 0));
        assertThat(pick(text, endDate, ONLINE_AND_VISIT)).isEmpty(); // 현장 접수 시각일 수 있어서 고르지 않음
        assertThat(pick(text, endDate, null)).isEmpty();
    }

    @Test
    void 방문으로만_받는_공고는_고르지_않는다() {
        String text = "당첨동호 세대방문 계약체결 (전자계약) 입주(예정) ’26.12.01. ~ 12.03. 10:00~16:00 (12:00~13:00 제외)";

        assertThat(pick(text, LocalDate.of(2026, 12, 3), "방문")).isEmpty();
    }

    @Test
    void 현장_접수_시각만_찾았으면_고르지_않는다() {
        String text = "현장신청 및 서류제출 장소 거제장평3 59형 1,2,3순위 2026.11.30(월) 10:00∼17:00 ※점심시간 12:00∼13:00 현장접수 불가";

        assertThat(pick(text, LocalDate.of(2026, 11, 30), ONLINE_AND_VISIT)).isEmpty();
    }

    @Test
    void 까지_로_끝나는_마감도_읽는다() {
        String text = "접수 마감 : 12월 4일(금) 16시 30분까지";

        assertThat(pick(text, LocalDate.of(2026, 12, 4), ONLINE)).map(Pick::time).contains(LocalTime.of(16, 30));
    }

    @Test
    void 다른_해의_날짜와_다른_숫자의_일부는_날짜로_보지_않는다() {
        LocalDate endDate = LocalDate.of(2026, 12, 4);

        assertThat(NoticeDeadlineParser.candidates("2025.12.04.(목) 10:00 ~ 16:00", endDate)).isEmpty(); // 작년 공고 일정
        assertThat(NoticeDeadlineParser.candidates("제3.12.4호 10:00 ~ 16:00", endDate)).isEmpty();
        assertThat(NoticeDeadlineParser.candidates("12.41 10:00 ~ 16:00", endDate)).isEmpty();
    }

    @Test
    void 이십사시간_신청_가능은_시각이_아니다() {
        String text = "12.4(금) 24시간 신청 가능하며 12.4(금)까지 접수";

        assertThat(NoticeDeadlineParser.candidates(text, LocalDate.of(2026, 12, 4))).isEmpty();
    }

    @Test
    void 마감_날짜가_글에_없으면_비운다() {
        String text = "인터넷 접수 ’26.11.30.(월) 10:00 ~ 12.02.(수) 16:00";

        assertThat(pick(text, LocalDate.of(2026, 12, 9), ONLINE)).isEmpty(); // 지어내지 않음
    }
}
