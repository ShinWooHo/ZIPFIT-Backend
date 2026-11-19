package com.example.zipfit.dto.notice;

import com.example.zipfit.domain.NoticeFile;

/**
 * 공고 상세의 첨부파일 한 개
 */
public record NoticeFileResponseDto(
        String fileRole,  // 파일 종류 (예: 공고문(PDF))
        String fileName,  // 파일 이름
        String fileUrl    // LH 다운로드 주소
) {
    // 엔티티를 응답 모양으로 바꾼다
    public static NoticeFileResponseDto from(NoticeFile file) {
        return new NoticeFileResponseDto(
                file.getFileRole(),
                file.getFileName(),
                file.getFileUrl()
        );
    }
}