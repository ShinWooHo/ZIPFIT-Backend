package com.example.zipfit.service;

import com.example.zipfit.service.ApplyStatusExtraction.Row;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ApplyStatusExtractCheckTest { // 신청현황 추출 답을 저장하기 전 검사

    private static final String SOURCE = """
            청주시 국민임대주택 예비입주자 모집 신청현황[공고일:'26.11.16.] 접수일 : 2026.12.01.
            단지명 주택형 모집할 예비자수 신청자 청약률 비고
            청주율량9 36㎡ 90 명 478 명 531%
            46㎡ 70 명 603 명 861%
            총 합계 160 명 1,081 명
            """;
    private static final String TITLE = NoticeExtractService.compact("[신청현황 게시]('26.11.16공고)청주시지역 국민임대주택 예비자 모집 신청현황");

    private static ApplyStatusExtraction of(String date, Row... rows) {
        return new ApplyStatusExtraction(date, "FINAL", "모집할 예비자수", List.of(rows));
    }

    @Test
    void 단지명과_숫자가_파일에_있으면_통과한다() {
        ApplyStatusExtraction extraction = of("2026-11-16",
                new Row("청주율량9", "36㎡", "", 90, 478), new Row("청주율량9", "46㎡", "", 70, 603));

        assertThat(ApplyStatusExtractService.check(extraction, SOURCE, TITLE)).isEmpty();
        assertThat(ApplyStatusExtractService.check(of("", new Row("청주율량9", "합계", "", -1, 1081)), SOURCE, TITLE)).isEmpty();
        assertThat(ApplyStatusExtractService.check(of(""), SOURCE, TITLE)).isEmpty(); // 숫자 없는 파일
    }

    @Test
    void 파일에_없는_숫자나_단지명은_저장하지_않는다() {
        assertThat(ApplyStatusExtractService.check(of("", new Row("청주율량9", "36㎡", "", 90, 487)), SOURCE, TITLE))
                .anyMatch(problem -> problem.contains("파일에 없는 신청자 수"));
        assertThat(ApplyStatusExtractService.check(of("", new Row("청주율량9", "36㎡", "", 95, 478)), SOURCE, TITLE))
                .anyMatch(problem -> problem.contains("파일에 없는 모집 인원"));
        assertThat(ApplyStatusExtractService.check(of("", new Row("청주성화1", "36㎡", "", 90, 478)), SOURCE, TITLE))
                .anyMatch(problem -> problem.contains("파일과 제목에 없는 단지명"));
        assertThat(ApplyStatusExtractService.check(of("26.11.16", new Row("청주율량9", "36㎡", "", 90, 478)), SOURCE, TITLE))
                .anyMatch(problem -> problem.contains("공고일 형식이 아님"));
    }

    @Test
    void 다른_숫자의_일부인_자리는_파일에_있는_숫자로_치지_않는다() {
        // "90 명 478 명"을 붙여 읽으면 나오는 47·904, "1,081"의 81, "531%" 앞의 53
        for (int wrong : new int[]{47, 904, 81, 53, 108}) {
            assertThat(ApplyStatusExtractService.check(of("", new Row("청주율량9", "36㎡", "", 90, wrong)), SOURCE, TITLE))
                    .anyMatch(problem -> problem.contains("파일에 없는 신청자 수"));
        }
        assertThat(ApplyStatusExtractService.check(of("", new Row("청주율량9", "36㎡", "", 60, 478)), SOURCE, TITLE))
                .anyMatch(problem -> problem.contains("파일에 없는 모집 인원"));
    }

    @Test
    void 파일과_제목에_없는_공고일과_빈_답은_저장하지_않는다() {
        // 접수일(12.01)은 파일에 있지만 11.17은 어디에도 없다
        assertThat(ApplyStatusExtractService.check(of("2026-11-17", new Row("청주율량9", "36㎡", "", 90, 478)), SOURCE, TITLE))
                .anyMatch(problem -> problem.contains("파일과 제목에 없는 공고일"));
        assertThat(ApplyStatusExtractService.check(new ApplyStatusExtraction("", "FINAL", "", null), SOURCE, TITLE))
                .anyMatch(problem -> problem.contains("줄 목록이 없음"));
    }

    @Test
    void 스캔한_pdf는_두_모델의_공고일과_줄이_같을_때만_같다고_본다() {
        ApplyStatusExtraction a = of("2026-11-16", new Row("청주율량9", "36㎡", "", 90, 478));
        assertThat(ApplyStatusExtractService.sameNumbers(a, of("2026-11-16", new Row("청주율량 9", "36㎡", "", 90, 478)))).isTrue();
        assertThat(ApplyStatusExtractService.sameNumbers(a, of("2026-11-17", new Row("청주율량9", "36㎡", "", 90, 478)))).isFalse();
        assertThat(ApplyStatusExtractService.sameNumbers(a, of("2026-11-16", new Row("청주율량9", "36㎡", "", 90, 487)))).isFalse();
    }

    @Test
    void 신청자_수를_모집_인원으로_나눈다() {
        assertThat(ApplyStatusService.rate(478, 90)).isEqualByComparingTo(new BigDecimal("5.31"));
        assertThat(ApplyStatusService.rate(29, 30)).isEqualByComparingTo(new BigDecimal("0.97"));
        assertThat(ApplyStatusService.rate(10, 0)).isNull();
        assertThat(ApplyStatusService.rate(10, null)).isNull();
    }
}
