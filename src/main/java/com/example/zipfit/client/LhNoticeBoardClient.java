package com.example.zipfit.client;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/**
 * LH 청약플러스 공지사항 게시판(청약 > 알려드려요 > 공지사항)을 읽는다. 신청현황 글과 첨부 파일을 받는 데 쓴다.
 * 공공데이터 API가 아니라 누리집 화면(HTML)이라 화면이 바뀌면 여기 정규식을 고쳐야 한다.
 * 로그인 없이 열리는 주소만 부르고, 요청 사이는 부르는 쪽(ApplyStatusJob)에서 쉰다.
 */
@Component
public class LhNoticeBoardClient {
    public static final String BASE = "https://apply.lh.or.kr";
    private static final String BOARD = BASE + "/lhapply/apply/noti/an";
    private static final DateTimeFormatter LIST_DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd");

    private static final Pattern ROW = Pattern.compile("<tr>(.*?)</tr>", Pattern.DOTALL);
    private static final Pattern TITLE = Pattern.compile(
            "data-id1=\"(\\d+)\"\\s+data-id2=\"(\\d+)\"\\s+class=\"slpaInfoBtn\">\\s*<span>(.*?)</span>", Pattern.DOTALL);
    private static final Pattern HOUSING_TYPE = Pattern.compile("<td class=\"mVw cate col2\">(.*?)</td>", Pattern.DOTALL);
    private static final Pattern POSTED = Pattern.compile("<td>\\s*(\\d{4}\\.\\d{2}\\.\\d{2})\\s*</td>");
    private static final Pattern ATTACHMENT = Pattern.compile(
            "href=\"/lhapply/lhFile\\.do\\?fileid=(\\d+)\"[^>]*>(.*?)</a>", Pattern.DOTALL);

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    // 목록의 글 한 줄
    public record Post(String bbsSn, String sysCd, String title, String housingType, LocalDate postedDate,
                       boolean hasFile) {
    }

    // 글에 붙은 파일 하나
    public record Attachment(String fileId, String fileName) {
    }

    // 게시일이 from~to인 글 목록(최대 100건). 기간을 길게 주면 뒤가 잘리므로 부르는 쪽에서 기간을 나눈다
    public List<Post> list(LocalDate from, LocalDate to) throws IOException, InterruptedException {
        return parseList(getText(BOARD + "/list.do?slBbsKdCd=03&mi=1079&listCo=100&startDt=" + from + "&endDt=" + to));
    }

    // 글 하나에 붙은 파일 목록
    public List<Attachment> attachments(String bbsSn, String sysCd) throws IOException, InterruptedException {
        return parseAttachments(getText(viewUrl(bbsSn, sysCd)));
    }

    // 첨부 파일 원본
    public byte[] download(String fileId) throws IOException, InterruptedException {
        HttpResponse<byte[]> response = http.send(request(BASE + "/lhapply/lhFile.do?fileid="
                + URLEncoder.encode(fileId, StandardCharsets.UTF_8)), HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() != 200) {
            throw new IOException("LH 첨부 파일 응답 " + response.statusCode());
        }
        return response.body();
    }

    // 사람이 열어 볼 글 주소
    public static String viewUrl(String bbsSn, String sysCd) {
        return BOARD + "/view.do?bbsSn=" + bbsSn + "&ccrCnntSysDsCd=" + sysCd + "&mi=1079";
    }

    static List<Post> parseList(String html) {
        List<Post> posts = new ArrayList<>();
        int start = html.indexOf("<tbody>");
        int end = html.indexOf("</tbody>", Math.max(start, 0));
        if (start < 0 || end < 0) {
            return posts;
        }
        Matcher row = ROW.matcher(html.substring(start, end));
        while (row.find()) {
            String cells = row.group(1);
            Matcher title = TITLE.matcher(cells);
            Matcher posted = POSTED.matcher(cells);
            if (!title.find()) {
                continue; // 글 줄이 아닌 줄(검색 결과 없음 등)
            }
            Matcher type = HOUSING_TYPE.matcher(cells);
            LocalDate postedDate = null;
            while (posted.find()) { // 번호 칸도 <td>숫자</td>라 날짜 모양만 고름
                postedDate = LocalDate.parse(posted.group(1), LIST_DATE);
            }
            posts.add(new Post(title.group(1), title.group(2), clean(title.group(3)),
                    type.find() ? clean(type.group(1)) : "", postedDate, cells.contains("listFileDown")));
        }
        return posts;
    }

    static List<Attachment> parseAttachments(String html) {
        List<Attachment> attachments = new ArrayList<>();
        Matcher link = ATTACHMENT.matcher(html);
        while (link.find()) {
            Attachment attachment = new Attachment(link.group(1), clean(link.group(2)));
            if (!attachments.contains(attachment)) {
                attachments.add(attachment);
            }
        }
        return attachments;
    }

    // 태그를 떼고 &amp; 같은 글자를 되돌린 뒤 공백을 하나로
    private static String clean(String html) {
        return HtmlUtils.htmlUnescape(html.replaceAll("<[^>]+>", " ")).replaceAll("[\\s\\u00A0]+", " ").strip();
    }

    private String getText(String url) throws IOException, InterruptedException {
        HttpResponse<String> response = http.send(request(url), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200) {
            throw new IOException("LH 공지사항 응답 " + response.statusCode());
        }
        return response.body();
    }

    private static HttpRequest request(String url) {
        return HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(30))
                .header("User-Agent", "Mozilla/5.0") // 서비스 이름이나 연락처는 싣지 않는다
                .GET().build();
    }
}
