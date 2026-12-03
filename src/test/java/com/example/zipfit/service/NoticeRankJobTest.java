package com.example.zipfit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import com.example.zipfit.domain.NoticeFile;
import com.example.zipfit.repository.NoticeRankRepository.RankRule;
import org.junit.jupiter.api.Test;

class NoticeRankJobTest { // 순위 추출에서 읽을 공고문 pdf를 고르는 규칙

    private static NoticeFile file(long id, String role, String name, boolean stored) {
        NoticeFile file = mock(NoticeFile.class);
        when(file.getId()).thenReturn(id);
        when(file.getFileRole()).thenReturn(role);
        when(file.getFileName()).thenReturn(name);
        when(file.getServerPath()).thenReturn(stored ? "data/" + id + ".pdf" : null);
        return file;
    }

    @Test
    void 단지별로_공고문이_따로_붙은_공고는_전부_읽는다() {
        // 5596: 영암용앙1과 영암·해남 지역 공고문이 따로 올라와, 하나만 읽으면 영암용앙1의 순위가 빠졌음
        NoticeFile first = file(25543, "공고문(PDF)", "(261116)영암용앙1국민임대예비입주자표준모집공고문.pdf", true);
        NoticeFile second = file(25545, "공고문(PDF)", "영암,해남지역_국민임대_예비입주자_모집공고문(20261116공고).pdf", true);

        assertThat(NoticeRankJob.pickPdfs(List.of(first, second))).containsExactly(first, second);
    }

    @Test
    void 공고문이_하나면_그것만_읽는다() {
        NoticeFile only = file(1, "공고문(PDF)", "모집공고문.pdf", true);
        NoticeFile attachment = file(2, "기타", "신청서.hwp", true);

        assertThat(NoticeRankJob.pickPdfs(List.of(only, attachment))).containsExactly(only);
    }

    @Test
    void 요약본은_같이_읽지_않는다() {
        NoticeFile full = file(18859, "공고문(PDF)", "장성군국민임대주택예비입주자모집공고문.pdf", true);
        NoticeFile summary = file(18860, "공고문(PDF)", "(요약)261116장성군국민임대주택예비입주자모집공고.pdf", true);

        assertThat(NoticeRankJob.pickPdfs(List.of(full, summary))).containsExactly(full);
    }

    @Test
    void 정정공고문이_있으면_고치기_전_공고문과_같이_읽지_않는다() {
        NoticeFile original = file(20, "공고문(PDF)", "모집공고문.pdf", true);
        NoticeFile other = file(21, "공고문(PDF)", "다른단지_모집공고문.pdf", true);
        NoticeFile correction = file(30, "정정공고문(PDF)", "정정공고문.pdf", true);

        assertThat(NoticeRankJob.pickPdfs(List.of(original, other, correction))).containsExactly(correction);
    }

    @Test
    void 아직_받지_않은_pdf는_읽지_않는다() {
        NoticeFile stored = file(1, "공고문(PDF)", "가단지_모집공고문.pdf", true);
        NoticeFile notStored = file(2, "공고문(PDF)", "나단지_모집공고문.pdf", false);

        assertThat(NoticeRankJob.pickPdfs(List.of(stored, notStored))).containsExactly(stored);
        assertThat(NoticeRankJob.pickPdfs(List.of(notStored))).isEmpty();
    }

    @Test
    void 공고문이_너무_많으면_하나만_읽는다() {
        List<NoticeFile> files = List.of(
                file(1, "공고문(PDF)", "가.pdf", true), file(2, "공고문(PDF)", "나.pdf", true),
                file(3, "공고문(PDF)", "다.pdf", true), file(4, "공고문(PDF)", "라.pdf", true));

        assertThat(NoticeRankJob.pickPdfs(files)).containsExactly(files.get(3)); // 요청 크기 한도를 넘지 않게. 나중에 올라온 것
    }

    private static NoticeRankExtraction.Rank rank(String complex, int rankNo) {
        return new NoticeRankExtraction.Rank(complex, "ALL", java.math.BigDecimal.ZERO, java.math.BigDecimal.valueOf(50),
                rankNo, "RESIDENCE", List.of("전라남도 영암군"), 0, "영암군 거주", "영암군에 거주하는 자", 7);
    }

    @Test
    void 순위_줄이_하나도_없는_단지를_찾는다() {
        // 5596: 공고문 두 개를 같이 보냈는데 모델이 영암용앙1 줄을 빠뜨렸음
        List<String> names = List.of("영암용앙2", "해남해리2 국민임대", "영암용앙1 국민임대주택");
        NoticeRankExtraction answer = new NoticeRankExtraction("RANKED", "", 0,
                List.of(rank("영암용앙2", 1), rank("영암용앙2", 2), rank("해남해리2 국민임대", 1)));

        assertThat(NoticeRankExtractService.uncoveredComplexes(answer, names)).containsExactly("영암용앙1 국민임대주택");
    }

    @Test
    void 모든_단지용_줄이_있거나_순위가_없는_공고는_빠진_단지로_보지_않는다() {
        List<String> names = List.of("가단지", "나단지");
        NoticeRankExtraction forAll = new NoticeRankExtraction("RANKED", "", 0, List.of(rank("ALL", 1), rank("가단지", 2)));
        NoticeRankExtraction firstCome = new NoticeRankExtraction("FIRST_COME", "선착순", 3, List.of());
        NoticeRankExtraction covered = new NoticeRankExtraction("RANKED", "", 0, List.of(rank("가단지", 1), rank("나단지", 1)));

        assertThat(NoticeRankExtractService.uncoveredComplexes(forAll, names)).isEmpty();
        assertThat(NoticeRankExtractService.uncoveredComplexes(firstCome, names)).isEmpty();
        assertThat(NoticeRankExtractService.uncoveredComplexes(covered, names)).isEmpty();
        assertThat(NoticeRankExtractService.uncoveredComplexes(covered, List.of())).isEmpty(); // 단지가 너무 많아 목록을 안 보낸 공고
    }

    @Test
    void 공고문이_여러_개일_때만_질문_끝에_안내가_붙는다() {
        List<NoticeRankPrompt.Complex> complexes = List.of(new NoticeRankPrompt.Complex("영암용앙1 국민임대주택", "영암군 삼호읍"));

        String single = NoticeRankPrompt.prompt(complexes);
        String several = NoticeRankPrompt.promptForSeveralFiles(complexes);

        assertThat(several).startsWith(single).contains("모든 파일에서 순위 기준을 찾습니다");
        assertThat(single).doesNotContain("공고문 파일이 여러 개");
    }

    @Test
    void 여러_pdf를_읽은_공고는_근거_쪽수를_비운다() {
        RankRule rule = new RankRule("영암용앙1", null, null, null, 1, "RESIDENCE", "전라남도 영암군", null,
                "영암군 거주", "영암군에 거주하는 자", 7);

        List<RankRule> rules = NoticeRankExtractService.withoutPages(List.of(rule));

        assertThat(rules).hasSize(1);
        assertThat(rules.get(0).quotePage()).isNull(); // 어느 공고문의 쪽인지 알 수 없음
        assertThat(rules.get(0).quote()).isEqualTo("영암군에 거주하는 자");
        assertThat(rules.get(0).regions()).isEqualTo("전라남도 영암군");
    }
}
