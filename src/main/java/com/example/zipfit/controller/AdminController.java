package com.example.zipfit.controller; // 관리자 API를 두는 패키지
import com.example.zipfit.constant.NoticeExtractStatus;
import com.example.zipfit.constant.SuccessCode; // 등록 성공 시 응답 코드와 상태를 선택
import com.example.zipfit.dto.ApiResponse; // 프로젝트 공통 응답 형식을 사용
import com.example.zipfit.domain.Notice;
import com.example.zipfit.dto.notice.UpdateReviewRuleRequest;
import com.example.zipfit.dto.notice.ShNoticeDetails;
import com.example.zipfit.service.NoticeRuleReviewService;
import jakarta.validation.Valid;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.jwt.JwtPrincipal;
import com.example.zipfit.repository.NoticeExtractRepository;
import com.example.zipfit.repository.NoticeExtractRepository.AllReviewHistory;
import com.example.zipfit.repository.NoticeExtractRepository.ExtractionRunSummary;
import com.example.zipfit.repository.NoticeExtractRepository.ReviewHistory;
import com.example.zipfit.repository.NoticeExtractRepository.ReviewRule;
import com.example.zipfit.service.ShNoticeUploadService; // 업로드 처리를 서비스에 위임
import com.example.zipfit.repository.NoticeFileRepository; // 등록된 SH PDF 내역을 조회
import com.example.zipfit.repository.NoticeFileRepository.RegisteredShNotice; // 등록 목록의 항목 형식
import com.example.zipfit.repository.NoticeRepository;
import com.example.zipfit.util.ResponseUtil; // 공통 성공 응답을 생성
import lombok.RequiredArgsConstructor; // 서비스를 받는 생성자를 자동 생성
import jakarta.validation.constraints.Min; // 음수 페이지 번호를 거절
import jakarta.validation.constraints.Positive;
import org.springframework.core.io.FileSystemResource;
import org.springframework.data.domain.PageRequest; // 조회할 페이지 번호와 행 수를 지정
import org.springframework.data.domain.Slice; // 현재 페이지와 다음 페이지 존재 여부를 읽음
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType; // 파일 업로드 요청 형식을 지정
import org.springframework.http.ResponseEntity; // HTTP 상태와 응답 본문을 함께 반환
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping; // POST 요청을 메서드에 연결
import org.springframework.web.bind.annotation.GetMapping; // GET 요청을 메서드에 연결
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping; // 컨트롤러의 공통 주소를 지정
import org.springframework.web.bind.annotation.RequestParam; // 폼의 텍스트 값을 읽음
import org.springframework.web.bind.annotation.RequestPart; // 폼의 파일 부분을 읽음
import org.springframework.web.bind.annotation.RestController; // 반환값을 JSON 응답으로 보냄
import org.springframework.web.multipart.MultipartFile; // 브라우저가 보낸 업로드 파일을 다룸

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List; // 등록 목록 응답의 항목을 담음

import com.example.zipfit.service.NoticePdfService; // 검수 화면에서 볼 공고문 PDF를 고름
import org.springframework.core.io.Resource; // PDF 파일을 응답 본문으로 보냄

@RestController // 관리자 공고 API를 Spring에 등록
@RequiredArgsConstructor // uploadService를 주입받는 생성자를 Lombok이 생성
@RequestMapping("/admin") // 관리자 공고 API의 공통 주소
public class AdminController { // HTTP 요청과 응답을 담당하는 클래스

    private final ShNoticeUploadService uploadService; // 파일과 공고 저장을 담당하는 서비스
    private final NoticeFileRepository noticeFileRepository; // 등록된 SH 공고와 PDF 정보를 읽음
    private final NoticeRepository noticeRepository;
    private final NoticeExtractRepository noticeExtractRepository;
    private final NoticeRuleReviewService noticeRuleReviewService;
    private final NoticePdfService noticePdfService; // 검수 화면에서 볼 공고문 PDF를 고름

