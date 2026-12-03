package com.example.zipfit.service;

import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class ShNoticeCollectServiceTest {

    @Test
    void 제목의_날짜와_별개로_목록_셀에서_게시일을_읽는다() {
        var list = Jsoup.parse("""
                <table><tr><td><a>2026-12-01 행복주택 입주자 모집공고</a></td>
                <td>2026-12-03</td><td>925</td></tr></table>
                """);
        assertThat(ShNoticeCollectService.postDate(list.selectFirst("a")))
                .isEqualTo(java.time.LocalDate.of(2026, 12, 3).atStartOfDay());
    }

    @Test
    void 주택임대_게시판에서_기획안의_임대_공급_유형만_고른다() {
        for (String type : new String[]{"행복주택", "신혼희망 행복주택", "통합공공임대", "신혼희망 통합공공임대",
                "장기전세", "매입임대", "전세임대", "국민임대"}) {
            assertThat(ShNoticeCollectService.isRecruitment(type + " 입주자 모집공고")).isTrue();
        }
        assertThat(ShNoticeCollectService.isRecruitment("매입임대 운영기관 모집공고")).isFalse();
        assertThat(ShNoticeCollectService.isRecruitment("국민임대 분양전환 모집공고")).isFalse();
        assertThat(ShNoticeCollectService.isRecruitment("영구임대 입주자 모집공고")).isFalse();
        assertThat(ShNoticeCollectService.isRecruitment("미리내집 입주자 모집공고")).isFalse();
        assertThat(ShNoticeCollectService.isRecruitment("장기전세주택(미리내집) 입주자 모집공고")).isTrue();
        assertThat(ShNoticeCollectService.isRecruitment("신혼·신생아 매입 임대 입주자 모집공고")).isTrue();
        assertThat(ShNoticeCollectService.supplyType("신혼희망 행복주택 입주자 모집공고"))
                .isEqualTo("행복주택(신혼희망)");
        assertThat(ShNoticeCollectService.supplyType("장기전세주택(미리내집) 입주자 모집공고"))
                .isEqualTo("장기전세");
        assertThat(ShNoticeCollectService.isRecruitment("상가 입주자 모집공고")).isFalse();
    }

    @Test
    void 모집과_공고가_있고_제외_단어가_없는_제목을_수집한다() {
        assertThat(ShNoticeCollectService.isRecruitment("행복주택 입주자 모집 공고")).isTrue();
        assertThat(ShNoticeCollectService.isRecruitment("행복주택 일반 공고")).isFalse();
        assertThat(ShNoticeCollectService.isRecruitment("행복주택 입주자 모집")).isFalse();
        for (String excluded : new String[]{"당첨자", "발표", "결과", "계약", "변경", "안내"}) {
            assertThat(ShNoticeCollectService.isRecruitment("행복주택 입주자 모집공고 " + excluded)).isFalse();
        }
    }

    @Test
    void 상세_게시글의_첨부에서_모집_공고문_PDF를_우선한다() {
        var service = new ShNoticeCollectService(null, null, JsonMapper.builder().build());
        var detail = Jsoup.parse("""
                <script>
                initParam.downList = [
                  {"brdId":"GS0401","seq":"314144","fileSeq":"1","oriFileNm":"공급목록.pdf","fileTp":"A"},
                  {"brdId":"GS0401","seq":"314144","fileSeq":"2","oriFileNm":"모집공고.hwp","fileTp":"A"},
                  {"brdId":"GS0401","seq":"314145","fileSeq":"3","oriFileNm":"다른 공고문.pdf","fileTp":"A"},
                  {"brdId":"GS0401","seq":"314144","fileSeq":"4","oriFileNm":"[공고문] 입주자 모집 공고.PDF","fileTp":"A"}
                ];
                </script>
                """);

        assertThat(service.findPdf(detail, "314144").fileSeq()).isEqualTo("4");
        assertThat(service.findPdf(detail, "314146")).isNull();
    }
}
