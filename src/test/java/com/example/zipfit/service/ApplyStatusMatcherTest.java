package com.example.zipfit.service;

import com.example.zipfit.service.ApplyStatusMatcher.Candidate;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ApplyStatusMatcherTest { // 신청현황 파일의 단지명을 공고에 잇기

    private static final LocalDate NOV16 = LocalDate.of(2026, 11, 16);
    private static final LocalDate NOV11 = LocalDate.of(2026, 11, 11);
    private static final LocalDate POSTED = LocalDate.of(2026, 12, 2); // 신청현황 글 게시일
    private static final List<Candidate> CANDIDATES = List.of(
            new Candidate(5606, NOV16, "청주율량 9", "청주시지역(청주율량9) 국민임대주택 예비입주자 모집공고"),
            new Candidate(5588, NOV16, "증평송산 3단지 국민임대주택 640호", "증평군지역 국민임대주택 예비입주자 모집"),
            new Candidate(5588, NOV16, "증평송산1단지 국민임대주택", "증평군지역 국민임대주택 예비입주자 모집"),
            new Candidate(5585, NOV16, "증평송산5단지 국민임대주택", "증평군 송산5단지 국민임대주택 자격완화 예비입주자 모집"),
            new Candidate(5609, NOV11, "대구신서 A-5BL 국민임대", "대구신서13,14, 경산삼주봉황1,2 국민임대주택 입주자격완화"),
            new Candidate(5609, NOV11, "경산삼주봉황1차", "대구신서13,14, 경산삼주봉황1,2 국민임대주택 입주자격완화"));

    @Test
    void 단지명의_표기_차이를_걷어_낸다() {
        assertThat(ApplyStatusMatcher.normalize("증평송산 3단지 국민임대주택 640호")).isEqualTo("증평송산3");
        assertThat(ApplyStatusMatcher.normalize("경산삼주봉황1차")).isEqualTo("경산삼주봉황1");
        assertThat(ApplyStatusMatcher.normalize("광주효천2지구 1단지(천년나무)")).isEqualTo("광주효천2지구1");
        assertThat(ApplyStatusMatcher.normalize("청주율량 9")).isEqualTo("청주율량9");
    }

    @Test
    void 표기가_달라도_같은_단지면_그_공고에_잇는다() {
        assertThat(ApplyStatusMatcher.match("청주율량9", NOV16, POSTED, "", CANDIDATES)).isEqualTo(5606L);
        assertThat(ApplyStatusMatcher.match("증평송산3", NOV16, POSTED, "", CANDIDATES)).isEqualTo(5588L);
        assertThat(ApplyStatusMatcher.match("증평송산5", NOV16, POSTED, "", CANDIDATES)).isEqualTo(5585L);
        // 공고 제목에만 그 이름이 있는 단지, 번호 표기가 다른 단지
        assertThat(ApplyStatusMatcher.match("대구신서13", NOV11, POSTED, "", CANDIDATES)).isEqualTo(5609L);
        assertThat(ApplyStatusMatcher.match("대구신서14", NOV11, POSTED, "", CANDIDATES)).isEqualTo(5609L);
        assertThat(ApplyStatusMatcher.match("경산삼주봉황1", null, POSTED, "", CANDIDATES)).isEqualTo(5609L);
        // 단지명은 "수서역세권 A1BL"인데 파일은 "수서1": 공고 제목의 "LH수서1"로 찾는다
        List<Candidate> seoul = List.of(new Candidate(5575, LocalDate.of(2026, 11, 19), "수서역세권 A1BL 행복주택",
                "[정정공고]서울삼전,강동천호,LH수서1,LH수서2 행복주택 예비입주자 모집공고"));
        assertThat(ApplyStatusMatcher.match("수서1", null, POSTED, "", seoul)).isEqualTo(5575L);
    }

    @Test
    void 공고가_하나로_좁혀지지_않으면_잇지_않는다() {
        // 번호 없는 "증평송산"은 두 공고에 다 걸린다
        assertThat(ApplyStatusMatcher.match("증평송산", NOV16, POSTED, "", CANDIDATES)).isNull();
        // 번호가 다른 단지, 우리 DB에 없는 단지
        assertThat(ApplyStatusMatcher.match("증평송산7", NOV16, POSTED, "", CANDIDATES)).isNull();
        assertThat(ApplyStatusMatcher.match("춘천거두2", NOV16, POSTED, "", CANDIDATES)).isNull();
        assertThat(ApplyStatusMatcher.match("", NOV16, POSTED, "", CANDIDATES)).isNull();
    }

    @Test
    void 공고일을_알면_그날_공고에서만_찾는다() {
        // 대구신서는 11일 공고라 16일 공고 중에는 없다
        assertThat(ApplyStatusMatcher.match("대구신서13", NOV16, POSTED, "", CANDIDATES)).isNull();
        // 그날 공고가 하나도 없으면 우리가 모으지 않은 공고다. 다른 날 공고에 잇지 않는다
        assertThat(ApplyStatusMatcher.match("청주율량9", LocalDate.of(2026, 10, 1), POSTED, "", CANDIDATES)).isNull();
    }

    @Test
    void 지역_이름을_뗀_단지명은_글_제목에_그_지역이_있을_때만_잇는다() {
        List<Candidate> list = List.of(
                new Candidate(5655, NOV16, "양산 물금1휴먼시아", "[정정공고]양산시 국민임대주택 예비입주자 완화 모집"),
                new Candidate(5655, NOV16, "양산 금산휴먼시아", "[정정공고]양산시 국민임대주택 예비입주자 완화 모집"),
                new Candidate(5595, NOV16, "광주효천1지구 1단지", "전남광주통합특별시(남구,광산구) 국민임대주택 예비입주자 모집"),
                new Candidate(5595, NOV16, "광주효천2지구 1단지(천년나무)", "전남광주통합특별시(남구,광산구) 국민임대주택 예비입주자 모집"),
                new Candidate(5598, NOV16, "나주빛가람6", "나주시 국민임대주택 예비입주자 모집"),
                new Candidate(7001, NOV16, "김해물금11", "김해시 국민임대주택 예비입주자 모집"));
        String yangsan = "양산시 국민임대 예비입주자 완화 모집('26.11.16)1순위 신청 현황 및 마감단지 게시";
        String gwangju = "전남광주통합특별시 남구,나주시 국민임대주택 최종 접수현황 게시 ('26.11.16.공고)";
        assertThat(ApplyStatusMatcher.match("물금1", NOV16, POSTED, yangsan, list)).isEqualTo(5655L);
        assertThat(ApplyStatusMatcher.match("금산", NOV16, POSTED, yangsan, list)).isEqualTo(5655L);
        assertThat(ApplyStatusMatcher.match("효천1", NOV16, POSTED, gwangju, list)).isEqualTo(5595L);
        assertThat(ApplyStatusMatcher.match("효천2지구 1단지", NOV16, POSTED, gwangju, list)).isEqualTo(5595L);
        assertThat(ApplyStatusMatcher.match("빛가람6", NOV16, POSTED, gwangju, list)).isEqualTo(5598L);
        // 글 제목에 그 지역이 없으면 잇지 않는다
        assertThat(ApplyStatusMatcher.match("물금1", NOV16, POSTED, "순천시 국민임대 접수현황", list)).isNull();
        assertThat(ApplyStatusMatcher.match("빛가람6", NOV16, POSTED, yangsan, list)).isNull();
    }

    @Test
    void 파일의_단지명으로_못_찾으면_글_제목의_단지명으로_찾는다() {
        String title = "[신청현황게시] [26.11.16 공고]증평송산5 국민임대주택 예비입주자 모집 신청현황(접수일:26.12.01)";
        // 파일에는 블록 이름("증평송산A-5(B1BL)")으로 적혀 있어 단지명으로는 못 찾는다
        assertThat(ApplyStatusMatcher.match("증평송산A-5(B1BL)", NOV16, POSTED, title, CANDIDATES)).isNull();
        assertThat(ApplyStatusMatcher.matchByTitle(title, "증평송산A-5(B1BL)", NOV16, POSTED, CANDIDATES)).isEqualTo(5585L);
        // 제목에 단지명이 없거나, 번호가 이어져 다른 단지("증평송산51")면 찾지 않는다
        assertThat(ApplyStatusMatcher.matchByTitle("[신청현황게시] 예비입주자 접수결과", "증평송산A-5(B1BL)", NOV16, POSTED, CANDIDATES)).isNull();
        assertThat(ApplyStatusMatcher.matchByTitle("증평송산51 신청현황", "증평송산A-5(B1BL)", NOV16, POSTED, CANDIDATES)).isNull();
        // 파일의 단지가 제목의 단지와 딴판이면(제목에 다른 단지가 같이 적힌 글) 잇지 않는다
        assertThat(ApplyStatusMatcher.matchByTitle(title, "괴산동부", NOV16, POSTED, CANDIDATES)).isNull();
        // 제목에 두 공고의 단지가 함께 있으면 하나로 좁혀지지 않는다
        assertThat(ApplyStatusMatcher.matchByTitle("증평송산1, 증평송산5 신청현황", "증평송산A-5(B1BL)", NOV16, POSTED, CANDIDATES)).isNull();
    }

    @Test
    void 번호가_이어지는_다른_단지에는_잇지_않는다() {
        // 공고 제목의 "수서1" 자리가 "수서11"이면 다른 단지다
        List<Candidate> seoul = List.of(new Candidate(5575, NOV16, "수서역세권 A1BL 행복주택", "LH수서11 행복주택 예비입주자 모집공고"));
        assertThat(ApplyStatusMatcher.match("수서1", NOV16, POSTED, "", seoul)).isNull();
        // "양산물금1"과 "양산물금11"은 앞 글자가 다 같아도 다른 단지다
        List<Candidate> list = List.of(new Candidate(7001, NOV16, "양산물금11", "양산시 국민임대주택 예비입주자 모집"));
        assertThat(ApplyStatusMatcher.match("양산물금1", NOV16, POSTED, "", list)).isNull();
        assertThat(ApplyStatusMatcher.match("물금1", NOV16, POSTED, "양산시 접수현황", list)).isNull();
        assertThat(ApplyStatusMatcher.match("양산물금11", NOV16, POSTED, "", list)).isEqualTo(7001L);
    }

    @Test
    void 공고일을_모르면_글이_올라오기_전_60일_안의_공고만_본다() {
        List<Candidate> old = List.of(new Candidate(4001, LocalDate.of(2025, 11, 17), "청주율량 9",
                "청주시지역(청주율량9) 국민임대주택 예비입주자 모집공고"));
        assertThat(ApplyStatusMatcher.match("청주율량9", null, POSTED, "", old)).isNull();
        assertThat(ApplyStatusMatcher.match("청주율량9", null, POSTED, "", CANDIDATES)).isEqualTo(5606L);
        // 글보다 나중에 난 공고도 아니다
        assertThat(ApplyStatusMatcher.match("청주율량9", null, LocalDate.of(2026, 11, 1), "", CANDIDATES)).isNull();
    }
}
