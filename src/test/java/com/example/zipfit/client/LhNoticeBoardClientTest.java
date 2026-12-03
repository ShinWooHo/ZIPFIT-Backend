package com.example.zipfit.client;

import com.example.zipfit.client.LhNoticeBoardClient.Attachment;
import com.example.zipfit.client.LhNoticeBoardClient.Post;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LhNoticeBoardClientTest { // LH 공지사항 화면(HTML)에서 글 목록과 첨부 파일 읽기

    private static final String LIST = """
            <table><thead><tr><th>번호</th></tr></thead><tbody>
            <tr>
             <td>187</td>
             <td class="mVw cate col1">LH</td>
             <td class="mVw cate col2">국민임대</td>
             <td class="mVw bbs_tit"><a href="javascript:" data-id1="9102432602" data-id2="02" class="slpaInfoBtn"><span>[신청현황 게시](&#39;26.11.16공고)청주시지역 국민임대주택 예비자 모집 신청현황</span></a></td>
             <td class="mVw cate col3"> 충북지역본부 </td>
             <td class="mVw">
              <a href="javascript:" class="listFileDown tbl_web2" data-id1="9102432602" data-id2="02"><img alt="첨부파일 있음"></a>
             </td>
             <td>2026.12.02</td>
             <td>208</td>
            </tr>
            <tr>
             <td>171</td>
             <td class="mVw cate col2">기타용지</td>
             <td class="mVw bbs_tit"><a href="javascript:" data-id1="7000019997" data-id2="01" class="slpaInfoBtn"><span>고양장항 상업시설용지 개찰결과 게시</span></a></td>
             <td class="mVw"></td>
             <td>2026.12.01</td>
             <td>48</td>
            </tr>
            </tbody></table>
            """;

    @Test
    void 목록에서_글_번호와_제목과_유형과_게시일을_읽는다() {
        List<Post> posts = LhNoticeBoardClient.parseList(LIST);

        assertThat(posts).hasSize(2);
        assertThat(posts.getFirst()).isEqualTo(new Post("9102432602", "02",
                "[신청현황 게시]('26.11.16공고)청주시지역 국민임대주택 예비자 모집 신청현황", "국민임대",
                LocalDate.of(2026, 12, 2), true));
        assertThat(posts.get(1).hasFile()).isFalse();
        assertThat(posts.get(1).housingType()).isEqualTo("기타용지");
        assertThat(LhNoticeBoardClient.parseList("<html>점검 중</html>")).isEmpty();
    }

    @Test
    void 글에서_첨부_파일_번호와_이름을_읽는다() {
        String view = """
                <ul><li><a href="/lhapply/lhFile.do?fileid=69727028">접수현황(게시용).pdf</a></li>
                <li><a href="/lhapply/lhFile.do?fileid=69727029">신청현황.xlsx</a></li></ul>
                """;

        assertThat(LhNoticeBoardClient.parseAttachments(view)).containsExactly(
                new Attachment("69727028", "접수현황(게시용).pdf"), new Attachment("69727029", "신청현황.xlsx"));
    }
}