    // 검수 목록에는 추출에 실패했거나 자동 검증을 통과하지 못한 공고가 표시된다.
    @GetMapping("/reviews")
    public ResponseEntity<ApiResponse<ReviewPage>> listReviews(
            @RequestParam(defaultValue = "0") @Min(0) int page
    ) {
        // 첫 페이지는 0번이며, 한 페이지에 최대 10건을 조회한다.
        Slice<Notice> notices = noticeRepository.findByExtractStatusOrderByIdDesc(
                NoticeExtractStatus.REVIEW_REQUIRED, PageRequest.of(page, 10)
        );
        // 목록에는 현재 페이지에 있는 공고별로 마지막 추출 결과만 붙인다.
        var latestRuns = noticeExtractRepository.findLatestRuns(notices.stream().map(Notice::getId).toList());
        List<ReviewItem> items = notices.stream().map(notice -> new ReviewItem(
                notice.getId(), notice.getTitle(), notice.getSource(), notice.getSupplyType(),
                notice.getPostDate(), notice.getExtractStatus(), latestRuns.get(notice.getId())
        )).toList();
        return ResponseUtil.success(
                SuccessCode.NOTICE_REVIEWS_FETCHED,
                new ReviewPage(items, notices.hasNext())
        );
    }

    @GetMapping("/reviews/{noticeId}")
    public ResponseEntity<ApiResponse<ReviewDetail>> getReview(@PathVariable @Positive long noticeId) {
        var notice = noticeRepository.findByIdAndExtractStatus(noticeId, NoticeExtractStatus.REVIEW_REQUIRED)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTICE_NOT_FOUND));

        // 추출 결과가 저장되지 않은 경우에도 공고 정보와 빈 조건 목록을 반환한다.
        // 상세에서는 1차와 재시도의 실패 사유를 각각 볼 수 있도록 이력을 최신순으로 내려준다.
        List<ExtractionRunSummary> runs = noticeExtractRepository.findRuns(noticeId);
        var detail = new ReviewDetail(
                notice.getId(), notice.getTitle(), notice.getSource(), notice.getSupplyType(),
                notice.getPostDate(), notice.getExtractStatus(), notice.getDetailUrl(),
                runs.isEmpty() ? null : runs.getFirst(), runs,
                noticeExtractRepository.findReviewRules(noticeId),
                "SH".equals(notice.getSource()) ? noticeExtractRepository.findShDetailsDraft(noticeId).orElse(null) : null
        );
        return ResponseUtil.success(SuccessCode.NOTICE_REVIEW_FETCHED, detail);
    }

    @GetMapping("/reviews/{noticeId}/history")
    public ResponseEntity<ApiResponse<List<ReviewHistory>>> getReviewHistory(
            @PathVariable @Positive long noticeId) {
        if (!noticeRepository.existsById(noticeId)) {
            throw new BusinessException(ErrorCode.NOTICE_NOT_FOUND);
        }
        return ResponseUtil.success(SuccessCode.NOTICE_REVIEW_HISTORY_FETCHED,
                noticeExtractRepository.findReviewHistory(noticeId));
    }

    @GetMapping("/review-logs")
    public ResponseEntity<ApiResponse<List<AllReviewHistory>>> getAllReviewHistory() {
        return ResponseUtil.success(SuccessCode.ADMIN_REVIEW_LOGS_FETCHED,
                noticeExtractRepository.findAllReviewHistory());
    }

    @PostMapping(value = "/reviews/{noticeId}/rules", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<RuleCreated>> addRule(
            @PathVariable @Positive long noticeId,
            @Valid @RequestBody UpdateReviewRuleRequest request
    ) {
        long ruleId = noticeRuleReviewService.addRule(noticeId, request);
        return ResponseUtil.success(SuccessCode.NOTICE_RULE_CREATED, new RuleCreated(ruleId));
    }

    public record RuleCreated(long ruleId) {}

    @PutMapping(value = "/rules/{ruleId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<Void>> updateRule(
            @PathVariable @Positive long ruleId,
            @AuthenticationPrincipal JwtPrincipal principal,
            @Valid @RequestBody UpdateReviewRuleRequest request
    ) {
        noticeRuleReviewService.updateRule(ruleId, principal.userId(), request);
        return ResponseUtil.success(SuccessCode.NOTICE_RULE_UPDATED);
    }

    @PostMapping("/reviews/{noticeId}/approve")
    public ResponseEntity<ApiResponse<Void>> approveReview(
            @PathVariable @Positive long noticeId,
            @AuthenticationPrincipal JwtPrincipal principal,
            @RequestBody(required = false) ShNoticeDetails reviewedDetails
    ) {
        noticeRuleReviewService.approveNotice(noticeId, principal.userId(), reviewedDetails);
        return ResponseUtil.success(SuccessCode.NOTICE_REVIEW_APPROVED);
    }

    @GetMapping("/notices/sh") // 관리자 화면에서 이미 등록한 SH 공고를 조회
    public ResponseEntity<ApiResponse<ShNoticePage>> listShNotices(
            @RequestParam(defaultValue = "0") @Min(0) int page // 페이지를 생략하면 가장 최근 항목을 조회
    ) {
        Slice<RegisteredShNotice> notices = noticeFileRepository.findRegisteredShNotices(PageRequest.of(page, 10)); // 한 페이지에 10건을 조회
        return ResponseUtil.success(
                SuccessCode.SH_NOTICES_FETCHED, // 공통 성공 응답 코드를 사용
                new ShNoticePage(notices.getContent(), notices.hasNext()) // 조회한 공고와 더 볼 내역이 있는지 전달
        );
    }

    @PostMapping(value = "/notices/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE) // POST /admin/notices/upload에서 멀티파트 폼을 받음
    public ResponseEntity<ApiResponse<UploadResponse>> upload( // 등록 결과를 공통 응답 형식으로 반환
            @RequestPart(value = "file", required = false) MultipartFile file, // 폼의 file을 읽고 누락 여부는 서비스에서 검사
            @RequestParam(value = "title", required = false) String title, // 폼에서 공고 제목을 읽음
            @RequestParam(value = "detailUrl", required = false) String detailUrl // 폼에서 SH 공고 게시글 주소를 읽음
    ) { // 아래에서 검증과 저장을 서비스에 요청
        Long noticeId = uploadService.upload(file, title, detailUrl); // PDF와 공고를 저장한 뒤 새 공고 번호를 받음
        return ResponseUtil.success(SuccessCode.NOTICE_UPLOADED, new UploadResponse(noticeId)); // HTTP 201과 생성된 공고 번호를 반환
    }

    // 검수 화면에서 공고문 PDF를 원문 그대로 보여 준다 (명세 외). 원본 PDF는 관리자 검수용으로만 쓴다 (기획안 7장)
    @GetMapping("/notices/{noticeId}/pdf")
    public ResponseEntity<Resource> getNoticePdf(@PathVariable @Positive long noticeId) {
        var pdf = noticePdfService.find(noticeId);
        String fileName = pdf.fileName() == null || pdf.fileName().isBlank() ? "notice.pdf" : pdf.fileName();

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(fileName, StandardCharsets.UTF_8)
                                .build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(new FileSystemResource(pdf.path()));
    }

    public record UploadResponse(Long noticeId) {} // 응답 data에 담길 공고 번호
    public record ShNoticePage(List<RegisteredShNotice> items, boolean hasNext) {} // 화면의 목록과 페이지 이동에 필요한 응답
    // hasNext는 다음 페이지에 조회할 검수 대상이 있는지 나타낸다.
    public record ReviewPage(List<ReviewItem> items, boolean hasNext) {}
    public record ReviewItem(Long noticeId, String title, String source, String supplyType,
                             LocalDateTime postDate, NoticeExtractStatus extractStatus,
                             ExtractionRunSummary latestExtractionRun) {}
    public record ReviewDetail(Long noticeId, String title, String source, String supplyType,
                               LocalDateTime postDate, NoticeExtractStatus extractStatus,
                               String detailUrl, ExtractionRunSummary latestExtractionRun,
                               List<ExtractionRunSummary> extractionRuns,
                               List<ReviewRule> rules, String shDetailsDraft) {}
}
