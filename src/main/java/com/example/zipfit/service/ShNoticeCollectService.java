package com.example.zipfit.service;

import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.NoticeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.unit.DataSize;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class ShNoticeCollectService {

    private static final String HOST = "https://www.i-sh.co.kr";
    private static final String BOARD = HOST + "/app/lay2/program/S48T1581C563/www/brd/m_247/";
    private static final String RENT = "?multi_itm_seq=2";
    // 행복주택과 통합공공임대는 신혼희망 세부 유형도 같은 이름을 포함한다.
    private static final List<String> PLANNED_TYPES = List.of("행복주택", "통합공공임대", "장기전세",
            "매입임대", "전세임대", "국민임대");
    private static final List<String> NON_TENANT_RECRUITMENT = List.of("주택매입공고", "매입공고", "매입사업자",
            "협약사업자", "운영기관모집", "사업자모집");
    private static final Pattern DETAIL_CALL = Pattern.compile("getDetailView\\('([0-9]+)'\\)");
    private static final Pattern ATTACHMENTS =
            Pattern.compile("initParam\\.downList\\s*=\\s*(\\[.*?\\])\\s*;", Pattern.DOTALL);
    private static final List<String> EXCLUDED = List.of("당첨자", "발표", "결과", "계약", "변경", "안내");
    private static final Duration TIMEOUT = Duration.ofSeconds(15);
    // SH 목록은 Jsoup 기본 요청에 오류 페이지로 리다이렉트했다. HTTP 요청과 HTML 파싱을 분리한다.
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();

    private final NoticeRepository noticeRepository;
    private final ShNoticeUploadService uploadService;
    private final ObjectMapper objectMapper;

    @Value("${zipfit.notice-schedule.sh-pages:3}")
    private int pages;

    @Value("${spring.servlet.multipart.max-file-size:20MB}")
    private DataSize maxPdfSize;

    public int collect(int limit) {
        int registered = 0;
        for (int page = 1; page <= pages && registered < limit; page++) {
            try {
                registered += collectPage(page, limit - registered);
            } catch (IOException e) {
                log.warn("SH 주택임대 목록 {} 페이지 수집 실패", page, e);
            }
        }
        return registered;
    }

    private int collectPage(int page, int limit) throws IOException {
        int registered = 0;
        Document list = fetchHtml(BOARD + "list.do" + RENT + "&page=" + page);
        if (list.selectFirst("form#mainform") == null) {
            throw new IOException("SH 공고 목록 양식을 찾을 수 없습니다.");
        }
        // SH 목록의 테이블과 폼 구조를 파싱하면 상세 링크가 폼 밖에 위치할 수 있다.
        for (Element link : list.select("a[onclick*=getDetailView]")) {
            Matcher call = DETAIL_CALL.matcher(link.attr("onclick"));
            link.select(".icoNew").remove();
            String title = link.text();
            if (call.find() && isRecruitment(title) && collectNotice(call.group(1), title, postDate(link))) {
                registered++;
                if (registered == limit) return registered;
            }
        }
        return registered;
    }

    static boolean isRecruitment(String title) {
        String compact = title.replaceAll("\\s+", "");
        return compact.contains("모집") && compact.contains("공고")
                && EXCLUDED.stream().noneMatch(compact::contains)
                && supplyTypeFromCompactTitle(compact) != null
                && NON_TENANT_RECRUITMENT.stream().noneMatch(compact::contains)
                && !compact.contains("분양");
    }

    static LocalDateTime postDate(Element link) {
        Element row = link.closest("tr");
        if (row == null) return null;
        for (Element cell : row.children()) {
            String date = cell.ownText();
            if (date.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
                try {
                    return LocalDate.parse(date).atStartOfDay();
                } catch (java.time.format.DateTimeParseException e) {
                    return null;
                }
            }
        }
        return null;
    }

    private boolean collectNotice(String seq, String title, LocalDateTime postDate) {
        String detailUrl = BOARD + "view.do" + RENT + "&seq=" + seq;
        try {
            if (noticeRepository.existsBySourceAndDetailUrl("SH", detailUrl)) {
                return false;
            }
            Attachment pdf = findPdf(fetchHtml(detailUrl), seq);
            if (pdf == null) {
                log.debug("SH 공고 {}에 공고문 PDF가 없습니다.", seq);
                return false;
            }
            String downloadUrl = HOST + "/app/com/file/innoFD.do?brdId=" + pdf.boardId()
                    + "&seq=" + seq + "&fileTp=" + pdf.type() + "&fileSeq=" + pdf.fileSeq();
            int maxBytes = Math.toIntExact(maxPdfSize.toBytes());
            byte[] bytes = fetch(HttpRequest.newBuilder(URI.create(downloadUrl))
                    .header("Referer", detailUrl), maxBytes);
            uploadService.registerCollectedPdf(bytes, pdf.filename(), title, detailUrl, downloadUrl, postDate);
            return true;
        } catch (BusinessException e) {
            if (e.getErrorCode() != ErrorCode.DUPLICATE_SH_NOTICE_PDF) {
                log.warn("SH 공고 {} 등록 실패", seq, e);
            }
        } catch (IOException | RuntimeException e) {
            log.warn("SH 공고 {} 수집 실패", seq, e);
        }
        return false;
    }

    static String supplyType(String title) {
        return supplyTypeFromCompactTitle(title.replaceAll("\\s+", ""));
    }

    private static String supplyTypeFromCompactTitle(String compact) {
        for (String type : PLANNED_TYPES) {
            if (compact.contains(type)) {
                if (compact.contains("신혼희망") && ("행복주택".equals(type) || "통합공공임대".equals(type))) {
                    return type + "(신혼희망)";
                }
                return type;
            }
        }
        return null;
    }

    private Document fetchHtml(String url) throws IOException {
        byte[] html = fetch(HttpRequest.newBuilder(URI.create(url)), 2 * 1024 * 1024);
        return Jsoup.parse(new ByteArrayInputStream(html), null, url);
    }

    private byte[] fetch(HttpRequest.Builder request, int maxBytes) throws IOException {
        HttpResponse<InputStream> response;
        try {
            response = httpClient.send(request.timeout(TIMEOUT).GET().build(), HttpResponse.BodyHandlers.ofInputStream());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("SH 요청이 중단되었습니다.", e);
        }
        try (InputStream body = response.body()) {
            if (response.statusCode() != 200) {
                throw new IOException("SH 요청에 실패했습니다. HTTP " + response.statusCode());
            }
            // 제한보다 한 바이트 더 읽어 초과 응답을 잘린 파일로 저장하지 않도록 한다.
            byte[] bytes = body.readNBytes(maxBytes + 1);
            if (bytes.length > maxBytes) {
                throw new IOException("SH 응답이 다운로드 크기 제한을 초과했습니다.");
            }
            return bytes;
        }
    }

    Attachment findPdf(Document detail, String seq) {
        Attachment preferred = null;
        for (Element script : detail.select("script")) {
            Matcher matcher = ATTACHMENTS.matcher(script.data());
            if (!matcher.find()) {
                continue;
            }
            for (JsonNode entry : objectMapper.readTree(matcher.group(1))) {
                if (!seq.equals(entry.path("seq").asText())) {
                    continue;
                }
                Attachment candidate = new Attachment(entry.path("brdId").asText(), entry.path("fileTp").asText(),
                        entry.path("fileSeq").asText(), entry.path("oriFileNm").asText());
                if (candidate.isPdf() && (preferred == null || candidate.priority() < preferred.priority())) {
                    preferred = candidate;
                }
            }
        }
        return preferred;
    }

    record Attachment(String boardId, String type, String fileSeq, String filename) {
        boolean isPdf() {
            return filename.toLowerCase(Locale.ROOT).endsWith(".pdf")
                    && boardId.matches("[A-Za-z0-9]+") && type.matches("[A-Za-z0-9]+")
                    && fileSeq.matches("[0-9]+");
        }

        int priority() {
            String compactName = filename.replaceAll("\\s+", "");
            if (compactName.contains("공고문") || compactName.contains("모집공고")) {
                return 0;
            }
            return compactName.contains("공고") || compactName.contains("모집") ? 1 : 2;
        }
    }
}
