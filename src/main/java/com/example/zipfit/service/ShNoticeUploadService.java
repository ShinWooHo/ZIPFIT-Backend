package com.example.zipfit.service; // 업무 로직을 두는 패키지

import com.example.zipfit.domain.Notice; // 공고 데이터를 저장할 엔티티
import com.example.zipfit.domain.NoticeFile; // 첨부파일 정보를 저장할 엔티티
import com.example.zipfit.dto.ShNoticeMetadata;
import com.example.zipfit.error.ErrorCode; // 공통 입력 오류 코드를 사용
import com.example.zipfit.error.exception.BusinessException; // 잘못된 입력을 공통 오류 응답으로 전달
import com.example.zipfit.repository.NoticeFileRepository; // 첨부파일 정보를 DB에 저장
import com.example.zipfit.repository.NoticeRepository; // 공고를 DB에 저장
import lombok.RequiredArgsConstructor; // Repository를 주입받는 생성자를 생성
import lombok.extern.slf4j.Slf4j; // 파일 정리 오류를 기록할 로거를 생성
import org.springframework.beans.factory.annotation.Value; // 환경 설정에서 업로드 경로를 읽음
import org.springframework.dao.DataIntegrityViolationException; // DB 고유 인덱스에서 거절된 동시 등록을 처리
import org.springframework.stereotype.Service; // 서비스를 Spring에 등록
import org.springframework.transaction.annotation.Transactional; // 공고와 첨부파일을 한 트랜잭션으로 저장
import org.springframework.transaction.support.TransactionSynchronization; // DB 작업이 끝났을 때 실행할 콜백
import org.springframework.transaction.support.TransactionSynchronizationManager; // 현재 트랜잭션에 콜백을 등록
import org.springframework.web.multipart.MultipartFile; // 컨트롤러에서 받은 업로드 파일

import java.io.BufferedInputStream; // 헤더를 읽은 뒤 파일 시작 위치로 돌아갈 수 있는 스트림
import java.io.IOException; // 파일을 읽거나 쓰는 중 발생한 오류
import java.io.UncheckedIOException; // 파일 오류를 트랜잭션이 롤백하는 예외로 전달
import java.net.URI; // SH 공고 링크의 주소 형식을 검사
import java.net.URLDecoder; // 길어진 퍼센트 인코딩 파일명을 원래 이름으로 복원
import java.nio.charset.StandardCharsets; // PDF 헤더를 ASCII 바이트로 변환
import java.nio.file.Files; // 파일과 폴더를 만들고 저장하고 삭제
import java.nio.file.NoSuchFileException; // 서버에 원본이 남아 있지 않은 과거 첨부를 건너뜀
import java.nio.file.Path; // 서버의 파일 경로를 표현
import java.nio.file.StandardCopyOption; // 이미 생성한 임시 파일에 내용을 복사
import java.security.DigestInputStream; // 파일을 저장하는 동안 SHA-256 해시도 계산
import java.security.MessageDigest; // 이름이 달라도 동일한 PDF 내용을 식별
import java.security.NoSuchAlgorithmException; // Java에서 해시 알고리즘을 생성하지 못한 경우
import java.util.Arrays; // 업로드 파일의 헤더 바이트를 비교
import java.util.HexFormat; // 해시 바이트를 DB에 저장할 64자리 문자열로 변환

@Slf4j // 파일 정리 실패를 기록할 log 필드를 생성
@Service // 업로드 서비스를 Spring에 등록
@RequiredArgsConstructor // 두 Repository를 받는 생성자를 생성
public class ShNoticeUploadService { // SH PDF 등록에 필요한 검증과 저장을 담당

    private static final byte[] PDF_HEADER = "%PDF-".getBytes(StandardCharsets.US_ASCII); // PDF 파일 시작 부분에서 확인하는 바이트
    private static final String PDF_HASH_INDEX = "uk_notice_file_sh_pdf_sha256"; // 동시 중복 등록을 구분할 DB 인덱스

    private final NoticeRepository noticeRepository; // 공고 테이블에 접근
    private final NoticeFileRepository noticeFileRepository; // 첨부파일 테이블에 접근

    @Value("${zipfit.notice-upload.directory:./data/private/notice-pdfs}") // 설정값이 없으면 서버 실행 경로 아래 기본 폴더를 사용
    private String uploadDirectory; // PDF를 저장할 폴더

