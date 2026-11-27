package com.example.zipfit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class NoticeExtractServiceTest { // 근거 문구 검증용 글자 정리 확인

    private static final String SOURCE = NoticeExtractService.compact(
            "공고 중 1호에만 신청가능합니다. (중복신청불가)\n65세 이상인 사람으로서");

    @Test
    void 일반_공백과_줄바꿈은_무시한다() {
        assertTrue(NoticeExtractService.isQuoted("1호에만 신청가능합니다. (중복신청불가)", SOURCE));
    }

    @Test
    void NBSP_같은_특수_공백도_무시한다() {
        assertTrue(NoticeExtractService.isQuoted("1호에만 신청가능합니다.　(중복신청불가)", SOURCE));
    }

    @Test
    void 폭_없는_문자도_무시한다() {
        assertTrue(NoticeExtractService.isQuoted("65세​이상인 사람으로서", SOURCE));
    }

    @Test
    void 전각_괄호는_보통_괄호로_맞춘다() {
        assertTrue(NoticeExtractService.isQuoted("신청가능합니다. （중복신청불가）", SOURCE));
    }

    @Test
    void 따옴표_모양이_달라도_같은_문구로_본다() {
        // 3596 실제 실패: 공고문은 ‘무주택자’, 모델 답은 '무주택자'
        String source = NoticeExtractService.compact("※ ‘무주택자’란 주택을 소유하고 있지 않은 자를 말함");
        assertTrue(NoticeExtractService.isQuoted("'무주택자'란 주택을 소유하고 있지 않은 자를 말함", source));
        assertTrue(NoticeExtractService.isQuoted("“무주택자”란 주택을 소유하고", source));
    }

    @Test
    void 가운뎃점과_줄표_물결표_모양이_달라도_같은_문구로_본다() {
        String source = NoticeExtractService.compact("신혼부부ㆍ한부모가족 만 19세∼39세 2026–11");
        assertTrue(NoticeExtractService.isQuoted("신혼부부·한부모가족 만 19세~39세 2026-11", source));
    }

    @Test
    void 바꿔_쓴_문구는_여전히_불일치() {
        assertFalse(NoticeExtractService.isQuoted("65세 이상인 사람의 구성원", SOURCE));
    }

    @Test
    void 특수_글자는_코드값으로_보여준다() {
        assertEquals("U+00A0", NoticeExtractService.oddChars("1호 신청 (가능)"));
    }
}
