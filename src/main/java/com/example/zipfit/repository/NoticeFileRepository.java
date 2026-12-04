package com.example.zipfit.repository;

import com.example.zipfit.constant.NoticeExtractStatus;
import com.example.zipfit.domain.Notice;
import com.example.zipfit.domain.NoticeFile;
import org.springframework.data.domain.Pageable; // 조회할 페이지와 행 수를 지정
import org.springframework.data.domain.Slice; // 현재 목록과 다음 페이지 존재 여부를 조회
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param; // 쿼리의 :이름 자리에 인자를 연결
import org.springframework.data.jpa.repository.Query; // 첨부파일에 연결된 공고 정보도 함께 조회

import java.time.LocalDateTime; // 공고 등록 시각의 타입
import java.util.List; // 해시 도입 전에 등록된 PDF 경로를 읽음

public interface NoticeFileRepository extends JpaRepository<NoticeFile, Long> {

    // 같은 공고에 같은 주소의 파일이 이미 있는지 (중복 저장 방지)
    boolean existsByNoticeAndFileUrl(Notice notice, String fileUrl);

    // 공고 하나에 딸린 첨부파일 전부 (저장된 순서대로)
    List<NoticeFile> findByNoticeIdOrderByIdAsc(Long noticeId);

    // 아직 안 받은 lh 주택 공고 pdf를 afterId 다음부터 오래된순으로 (접수마감 제외, 개수는 pageable로)
    @Query("""
            select f from NoticeFile f join f.notice n
            where n.source = 'LH' and n.status <> '접수마감'
              and n.uppAisTpCd in :types and f.fileRole in :fileRoles
              and f.serverPath is null and f.id > :afterId
            order by f.id asc
            """)
    List<NoticeFile> findLhPdfsToDownload(@Param("types") List<String> types,
                                          @Param("fileRoles") List<String> fileRoles,
                                          @Param("afterId") Long afterId,
                                          Pageable pageable);

    // 위와 같되 세부 유형(AIS_TP_CD)으로 고름: 판정 대상 유형의 pdf만 받을 때 사용
    // 정정공고가 따로 올라온 원공고는 목록에서도 숨기므로 받지 않는다
    @Query("""
            select f from NoticeFile f join f.notice n
            where n.source = 'LH' and n.status <> '접수마감'
              and n.aisTpCd in :aisTypes and f.fileRole in :fileRoles
              and f.serverPath is null and f.id > :afterId
              and n.id not in (select c.originalNoticeId from Notice c where c.originalNoticeId is not null)
            order by f.id asc
            """)
    List<NoticeFile> findLhPdfsToDownloadByAisTypes(@Param("aisTypes") List<String> aisTypes,
                                                    @Param("fileRoles") List<String> fileRoles,
                                                    @Param("afterId") Long afterId,
                                                    Pageable pageable);

    // 받아 둔 pdf가 있고 아직 추출하지 않은(PENDING) 대상 유형 공고의 pdf를 오래된순으로
    // 정정공고가 따로 올라온 원공고는 추출하지 않는다 (정정공고 쪽만 추출)
    @Query("""
            select f from NoticeFile f join fetch f.notice n
            where n.source = 'LH' and n.aisTpCd in :aisTypes and f.fileRole in :fileRoles
              and f.serverPath is not null
              and (n.extractStatus is null
                   or n.extractStatus = com.example.zipfit.constant.NoticeExtractStatus.PENDING)
              and n.id not in (select c.originalNoticeId from Notice c where c.originalNoticeId is not null)
            order by f.id asc
            """)
    List<NoticeFile> findLhPdfsToExtract(@Param("aisTypes") List<String> aisTypes,
                                         @Param("fileRoles") List<String> fileRoles,
                                         Pageable pageable);

    @Query("""
            select f from NoticeFile f join fetch f.notice n
            where n.source = 'SH' and f.fileRole = 'PDF'
              and f.fileUrl is not null and f.serverPath is not null
              and n.extractStatus = com.example.zipfit.constant.NoticeExtractStatus.PENDING
            order by f.id asc
            """)
    List<NoticeFile> findCollectedShPdfsToExtract(Pageable pageable);
    // 접수 마감일을 아는 접수마감 전 lh 공고의 받아 둔 pdf 전부 (마감 시각 읽기용). 한 공고에 pdf가 여럿이면 모두 온다
    @Query("""
            select f from NoticeFile f join fetch f.notice n
            where n.source = 'LH' and n.status <> '접수마감' and n.applyEndDate is not null
              and f.fileRole in :fileRoles and f.serverPath is not null
            order by n.id asc, f.id asc
            """)
    List<NoticeFile> findLhOpenPdfsWithEndDate(@Param("fileRoles") List<String> fileRoles);