    @Transactional // 두 DB 저장 중 하나라도 실패하면 함께 롤백 (트랜잭션)
    public Long upload(MultipartFile file, String title, String detailUrl, ShNoticeMetadata metadata) {
        if (file == null || file.isEmpty()) { // 업로드 파일이 없거나 내용이 비어 있는지 검사
            throw new BusinessException(ErrorCode.NOTICE_PDF_REQUIRED); // 화면에 PDF를 선택해 달라는 오류를 보냄
        }
        if (title == null || title.isBlank() || title.strip().length() > 300) { // 제목을 입력했으며 DB 컬럼 길이 안인지 확인
            throw new BusinessException(ErrorCode.INVALID_NOTICE_TITLE); // 제목 오류를 HTTP 400으로 반환
        }
        String validatedDetailUrl = validateDetailUrl(detailUrl); // 복사 형식을 정리하고 SH 공식 공고 링크인지 검사
        if (metadata.applyStartDate() != null && metadata.applyEndDate() != null
                && metadata.applyEndDate().isBefore(metadata.applyStartDate())) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
        boolean correction = Boolean.TRUE.equals(metadata.isCorrection());
        Long originalNoticeId = metadata.originalNoticeId();
        if (originalNoticeId != null) {
            if (!correction) {
                throw new BusinessException(ErrorCode.INVALID_INPUT);
            }
            noticeRepository.findById(originalNoticeId)
                    .filter(original -> "SH".equals(original.getSource()))
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOTICE_NOT_FOUND));
        }

        String originalFilename = file.getOriginalFilename(); // 관리자가 선택한 원래 파일명을 읽음
        String fileName = originalFilename == null || originalFilename.isBlank() // 원래 파일명이 비었는지 확인
                ? "공고문.pdf" // 이름이 없으면 기본 파일명을 사용
                : originalFilename; // 원래 이름이 있으면 DB 표시용으로 사용
        if (fileName.length() > 300 && fileName.contains("%")) { // 인코딩 때문에 저장 가능한 길이를 넘었는지 확인
            try { // 퍼센트 인코딩이 올바를 때만 원래 파일명으로 복원
                fileName = URLDecoder.decode(fileName.replace("+", "%2B"), StandardCharsets.UTF_8); // 파일명에 있는 더하기 기호는 그대로 보존
            } catch (IllegalArgumentException e) { // 퍼센트 뒤에 잘못된 값이 들어 있을 때 처리
                throw new BusinessException(ErrorCode.INVALID_NOTICE_FILENAME); // 저장할 수 없는 파일명임을 알림
            }
        }
        if (fileName.isBlank() || fileName.length() > 300 || fileName.chars().anyMatch(Character::isISOControl)) { // 복원한 파일명의 길이와 제어문자를 검사
            throw new BusinessException(ErrorCode.INVALID_NOTICE_FILENAME); // 파일명 오류를 HTTP 400으로 반환
        }

        StoredPdf storedPdf = storePdf(file); // PDF를 보관하면서 경로와 SHA-256 해시를 계산
        if (noticeFileRepository.existsByShPdfSha256(storedPdf.sha256()) || matchesLegacyPdf(storedPdf.path())) { // 신규와 기존 등록 PDF를 확인
            throw new BusinessException(ErrorCode.DUPLICATE_SH_NOTICE_PDF); // 공고 저장 전에 중복 요청을 거절
        }
        Notice notice = Notice.builder()
                .source("SH") // 출처 기관을 SH로 기록
                .uppAisTpCd(metadata.uppAisTpCd())
                .aisTpCd(metadata.aisTpCd())
                .splInfTpCd(metadata.splInfTpCd())
                .ccrCnntSysDsCd(metadata.ccrCnntSysDsCd())
                .title(title.strip()) // 공고 제목을 저장
                .detailUrl(validatedDetailUrl) // 검사를 통과한 SH 게시글 주소를 저장
                .supplyType(metadata.supplyType())
                .region(metadata.region())
                .noticeDate(metadata.noticeDate())
                .postDate(metadata.postDate())
                .closeDate(metadata.closeDate())
                .applyMethod(metadata.applyMethod())
                .status(metadata.status())
                .build();
        notice.updateFromDetail(metadata.applyStartDate(), metadata.applyEndDate());
        if (correction) {
            notice.markCorrection(originalNoticeId);
        }
        notice = noticeRepository.save(notice);
        try { // 동시에 들어온 등록도 DB에서 중복을 확인한다.
            noticeFileRepository.saveAndFlush(NoticeFile.forShUpload(
                    notice, fileName, storedPdf.path().toString(), storedPdf.sha256())); // 첨부 정보의 고유 인덱스를 즉시 검사
        } catch (DataIntegrityViolationException e) { // DB가 첨부 정보 저장을 거절하면 원인을 구분
            String cause = e.getMostSpecificCause().getMessage(); // MariaDB가 알려 준 제약조건 이름을 확인
            if (cause != null && cause.contains(PDF_HASH_INDEX)) { // 같은 PDF를 먼저 저장한 요청이 있는 경우
                throw new BusinessException(ErrorCode.DUPLICATE_SH_NOTICE_PDF); // 공고와 디스크 파일을 롤백하고 409를 반환
            }
            throw e; // 다른 DB 저장 오류는 기존 공통 처리로 전달
        }
        return notice.getId(); // 컨트롤러에 새 공고 번호를 반환
    }

    private boolean matchesLegacyPdf(Path uploadedPdf) { // 해시 컬럼을 추가하기 전에 등록된 PDF와도 비교
        for (String existingPath : noticeFileRepository.findLegacyShPdfPaths()) { // 기존에 보관한 SH PDF 경로만 읽음
            try { // 원본이 서버에 남아 있으면 업로드 파일과 바이트 단위로 비교
                if (Files.mismatch(uploadedPdf, Path.of(existingPath)) == -1) return true; // 이름과 무관하게 내용 전체가 같으면 중복
            } catch (NoSuchFileException e) { // 정리되었거나 다른 저장 위치에 있는 과거 파일은 비교할 수 없음
                log.debug("기존 SH PDF 원본을 찾을 수 없습니다. {}", existingPath); // 찾을 수 없는 경우 다음 파일로 넘어감
            } catch (IOException e) { // 실제 읽기 오류가 나면 중복 검사가 끝나지 않은 상태
                throw new UncheckedIOException("기존 SH 공고문 PDF와 비교할 수 없습니다.", e); // 파일만 남지 않도록 등록을 롤백
            }
        }
        return false; // 비교할 수 있는 기존 파일 중 일치하는 PDF가 없음
    }

    private String validateDetailUrl(String detailUrl) { // 입력값을 정리한 뒤 SH 공고 주소를 반환
        if (detailUrl == null || detailUrl.isBlank()) { // 공고 링크가 비어 있는지 확인
            throw new BusinessException(ErrorCode.INVALID_NOTICE_URL); // 링크 오류를 HTTP 400으로 반환
        }
        String cleanedUrl = detailUrl.strip(); // 주소 앞뒤의 공백을 제거
        int markdownLinkStart = cleanedUrl.lastIndexOf("]("); // Markdown 링크에서 실제 주소가 시작되는 위치를 찾음
        if (cleanedUrl.startsWith("[") && markdownLinkStart >= 1 && cleanedUrl.endsWith(")")) { // [표시문구](주소) 전체를 붙여 넣었는지 확인
            cleanedUrl = cleanedUrl.substring(markdownLinkStart + 2, cleanedUrl.length() - 1).strip(); // 괄호 안의 실제 주소만 꺼냄
        }
        cleanedUrl = cleanedUrl.replace("\\&", "&"); // 복사 과정에서 쿼리 구분자 앞에 붙은 역슬래시를 제거
        if (cleanedUrl.length() > 500) { // 실제 주소가 DB 컬럼 길이를 넘는지 확인
            throw new BusinessException(ErrorCode.INVALID_NOTICE_URL); // 저장 가능한 길이 안의 주소를 요청
        }
        URI uri; // 파싱한 주소를 담을 변수
        try { // 링크에서 HTTPS와 호스트를 확인할 수 있도록 주소를 파싱
            uri = URI.create(cleanedUrl); // 복사 형식을 정리한 주소를 URI로 변환
        } catch (IllegalArgumentException e) { // 주소 형식이 잘못됐을 때 처리
            throw new BusinessException(ErrorCode.INVALID_NOTICE_URL); // 잘못된 주소 형식을 HTTP 400으로 반환
        }

        String host = uri.getHost(); // 주소에서 도메인만 가져옴
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getUserInfo() != null // HTTPS 링크인지 확인하고 사용자 정보가 포함된 주소는 거절
                || !("www.i-sh.co.kr".equalsIgnoreCase(host) || "i-sh.co.kr".equalsIgnoreCase(host))) { // 허용하는 SH 공식 도메인인지 검사
            throw new BusinessException(ErrorCode.INVALID_NOTICE_URL); // SH 공식 HTTPS 주소를 입력해 달라고 안내
        }
        return cleanedUrl; // 검증한 주소를 공고에 저장할 수 있도록 반환
    }

    private StoredPdf storePdf(MultipartFile file) { // PDF 헤더를 확인하고 비공개 폴더에 저장하면서 해시를 계산
        try (BufferedInputStream input = new BufferedInputStream(file.getInputStream())) { // 업로드 스트림을 열고 작업이 끝나면 닫음
            input.mark(PDF_HEADER.length); // 헤더를 읽기 전에 파일의 시작 위치를 표시
            if (!Arrays.equals(input.readNBytes(PDF_HEADER.length), PDF_HEADER)) { // 파일 앞부분에 PDF 헤더가 있는지 검사
                throw new BusinessException(ErrorCode.INVALID_NOTICE_PDF); // PDF 형식 오류를 HTTP 400으로 보냄
            }
            input.reset(); // 원본 전체를 복사하도록 파일 시작 위치로 돌아감

            Path directory = Path.of(uploadDirectory).toAbsolutePath().normalize(); // 저장 폴더를 절대 경로로 계산
            Files.createDirectories(directory); // 저장 폴더가 없으면 생성
            Path storedFile = Files.createTempFile(directory, "sh-notice-", ".pdf"); // 원본 파일명과 별개로 충돌하지 않는 서버 파일명을 생성
            deleteOnRollback(storedFile); // DB 저장이 롤백되면 이 파일을 정리하도록 등록
            MessageDigest digest = MessageDigest.getInstance("SHA-256"); // PDF 내용으로 중복을 확인할 해시 계산기를 생성
            try (DigestInputStream digestInput = new DigestInputStream(input, digest)) { // 복사할 때 읽은 바이트를 해시 계산에도 사용
                Files.copy(digestInput, storedFile, StandardCopyOption.REPLACE_EXISTING); // PDF 헤더를 포함한 원본 전체를 복사
            }
            return new StoredPdf(storedFile, HexFormat.of().formatHex(digest.digest())); // 저장 경로와 완성한 해시를 반환
        } catch (NoSuchAlgorithmException e) { // 런타임이 필수 알고리즘을 제공하지 못하면 저장을 중단
            throw new IllegalStateException("SHA-256 해시를 계산할 수 없습니다.", e); // DB 작업과 저장 파일을 롤백
        } catch (IOException e) { // 파일 읽기나 쓰기에 실패하면 처리
            throw new UncheckedIOException("SH 공고문 PDF 저장에 실패했습니다.", e); // 파일 오류를 전달해 DB 트랜잭션을 롤백
        }
    }

    private record StoredPdf(Path path, String sha256) {} // 디스크 저장 결과와 동일 파일 검사 정보를 함께 전달

    private void deleteOnRollback(Path storedFile) { // DB 롤백 시 서버 파일을 지우는 작업을 등록
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() { // 현재 DB 트랜잭션이 끝났을 때 실행할 작업
            @Override // Spring의 트랜잭션 완료 콜백을 구현
            public void afterCompletion(int status) { // 트랜잭션 종료 상태를 전달받음
                if (status == STATUS_ROLLED_BACK) { // DB 롤백이 확정됐을 때 파일을 정리
                    try { // 주소 파싱 또는 파일 정리 중 발생할 수 있는 예외를 처리
                        Files.deleteIfExists(storedFile); // 남아 있는 PDF를 삭제
                    } catch (IOException e) { // 파일 읽기나 쓰기에 실패하면 처리
                        log.error("롤백 후 SH 공고문 파일을 삭제하지 못했습니다. {}", storedFile, e); // 삭제 실패 경로와 원인을 서버 로그에 남김
                    }
                }
            }
        });
    }
}
