package com.example.zipfit.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import com.example.zipfit.client.LhNoticeBoardClient.Post;

import org.junit.jupiter.api.Test;

class ApplyStatusJobTest { // LH 공지사항 글 중 어떤 글을 신청현황 글로 고르는지 확인

    private static Post post(String title, String housingType, boolean hasFile) {
        return new Post("9102432602", "02", title, housingType, LocalDate.of(2026, 12, 3), hasFile);
    }

    @Test
    void 다루는_유형의_신청현황_글은_고른다() {
        assertThat(ApplyStatusJob.isStatusPost(post("[신청현황게시] 증평송산1 국민임대주택 신청현황", "국민임대", true))).isTrue();
        assertThat(ApplyStatusJob.isStatusPost(post("춘천시 행복주택 예비입주자 신청결과 게시", "행복주택", true))).isTrue();
        // 통합공공임대는 이름에 '공공임대'가 들어 있지만 다루는 유형이다
        assertThat(ApplyStatusJob.isStatusPost(post("이천장호원 통합공공임대 접수현황", "통합공공임대", true))).isTrue();
    }

    @Test
    void 다루지_않는_유형의_글은_고르지_않는다() {
        assertThat(ApplyStatusJob.isStatusPost(post("대전문화1단지 50년공공임대주택 접수 결과", "공공임대", true))).isFalse();
        assertThat(ApplyStatusJob.isStatusPost(post("OO단지 영구임대주택 접수현황", "영구임대", true))).isFalse();
        assertThat(ApplyStatusJob.isStatusPost(post("집주인임대주택 신청현황", "집주인임대", true))).isFalse();
    }

    @Test
    void 첨부가_없거나_제목이_신청현황이_아니면_고르지_않는다() {
        assertThat(ApplyStatusJob.isStatusPost(post("증평송산1 국민임대주택 신청현황", "국민임대", false))).isFalse();
        assertThat(ApplyStatusJob.isStatusPost(post("증평송산1 국민임대주택 계약 안내", "국민임대", true))).isFalse();
        assertThat(ApplyStatusJob.isStatusPost(post("OO지구 상가 입찰 결과 및 경쟁률", "임대상가", true))).isFalse();
    }
}