    /**
     * 새 PDF에서 계산한 SHA-256 해시가 이미 저장돼 있는지 확인한다.
     * Spring Data JPA는 메서드 이름의 ShPdfSha256을 NoticeFile 필드로 해석해 조회 조건을 만든다.
     * 서비스는 이 검사에서 중복을 먼저 거절하고, 동시에 들어온 요청은 DB의 고유 인덱스로 처리한다.
     */
    boolean existsByShPdfSha256(String sha256);

    /**
     * 해시 컬럼이 생기기 전에 등록된 SH PDF의 서버 저장 경로를 읽는다.
     * f.notice를 조인해 공고 출처가 SH인지 확인하고, PDF이면서 해시는 없고 서버 경로가 있는 건만 고른다.
     * 서비스는 이 경로에서 기존 PDF를 열어 새 파일과 바이트 단위로 비교한다.
     * 이름에 (1)이 붙은 경우에도 파일 내용이 같으면 중복으로 처리할 수 있다.
     */
    @Query("""
            select f.serverPath
            from NoticeFile f join f.notice n
            where n.source = 'SH' and f.fileRole = 'PDF'
              and f.shPdfSha256 is null and f.serverPath is not null
            """)
    List<String> findLegacyShPdfPaths();

    /**
     * 관리자 화면의 등록 목록에 표시할 공고 정보, 추출 상태, PDF 파일명을 한 번에 조회한다.
     * JPQL의 f는 NoticeFile 엔티티, n은 첨부파일에 연결된 Notice 엔티티를 가리킨다.
     * 저장 경로가 기록된 SH PDF만 고르고, 등록 번호가 큰 공고부터 표시한다.
     * 공고 번호가 같은 행은 파일 번호가 큰 순서로 정렬한다.
     * 상태가 비어 있는 기존 공고는 목록에서 추출 대기(PENDING)로 표시한다.
     * SELECT 별칭은 RegisteredShNotice의 getter 이름과 연결되며 서버 저장 경로는 응답에 포함하지 않는다.
     * Pageable은 요청한 페이지와 크기를 지정한다. Slice는 전체 건수를 계산하지 않고 다음 페이지 존재 여부를 알려 준다.
     */
    @Query("""
            select n.id as noticeId, n.title as title, n.detailUrl as detailUrl,
                   n.firstSeenAt as registeredAt, f.fileName as fileName,
                   coalesce(n.extractStatus, com.example.zipfit.constant.NoticeExtractStatus.PENDING) as extractStatus
            from NoticeFile f join f.notice n
            where n.source = 'SH' and f.fileRole = 'PDF' and f.serverPath is not null
            order by n.id desc, f.id desc
            """)
    Slice<RegisteredShNotice> findRegisteredShNotices(Pageable pageable);

    interface RegisteredShNotice { // JPQL의 SELECT 별칭을 관리자 목록 응답의 각 항목에 연결하는 조회 인터페이스
        Long getNoticeId(); // 집핏 공고 번호
        String getTitle(); // 등록한 공고 제목
        String getDetailUrl(); // SH 원문 게시글 주소
        LocalDateTime getRegisteredAt(); // 집핏에 등록된 시각
        String getFileName(); // 첨부 PDF 파일명
        NoticeExtractStatus getExtractStatus(); // 관리자 화면에 표시할 자격 조건 추출·검수 상태
    }

    // 두 조회에 @Query(JPQL)를 사용한 이유
    // 두 조회 모두 첨부파일과 공고를 연결하고, 두 엔티티의 필드를 조건으로 사용한다.
    // 조회 조건과 정렬 순서를 한곳에서 확인할 수 있도록 쿼리에 명시했다.
    // 기존 PDF 중복 검사에는 파일 경로만, 관리자 목록에는 화면에 표시할 값만 조회한다.
    // 관리자 목록은 Slice로 반환해 전체 건수를 계산하는 쿼리 없이 다음 페이지 여부를 확인한다.


    // findBy…: Spring Data JPA가 메서드 이름을 읽어 조회 조건을 만든다. 조건이 단순할 때 이름만으로 이해하기 쉽다.
    // @Query: 개발자가 JPQL로 조회 조건과 가져올 필드를 직접 지정한다. 여러 조건과 정렬을 한곳에서 확인하기 쉽다.
}
