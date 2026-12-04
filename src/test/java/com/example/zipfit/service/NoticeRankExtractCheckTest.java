package com.example.zipfit.service;

import com.example.zipfit.repository.NoticeRankRepository.RankRule;
import com.example.zipfit.service.NoticeRankExtraction.Rank;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class NoticeRankExtractCheckTest { // 순위 추출 답을 저장하기 전 검사와 저장 줄 변환

    private static final String SOURCE = NoticeExtractService.compact("""
            ① 1순위 : 입주자모집공고일 현재 이천시에 거주하는 자
            ② 2순위 : 입주자모집공고일 현재 용인시, 광주시, 여주시, 안성시에 거주하는 자
            ③ 3순위 : 제1순위 및 제2순위에 해당되지 아니하는 자
            1순위 : 주택청약종합저축에 가입하여 24회 이상 납입한 사람
            본 공고는 선착순 동호지정 방식으로 계약합니다.
            """);
    private static final List<String> COMPLEXES = List.of("이천갈산3");
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal FIFTY = BigDecimal.valueOf(50);

    private static Rank residence(int rankNo, List<String> regions, String quote) {
        return new Rank("ALL", "ALL", ZERO, FIFTY, rankNo, "RESIDENCE", regions, 0, "거주", quote, 3);
    }

    private static NoticeRankExtraction ranked(Rank... ranks) {
        return new NoticeRankExtraction("RANKED", "", 0, List.of(ranks));
    }

    @Test
    void 근거와_지역이_공고문에_있으면_통과한다() {
        NoticeRankExtraction extraction = ranked(
                residence(1, List.of("경기도 이천시"), "1순위 : 입주자모집공고일 현재 이천시에 거주하는 자"),
                residence(2, List.of("경기도 용인시", "경기도 광주시"), "2순위 : 입주자모집공고일 현재 용인시, 광주시, 여주시, 안성시에 거주하는 자"),
                new Rank("이천갈산3", "ALL", ZERO, FIFTY, 3, "REST", List.of(), 0, "1·2순위가 아닌 사람",
                        "3순위 : 제1순위 및 제2순위에 해당되지 아니하는 자", 3),
                new Rank("ALL", "ALL", FIFTY, ZERO, 1, "SUBSCRIPTION", List.of(), 24, "24회 이상 납입",
                        "주택청약종합저축에 가입하여 24회 이상 납입한 사람", 3));

        assertThat(NoticeRankExtractService.check(extraction, SOURCE, COMPLEXES)).isEmpty();
    }

    @Test
    void 근거_문구가_원문에_없으면_저장하지_않는다() {
        NoticeRankExtraction extraction = ranked(residence(1, List.of("경기도 이천시"), "1순위 : 이천시 1년 이상 거주자"));

        assertThat(NoticeRankExtractService.check(extraction, SOURCE, COMPLEXES))
                .anyMatch(problem -> problem.contains("근거 문구가 원문에 없음"));
    }

    @Test
    void 공고문에_없는_지역이나_시도_없는_지역은_저장하지_않는다() {
        String quote = "1순위 : 입주자모집공고일 현재 이천시에 거주하는 자";

        assertThat(NoticeRankExtractService.check(ranked(residence(1, List.of("경기도 평택시"), quote)), SOURCE, COMPLEXES))
                .anyMatch(problem -> problem.contains("공고문에 없는 지역 이름"));
        assertThat(NoticeRankExtractService.check(ranked(residence(1, List.of("이천시"), quote)), SOURCE, COMPLEXES))
                .anyMatch(problem -> problem.contains("시·도로 시작하지 않는 지역 이름"));
        assertThat(NoticeRankExtractService.check(ranked(residence(1, List.of(), quote)), SOURCE, COMPLEXES))
                .anyMatch(problem -> problem.contains("거주 지역 이름이 빔"));
    }

    @Test
    void 목록에_없는_새_시도_이름은_공고문에_있을_때만_저장한다() {
        String source = NoticeExtractService.compact("1순위 : 전남광주통합특별시 남구에 거주하는 자 (가칭 동해통합특별시 포함)");
        String quote = "1순위 : 전남광주통합특별시 남구에 거주하는 자";

        assertThat(NoticeRankExtractService.check(
                ranked(residence(1, List.of("전남광주통합특별시 남구"), quote)), source, COMPLEXES)).isEmpty();
        assertThat(NoticeRankExtractService.check(
                ranked(residence(1, List.of("동해통합특별시 남구"), quote)), source, COMPLEXES)).isEmpty();
        // 공고문에 없는 시·도 이름, 시·도 모양이 아닌 이름은 거른다
        assertThat(NoticeRankExtractService.check(
                ranked(residence(1, List.of("호남통합특별시 남구"), quote)), source, COMPLEXES)).isNotEmpty();
        assertThat(NoticeRankExtractService.check(
                ranked(residence(1, List.of("남구 효천동"), quote)), source, COMPLEXES)).isNotEmpty();
    }

    @Test
    void 시도와_시군구가_맞지_않으면_저장하지_않는다() {
        String source = NoticeExtractService.compact("2순위 : 군위군, 고창군, 광산구에 거주하는 자");
        String quote = "2순위 : 군위군, 고창군, 광산구에 거주하는 자";

        // 군위군은 대구, 고창군은 전북
        assertThat(NoticeRankExtractService.check(ranked(residence(2, List.of("경상북도 군위군"), quote)), source, COMPLEXES))
                .anyMatch(problem -> problem.contains("시·도와 시·군·구가 맞지 않는 지역 이름"));
        assertThat(NoticeRankExtractService.check(ranked(residence(2, List.of("전남광주통합특별시 고창군"), quote)), source, COMPLEXES))
                .anyMatch(problem -> problem.contains("시·도와 시·군·구가 맞지 않는 지역 이름"));
        assertThat(NoticeRankExtractService.check(ranked(residence(2,
                List.of("대구광역시 군위군", "전북특별자치도 고창군", "전남광주통합특별시 광산구"), quote)), source, COMPLEXES)).isEmpty();
    }

    @Test
    void 단지_이름과_순위와_면적과_납입_횟수를_검사한다() {
        String quote = "1순위 : 입주자모집공고일 현재 이천시에 거주하는 자";
        Rank unknownComplex = new Rank("없는단지", "ALL", ZERO, ZERO, 1, "REST", List.of(), 0, "글", quote, 1);
        Rank badRank = new Rank("ALL", "ALL", ZERO, ZERO, 0, "REST", List.of(), 0, "글", quote, 1);
        Rank badArea = new Rank("ALL", "ALL", FIFTY, FIFTY, 1, "REST", List.of(), 0, "글", quote, 1);
        Rank noCount = new Rank("ALL", "ALL", ZERO, ZERO, 1, "SUBSCRIPTION", List.of(), 0, "글", quote, 1);

        assertThat(NoticeRankExtractService.check(ranked(unknownComplex), SOURCE, COMPLEXES))
                .anyMatch(problem -> problem.contains("단지 목록에 없는 이름"));
        assertThat(NoticeRankExtractService.check(ranked(badRank), SOURCE, COMPLEXES))
                .anyMatch(problem -> problem.contains("순위 숫자가 범위 밖"));
        assertThat(NoticeRankExtractService.check(ranked(badArea), SOURCE, COMPLEXES))
                .anyMatch(problem -> problem.contains("면적 범위가 이상함"));
        assertThat(NoticeRankExtractService.check(ranked(noCount), SOURCE, COMPLEXES))
                .anyMatch(problem -> problem.contains("청약 납입 횟수가 범위 밖"));
    }

    @Test
    void 선정_방식과_순위_줄이_어긋나면_저장하지_않는다() {
        assertThat(NoticeRankExtractService.check(ranked(), SOURCE, COMPLEXES))
                .anyMatch(problem -> problem.contains("순위 줄이 없음"));

        NoticeRankExtraction firstComeWithoutQuote = new NoticeRankExtraction("FIRST_COME", "추첨으로 뽑습니다", 1, List.of());
        assertThat(NoticeRankExtractService.check(firstComeWithoutQuote, SOURCE, COMPLEXES))
                .anyMatch(problem -> problem.contains("선착순 근거 문구가 원문에 없음"));

        NoticeRankExtraction firstCome = new NoticeRankExtraction("FIRST_COME", "선착순 동호지정 방식으로 계약합니다", 1, List.of());
        assertThat(NoticeRankExtractService.check(firstCome, SOURCE, COMPLEXES)).isEmpty();
    }

    @Test
    void 저장할_때_0으로_받은_칸은_비우고_ALL은_모든_단지로_바꾼다() {
        NoticeRankExtraction extraction = ranked(
                residence(1, List.of("경기도 용인시", " 경기도 광주시 "), "q"),
                new Rank("이천갈산3", "ALL", FIFTY, ZERO, 1, "SUBSCRIPTION", List.of(), 24, "24회 이상 납입", "q", 0));

        List<RankRule> rules = NoticeRankExtractService.toRules(extraction);

        assertThat(rules.get(0).complexName()).isNull();
        assertThat(rules.get(0).areaFrom()).isNull();
        assertThat(rules.get(0).areaBelow()).isEqualByComparingTo("50");
        assertThat(rules.get(0).regions()).isEqualTo("경기도 용인시, 경기도 광주시");
        assertThat(rules.get(0).minCount()).isNull();
        assertThat(rules.get(1).complexName()).isEqualTo("이천갈산3");
        assertThat(rules.get(1).areaFrom()).isEqualByComparingTo("50");
        assertThat(rules.get(1).areaBelow()).isNull();
        assertThat(rules.get(1).minCount()).isEqualTo(24);
        assertThat(rules.get(1).quotePage()).isNull();
    }

    @Test
    void 순위로_뽑지_않는_공고는_표시_줄_하나만_저장한다() {
        List<RankRule> rules = NoticeRankExtractService.toRules(
                new NoticeRankExtraction("FIRST_COME", "선착순 동호지정 방식으로 계약합니다", 2, List.of()));

        assertThat(rules).hasSize(1);
        assertThat(rules.getFirst().rankNo()).isNull();
        assertThat(rules.getFirst().kind()).isEqualTo("FIRST_COME");
        assertThat(rules.getFirst().quotePage()).isEqualTo(2);
    }

    @Test
    void 계층별_순위와_대학_소재지_기준을_검사한다() {
        String source = NoticeExtractService.compact("""
                3-1. 대학생 계층
                1순위 해당 주택건설지역(서울특별시)또는 연접지역(하남시, 구리시)이 거주지나 재학 중인 대학 소재지인 자
                """);
        String quote = "해당 주택건설지역(서울특별시)또는 연접지역(하남시, 구리시)이 거주지나 재학 중인 대학 소재지인 자";
        Rank place = new Rank("ALL", "대학생", ZERO, ZERO, 1, "PLACE", List.of("서울특별시", "경기도 하남시", "경기도 구리시"),
                0, "서울·하남·구리가 거주지나 재학 중인 대학 소재지", quote, 7);
        assertThat(NoticeRankExtractService.check(ranked(place), source, COMPLEXES)).isEmpty();

        List<RankRule> rules = NoticeRankExtractService.toRules(ranked(place));
        assertThat(rules.getFirst().segment()).isEqualTo("대학생");
        assertThat(rules.getFirst().regions()).isEqualTo("서울특별시, 경기도 하남시, 경기도 구리시");

        // 공고문에 없는 계층 이름, 지역이 빈 장소 기준, 문장이 빈 장소 기준
        Rank unknownSegment = new Rank("ALL", "사회초년생", ZERO, ZERO, 1, "PLACE", List.of("서울특별시"), 0, "글", quote, 7);
        Rank noRegion = new Rank("ALL", "대학생", ZERO, ZERO, 1, "PLACE", List.of(), 0, "글", quote, 7);
        Rank noText = new Rank("ALL", "대학생", ZERO, ZERO, 1, "PLACE", List.of("서울특별시"), 0, "", quote, 7);
        assertThat(NoticeRankExtractService.check(ranked(unknownSegment), source, COMPLEXES))
                .anyMatch(problem -> problem.contains("공고문에 없는 계층 이름"));
        assertThat(NoticeRankExtractService.check(ranked(noRegion), source, COMPLEXES))
                .anyMatch(problem -> problem.contains("거주 지역 이름이 빔"));
        assertThat(NoticeRankExtractService.check(ranked(noText), source, COMPLEXES))
                .anyMatch(problem -> problem.contains("기준 문장이 빔"));
        // 직장만 보는 순위(근거 문구에 거주가 없음)를 장소 기준으로 받지 않는다
        String workSource = NoticeExtractService.compact("1순위 음성군에 소재하는 사업장에 근무하는 근로소득자");
        Rank workOnly = new Rank("ALL", "ALL", ZERO, ZERO, 1, "PLACE", List.of("충청북도 음성군"), 0, "음성군 사업장 근무",
                "음성군에 소재하는 사업장에 근무하는 근로소득자", 2);
        assertThat(NoticeRankExtractService.check(ranked(workOnly), workSource, COMPLEXES))
                .anyMatch(problem -> problem.contains("거주지를 인정한다는 말이 근거 문구에 없음"));
        // 계층 구분이 없는 줄은 segment가 null로 저장된다
        Rank all = new Rank("ALL", "ALL", ZERO, ZERO, 1, "PLACE", List.of("서울특별시"), 0, "글", quote, 7);
        assertThat(NoticeRankExtractService.toRules(ranked(all)).getFirst().segment()).isNull();
    }

    @Test
    void 한_번만_나오는_근거_문구를_다른_계층에_가져다_쓰면_저장하지_않는다() {
        String quote = "해당 주택건설지역(서울특별시)이 거주지나 소득 근거지인 자";
        String rest = "제1순위에 해당되지 않는 자";
        String once = NoticeExtractService.compact("신혼부부 1순위 " + quote + " 2순위 " + rest + " 주거급여수급자 입주자 선정 순서 추첨");
        Rank couple = new Rank("ALL", "신혼부부", ZERO, ZERO, 1, "PLACE", List.of("서울특별시"), 0, "서울 거주지나 소득 근거지", quote, 11);
        Rank borrowed = new Rank("ALL", "주거급여수급자", ZERO, ZERO, 1, "PLACE", List.of("서울특별시"), 0, "서울 거주지나 소득 근거지", quote, 11);
        assertThat(NoticeRankExtractService.check(ranked(couple, borrowed), once, COMPLEXES))
                .anyMatch(problem -> problem.contains("한 번만 나오는 근거 문구를 여러 계층에 씀"));

        // 계층마다 같은 문장이 따로 적힌 공고는 맞는 답
        String twice = once + NoticeExtractService.compact("주거급여수급자 1순위 " + quote);
        assertThat(NoticeRankExtractService.check(ranked(couple, borrowed), twice, COMPLEXES)).isEmpty();

        // "앞 순위에 해당하지 않는 자"는 계층마다 같은 문구를 써도 된다
        Rank coupleRest = new Rank("ALL", "신혼부부", ZERO, ZERO, 2, "REST", List.of(), 0, "1순위가 아닌 사람", rest, 11);
        Rank youthRest = new Rank("ALL", "주거급여수급자", ZERO, ZERO, 2, "REST", List.of(), 0, "1순위가 아닌 사람", rest, 11);
        String restTwice = once + NoticeExtractService.compact("주거급여수급자 2순위 " + rest);
        assertThat(NoticeRankExtractService.check(ranked(coupleRest, youthRest), restTwice, COMPLEXES)).isEmpty();
    }

    @Test
    void 계산을_틀리게_만드는_답은_저장하지_않는다() {
        String source = NoticeExtractService.compact("1순위 주택청약종합저축을 12회 이상 납입한 자 2순위 제1순위에 해당되지 않는 자 고령자 계층");
        // 근거 문구의 횟수(12)와 다른 납입 횟수
        Rank wrongCount = new Rank("ALL", "ALL", ZERO, ZERO, 1, "SUBSCRIPTION", List.of(), 24, "24회 이상 납입",
                "주택청약종합저축을 12회 이상 납입한 자", 1);
        assertThat(NoticeRankExtractService.check(ranked(wrongCount), source, COMPLEXES))
                .anyMatch(problem -> problem.contains("근거 문구에 없는 청약 납입 횟수"));
        Rank count = new Rank("ALL", "ALL", ZERO, ZERO, 1, "SUBSCRIPTION", List.of(), 12, "12회 이상 납입",
                "주택청약종합저축을 12회 이상 납입한 자", 1);
        assertThat(NoticeRankExtractService.check(ranked(count), source, COMPLEXES)).isEmpty();

        // "앞 순위가 아닌 사람"이 1순위
        Rank firstRest = new Rank("ALL", "ALL", ZERO, ZERO, 1, "REST", List.of(), 0, "그 밖", "제1순위에 해당되지 않는 자", 1);
        assertThat(NoticeRankExtractService.check(ranked(firstRest), source, COMPLEXES))
                .anyMatch(problem -> problem.contains("앞 순위가 없는데 나머지 순위임"));

        // 공통 줄과 계층 줄이 섞임
        Rank senior = new Rank("ALL", "고령자", ZERO, ZERO, 2, "REST", List.of(), 0, "그 밖", "제1순위에 해당되지 않는 자", 1);
        assertThat(NoticeRankExtractService.check(ranked(count, senior), source, COMPLEXES))
                .anyMatch(problem -> problem.contains("공통 줄과 계층별 줄이 섞여 있음"));

        // 공고문에 1순위가 있는데 순위 기준이 없다고 답함
        NoticeRankExtraction notStated = new NoticeRankExtraction("NOT_STATED", "", 0, List.of());
        assertThat(NoticeRankExtractService.check(notStated, source, COMPLEXES))
                .anyMatch(problem -> problem.contains("순위 기준이 없다고 함"));
        assertThat(NoticeRankExtractService.check(notStated, NoticeExtractService.compact("배점이 높은 순으로 선정"), COMPLEXES))
                .isEmpty();
    }

    @Test
    void 지역_이름은_온전한_이름으로_공고문에_있어야_한다() {
        // "서구"는 "달서구" 안에, "양주시"는 "남양주시" 안에, "동구"는 "남동구" 안에만 있으면 없는 이름
        String source = NoticeExtractService.compact("1순위 : 대구광역시 달서구, 경기도 남양주시, 인천광역시 남동구에 거주하는 자");
        String quote = "대구광역시 달서구, 경기도 남양주시, 인천광역시 남동구에 거주하는 자";
        for (String wrong : List.of("대구광역시 서구", "경기도 양주시", "인천광역시 동구")) {
            assertThat(NoticeRankExtractService.check(ranked(residence(1, List.of(wrong), quote)), source, COMPLEXES))
                    .anyMatch(problem -> problem.contains("공고문에 없는 지역 이름"));
        }
        for (String right : List.of("대구광역시 달서구", "경기도 남양주시", "인천광역시 남동구")) {
            assertThat(NoticeRankExtractService.check(ranked(residence(1, List.of(right), quote)), source, COMPLEXES)).isEmpty();
        }
        // 시·도 바로 뒤에 붙어 적힌 이름("대구광역시서구")과 긴 이름 옆에 따로 적힌 이름은 있는 이름
        String both = NoticeExtractService.compact("1순위 : 대구광역시 서구, 달서구 및 남양주시, 양주시에 거주하는 자");
        String bothQuote = "대구광역시 서구, 달서구 및 남양주시, 양주시에 거주하는 자";
        assertThat(NoticeRankExtractService.check(
                ranked(residence(1, List.of("대구광역시 서구", "경기도 양주시"), bothQuote)), both, COMPLEXES)).isEmpty();
        // 시·도만 적은 지역은 그 시·도가 어떤 이름으로든 공고문에 있어야 한다
        assertThat(NoticeRankExtractService.check(ranked(residence(1, List.of("경기도"), quote)), source, COMPLEXES)).isEmpty();
        assertThat(NoticeRankExtractService.check(ranked(residence(1, List.of("부산광역시"), quote)), source, COMPLEXES))
                .anyMatch(problem -> problem.contains("공고문에 없는 지역 이름"));
    }

    @Test
    void 계층_줄의_근거_문구는_그_계층의_절에_있어야_한다() {
        String youthQuote = "해당 주택건설지역(서울특별시)이 거주지나 소득 근거지인 자";
        String coupleQuote = "신청자 본인 또는 배우자가 해당 주택건설지역(서울특별시)이 거주지나 소득 근거지인 자";
        String source = NoticeExtractService.compact("3-2. 청년 계층 1순위 " + youthQuote
                + " 3-3. 신혼부부 계층 1순위 " + coupleQuote + " 3-4. 주거급여수급자 입주자 선정 순서 추첨");
        Rank youth = new Rank("ALL", "청년", ZERO, ZERO, 1, "PLACE", List.of("서울특별시"), 0, "서울 거주지나 소득 근거지", youthQuote, 7);
        Rank couple = new Rank("ALL", "신혼부부", ZERO, ZERO, 1, "PLACE", List.of("서울특별시"), 0, "서울 거주지나 소득 근거지", coupleQuote, 9);
        assertThat(NoticeRankExtractService.check(ranked(youth, couple), source, COMPLEXES)).isEmpty();

        // 순위가 없는 계층에 옆 계층의 문구를 글자만 조금 줄여 붙인 답
        Rank borrowed = new Rank("ALL", "주거급여수급자", ZERO, ZERO, 1, "PLACE", List.of("서울특별시"), 0, "서울 거주지나 소득 근거지",
                "배우자가 해당 주택건설지역(서울특별시)이 거주지나 소득 근거지인 자", 9);
        assertThat(NoticeRankExtractService.check(ranked(youth, couple, borrowed), source, COMPLEXES))
                .anyMatch(problem -> problem.contains("근거 문구가 다른 계층의 절에 있음"));
    }

    @Test
    void 순위_체계가_둘인_공고는_먼저_적용되는_체계를_안내로만_받는다() {
        String source = NoticeExtractService.compact("""
                입주자격완화 순위 → 일반공급 순위 → 추첨 순으로 입주자를 선정합니다.
                청년 계층 입주자격완화 1순위 : 일반 입주자격을 모두 갖춘 자
                청년 계층 일반공급 순위 1순위 : 인천광역시에 거주하거나 인천광역시 소재 직장에 재직 중인 자
                2순위 : 1순위에 해당하지 않는 자
                """);
        Rank place = new Rank("ALL", "청년", ZERO, ZERO, 1, "PLACE", List.of("인천광역시"), 0, "인천 거주 또는 재직",
                "1순위 : 인천광역시에 거주하거나 인천광역시 소재 직장에 재직 중인 자", 5);
        Rank rest = new Rank("ALL", "청년", ZERO, ZERO, 2, "REST", List.of(), 0, "1순위가 아닌 사람",
                "2순위 : 1순위에 해당하지 않는 자", 5);
        Rank relaxed = new Rank("ALL", "청년", ZERO, ZERO, 1, "OTHER", List.of(), 0, "일반 입주자격을 갖춘 사람",
                "입주자격완화 1순위 : 일반 입주자격을 모두 갖춘 자", 5);
        String note = "입주자격완화 순위가 먼저 적용되고, 그 순위가 같은 사람끼리 아래 순위로 뽑습니다.";
        String noteQuote = "입주자격완화 순위 → 일반공급 순위 → 추첨 순으로 입주자를 선정합니다.";

        // 안내 없이 일반공급 순위만 보내면 먼저 적용되는 체계가 화면에서 사라진다
        assertThat(NoticeRankExtractService.check(ranked(place, rest), source, COMPLEXES))
                .anyMatch(problem -> problem.contains("먼저 적용되는 체계의 안내가 없음"));
        // 두 체계를 한 계층에 섞으면 완화 1순위와 지역 1순위가 같은 순위의 대안 조건으로 읽힌다
        assertThat(NoticeRankExtractService.check(
                new NoticeRankExtraction("RANKED", "", 0, List.of(relaxed, place, rest), note, noteQuote), source, COMPLEXES))
                .anyMatch(problem -> problem.contains("두 순위 체계가 한 계층에 섞여 있음"));
        assertThat(NoticeRankExtractService.check(
                new NoticeRankExtraction("RANKED", "", 0, List.of(place, rest), note, "완화 순위를 먼저 적용합니다"), source, COMPLEXES))
                .anyMatch(problem -> problem.contains("먼저 적용되는 순위 체계의 근거 문구가 원문에 없음"));

        // 안내는 있는데 완화 순위 줄만 있으면 거주지로 가르는 순위가 통째로 빠진 것
        Rank relaxedOnly = new Rank("ALL", "청년", ZERO, ZERO, 1, "OTHER", List.of(), 0, "일반 입주자격을 갖춘 사람",
                "입주자격완화 1순위 : 일반 입주자격을 모두 갖춘 자", 5);
        assertThat(NoticeRankExtractService.check(
                new NoticeRankExtraction("RANKED", "", 0, List.of(relaxedOnly), note, noteQuote), source, COMPLEXES))
                .anyMatch(problem -> problem.contains("일반공급 순위 줄이 없음"));

        NoticeRankExtraction good = new NoticeRankExtraction("RANKED", "", 0, List.of(place, rest), note, noteQuote);
        assertThat(NoticeRankExtractService.check(good, source, COMPLEXES)).isEmpty();
        // 일반공급 순위 안의 문장 기준 줄은 두 체계를 섞은 것이 아니다
        Rank regionalOther = new Rank("ALL", "청년", ZERO, ZERO, 2, "OTHER", List.of(), 0, "1순위가 아닌 사람",
                "2순위 : 1순위에 해당하지 않는 자", 5);
        assertThat(NoticeRankExtractService.check(
                new NoticeRankExtraction("RANKED", "", 0, List.of(place, regionalOther), note, noteQuote), source, COMPLEXES))
                .isEmpty();

        // 안내는 순위 숫자가 없는 표시 줄로 저장해서 순위 계산에는 들어가지 않는다
        List<RankRule> rules = NoticeRankExtractService.toRules(good);
        assertThat(rules).hasSize(3);
        assertThat(rules.getLast().kind()).isEqualTo(NoticeRankSchema.PRIOR);
        assertThat(rules.getLast().rankNo()).isNull();
        assertThat(rules.getLast().text()).isEqualTo(note);
        assertThat(rules.getLast().quote()).isEqualTo(noteQuote);
    }

    @Test
    void 순위_체계가_하나뿐인_공고는_안내_줄을_만들지_않는다() {
        List<RankRule> rules = NoticeRankExtractService.toRules(
                ranked(residence(1, List.of("경기도 이천시"), "1순위 : 입주자모집공고일 현재 이천시에 거주하는 자")));

        assertThat(rules).hasSize(1);
        assertThat(rules.getFirst().kind()).isEqualTo("RESIDENCE");
    }

    @Test
    void 완화_순위만_적용되는_계층이_있는_공고는_그_계층의_줄도_있어야_한다() {
        String source = NoticeExtractService.compact("""
                대학생 계층 순위
                입주자격완화 순위 1순위 행복주택 일반 입주자격을 충족하는 자
                일반공급 순위 1순위 인천광역시가 거주지나 재학 중인 대학 소재지인 자
                경쟁 시 입주자 선정기준 : 입주자격완화 순위 → 일반공급 순위 → 추첨
                고령자 계층 순위
                입주자격완화 순위 1순위 행복주택 일반 입주자격을 충족하는 자
                경쟁 시 입주자 선정기준 : 입주자격완화 순위 → 추첨
                """);
        Rank student = new Rank("ALL", "대학생", ZERO, ZERO, 1, "PLACE", List.of("인천광역시"), 0, "인천 거주 또는 재학",
                "1순위 인천광역시가 거주지나 재학 중인 대학 소재지인 자", 7);
        Rank senior = new Rank("ALL", "고령자", ZERO, ZERO, 1, "OTHER", List.of(), 0, "일반 입주자격을 갖춘 사람",
                "1순위 행복주택 일반 입주자격을 충족하는 자", 9);
        String note = "입주자격완화 순위가 먼저 적용되고, 그 순위가 같은 사람끼리 일반공급 순위로 뽑습니다.";
        String noteQuote = "경쟁 시 입주자 선정기준 : 입주자격완화 순위 → 일반공급 순위 → 추첨";

        assertThat(NoticeRankExtractService.check(
                new NoticeRankExtraction("RANKED", "", 0, List.of(student), note, noteQuote), source, COMPLEXES))
                .anyMatch(problem -> problem.contains("먼저 적용되는 순위만 있는 계층의 줄이 없음"));
        assertThat(NoticeRankExtractService.check(
                new NoticeRankExtraction("RANKED", "", 0, List.of(student, senior), note, noteQuote), source, COMPLEXES))
                .isEmpty();
    }

    @Test
    void 거주지를_인정한다는_말은_근거_문구_바로_뒤_같은_문장에_있어도_된다() {
        String source = NoticeExtractService.compact("""
                1순위 해당 주택건설지역(인천광역시)이 거주지나 소득 근거지인 자
                2순위 해당 주택건설지역이 속한 지역으로서 1순위
                에 해당되지 않는 지역(경기도)이 거주지나 소득 근거지인 자
                3순위 제1,2순위에 해당되지 않는 자
                4순위 경기도에 소재한 사업장에
                재직 중인 자
                5순위 서울특별시에 소재한 대학에 재학 중인 자
                ※ 거주지는 주민등록표등본을 기준으로 합니다.
                """);

        // 문장이 줄을 넘어가서 모델이 앞줄만 옮긴 경우
        assertThat(NoticeRankExtractService.mentionsResidence("해당 주택건설지역이 속한 지역으로서 1순위", 2, source)).isTrue();
        // 뒤 문장에 거주가 없거나 다음 순위로 넘어간 뒤에야 나오면 인정하지 않는다
        assertThat(NoticeRankExtractService.mentionsResidence("경기도에 소재한 사업장에", 4, source)).isFalse();
        assertThat(NoticeRankExtractService.mentionsResidence("공고문에 없는 문구", 1, source)).isFalse();
        // 문구가 "1순위에 해당되지 않는" 바로 앞에서 끊겨도 그 말은 다음 순위의 시작이 아니다
        assertThat(NoticeRankExtractService.mentionsResidence("2순위 해당 주택건설지역이 속한 지역으로서", 2, source)).isTrue();
        // 마지막 순위 줄 뒤의 주석에 나오는 거주는 그 순위의 조건이 아니다
        assertThat(NoticeRankExtractService.mentionsResidence("5순위 서울특별시에 소재한 대학에", 5, source)).isFalse();

        // 실제 공고문(5566) 문장: 문구가 "1순위에 해당되지"에서 끊기고 바로 뒤에 "1순위 이외의"가 또 나온다
        String real = NoticeExtractService.compact("""
                2순위 해당 주택건설지역이 속한 주택공급에 관한 규칙 제4조제3항 각호의 지역으로서 1순위에 해당되지
                않는 지역(1순위 이외의 경기도지역, 서울특별시, 인천광역시)이 거주지나 소득 근거지인 자
                3순위 제1,2순위에 해당되지 않는 자
                """);
        assertThat(NoticeRankExtractService.mentionsResidence(
                "해당 주택건설지역이 속한 주택공급에 관한 규칙 제4조제3항 각호의 지역으로서 1순위에 해당되지", 2, real)).isTrue();
    }

    @Test
    void 순위_체계가_둘인지는_이름이_아니라_차례로_적용한다는_표현으로_찾는다() {
        // 이름이 다른 순위 둘이 화살표로 이어지거나, 어느 순위가 먼저 적용된다고 적혀 있으면 둘이다
        assertThat(NoticeRankExtractService.priorSystemOf(NoticeExtractService.compact(
                "경쟁 시 입주자 선정기준 : 입주자격 완화 순위 → 일반공급 순위 → 추첨"))).isEqualTo("입주자격완화순위");
        assertThat(NoticeRankExtractService.priorSystemOf(NoticeExtractService.compact(
                "선정 순서 : 우선공급 순위 → 일반공급 순위 → 추첨"))).isEqualTo("우선공급순위");
        assertThat(NoticeRankExtractService.priorSystemOf(NoticeExtractService.compact(
                "※ 자격완화 순위가 먼저 적용되며, 그다음 거주지 순위를 적용합니다."))).isEqualTo("자격완화순위");

        // 순위 다음이 배점·추첨이면 순위 체계는 하나다 (실제 공고문에 나오는 표현)
        assertThat(NoticeRankExtractService.priorSystemOf(NoticeExtractService.compact(
                "입주자 선정 순서 : 순위 → 배점 → 추첨"))).isNull();
        assertThat(NoticeRankExtractService.priorSystemOf(NoticeExtractService.compact(
                "일반공급 순위 → 추첨, 일반공급 순위 → 주거약자용 배점"))).isNull();
        assertThat(NoticeRankExtractService.priorSystemOf(NoticeExtractService.compact(
                "예비입주자 순위 → 예비입주자 순위"))).isNull();

        String source = NoticeExtractService.compact(
                "입주자격완화 순위 → 일반공급 순위 → 추첨. 고령자 : 입주자격 완화 순위 → 추첨");
        assertThat(NoticeRankExtractService.hasPriorOnlySegment(source, "입주자격완화순위")).isTrue();
        assertThat(NoticeRankExtractService.hasPriorOnlySegment(
                NoticeExtractService.compact("입주자격완화 순위 → 일반공급 순위 → 추첨"), "입주자격완화순위")).isFalse();
    }

    @Test
    void 한_순위에_문장_기준과_지역_기준이_같이_있으면_공고문_표현과_상관없이_저장하지_않는다() {
        // 순위 체계가 둘이라는 표현이 공고문에 없어도, 답의 모양만으로 두 체계를 합친 것을 잡는다
        String source = NoticeExtractService.compact("""
                청년 계층 자격 순위 1순위 : 일반 입주자격을 모두 갖춘 자
                청년 계층 지역 순위 1순위 : 인천광역시에 거주하는 자
                2순위 : 1순위에 해당하지 않는 자
                """);
        Rank relaxed = new Rank("ALL", "청년", ZERO, ZERO, 1, "OTHER", List.of(), 0, "일반 입주자격을 갖춘 사람",
                "1순위 : 일반 입주자격을 모두 갖춘 자", 5);
        Rank local = new Rank("ALL", "청년", ZERO, ZERO, 1, "RESIDENCE", List.of("인천광역시"), 0, "인천 거주",
                "1순위 : 인천광역시에 거주하는 자", 5);
        Rank rest = new Rank("ALL", "청년", ZERO, ZERO, 2, "REST", List.of(), 0, "1순위가 아닌 사람",
                "2순위 : 1순위에 해당하지 않는 자", 5);
        Rank otherSecond = new Rank("ALL", "청년", ZERO, ZERO, 2, "OTHER", List.of(), 0, "연접한 시·군 거주",
                "2순위 : 1순위에 해당하지 않는 자", 5);

        assertThat(NoticeRankExtractService.check(ranked(relaxed, local, rest), source, COMPLEXES))
                .anyMatch(problem -> problem.contains("두 순위 체계가 한 계층에 섞여 있음"));
        // 순위 숫자가 다르면 한 체계 안의 문장 기준이다
        assertThat(NoticeRankExtractService.checkMixedKinds(List.of(local, otherSecond))).isEmpty();
        // 면적이 다른 줄끼리는 섞인 것이 아니다 (국민임대 50㎡ 미만·이상)
        Rank small = new Rank("ALL", "청년", ZERO, FIFTY, 1, "OTHER", List.of(), 0, "연접한 시·군 거주", "x", 5);
        Rank large = new Rank("ALL", "청년", FIFTY, ZERO, 1, "SUBSCRIPTION", List.of(), 24, "24회 이상 납입", "y", 5);
        assertThat(NoticeRankExtractService.checkMixedKinds(List.of(small, large))).isEmpty();
    }

    @Test
    void 순위_체계가_둘인_공고에서_먼저_적용되는_체계의_줄만_보내면_저장하지_않는다() {
        String source = NoticeExtractService.compact("""
                입주자격완화 순위 → 일반공급 순위 → 추첨 순으로 입주자를 선정합니다.
                청년 계층 입주자격완화 순위 1순위 일반 입주자격을 충족하는 자 2순위 완화 입주자격(2순위)을 충족하는 자
                3순위 완화 입주자격(3순위)을 충족하는 자
                신혼부부 계층 입주자격완화 순위 1순위 일반 입주자격을 충족하는 자 2순위 완화 입주자격(2순위)을 충족하는 자
                3순위 완화 입주자격(3순위)을 충족하는 자
                일반공급 순위 1순위 : 수원시에 거주하는 자
                """);
        List<Rank> six = new java.util.ArrayList<>();
        for (String segment : List.of("청년", "신혼부부")) {
            six.add(new Rank("ALL", segment, ZERO, ZERO, 1, "OTHER", List.of(), 0, "일반 자격", "1순위 일반 입주자격을 충족하는 자", 5));
            six.add(new Rank("ALL", segment, ZERO, ZERO, 2, "OTHER", List.of(), 0, "완화 2순위", "2순위 완화 입주자격(2순위)을 충족하는 자", 5));
            six.add(new Rank("ALL", segment, ZERO, ZERO, 3, "OTHER", List.of(), 0, "완화 3순위", "3순위 완화 입주자격(3순위)을 충족하는 자", 5));
        }
        String note = "입주자격완화 순위가 먼저 적용됩니다.";
        String noteQuote = "입주자격완화 순위 → 일반공급 순위 → 추첨 순으로 입주자를 선정합니다.";

        assertThat(NoticeRankExtractService.check(
                new NoticeRankExtraction("RANKED", "", 0, six, note, noteQuote), source, COMPLEXES))
                .anyMatch(problem -> problem.contains("일반공급 순위 줄이 없음"));
    }
}
