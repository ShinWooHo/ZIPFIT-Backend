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

import java.io.IOException;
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
    private static final int TIMEOUT_MILLIS = 15_000;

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
        for (Element link : list.select("form#mainform a[onclick*=getDetailView]")) {
            Matcher call = DETAIL_CALL.matcher(link.attr("onclick"));
            link.select(".icoNew").remove();
            String title = link.text();
            if (call.find() && isRecruitment(title) && collectNotice(call.group(1), title)) {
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
                && PLANNED_TYPES.stream().anyMatch(compact::contains)
                && NON_TENANT_RECRUITMENT.stream().noneMatch(compact::contains)
                && !compact.contains("분양");
    }

    private boolean collectNotice(String seq, String title) {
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
            byte[] bytes = Jsoup.connect(downloadUrl).referrer(detailUrl)
                    .followRedirects(false).ignoreContentType(true)
                    .timeout(TIMEOUT_MILLIS).maxBodySize(maxBytes + 1).execute().bodyAsBytes();
            if (bytes.length > maxBytes) {
                throw new IOException("SH 공고문 PDF가 등록 크기 제한을 초과했습니다.");
            }
            uploadService.registerCollectedPdf(bytes, pdf.filename(), title, detailUrl, downloadUrl);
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

    private Document fetchHtml(String url) throws IOException {
        return Jsoup.connect(url).followRedirects(false)
                .timeout(TIMEOUT_MILLIS).maxBodySize(2 * 1024 * 1024).get();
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
