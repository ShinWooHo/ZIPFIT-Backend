package com.example.zipfit.service;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

class ApplyStatusFileReaderTest { // 신청현황 hwpx·xlsx 첨부에서 글자 꺼내기

    private static byte[] zip(String name, String content) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry(name));
            zip.write(content.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }

    @Test
    void 한글_파일의_표를_칸과_줄로_나눠_읽는다() throws IOException {
        String section = """
                <hs:sec><hp:p><hp:run><hp:t>신청현황</hp:t></hp:run></hp:p>
                <hp:tbl><hp:tr><hp:tc><hp:p><hp:run><hp:t>서울삼전</hp:t></hp:run></hp:p></hp:tc>\
                <hp:tc><hp:p><hp:run><hp:t>26A</hp:t></hp:run></hp:p></hp:tc>\
                <hp:tc><hp:p><hp:run><hp:t>1,204</hp:t></hp:run></hp:p></hp:tc></hp:tr></hp:tbl></hs:sec>
                """;

        String text = ApplyStatusFileReader.readText(zip("Contents/section0.xml", section), "현황.hwpx");

        assertThat(text).contains("신청현황").contains("서울삼전 | 26A | 1,204 |");
        assertThat(ApplyStatusFileReader.isSupported("현황.HWPX")).isTrue();
        assertThat(ApplyStatusFileReader.isSupported("현황.hwp")).isFalse();
        assertThat(ApplyStatusFileReader.isSupported("현황.xls")).isFalse();
    }

    @Test
    void 엑셀_시트의_칸을_공유_문자열과_숫자로_읽는다() {
        List<String> shared = ApplyStatusFileReader.sharedStrings(
                "<sst><si><t>단지명</t></si><si><r><t>청주</t></r><r><t>율량9</t></r></si><si/></sst>");
        String sheet = """
                <sheetData><row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="inlineStr"><is><t>신청자</t></is></c></row>
                <row r="2"><c r="A2" t="s"><v>1</v></c><c r="B2"><v>478</v></c><c r="C2" s="3"/></row></sheetData>
                """;

        assertThat(shared).containsExactly("단지명", "청주율량9", "");
        assertThat(ApplyStatusFileReader.sheetText(sheet, shared)).isEqualTo("단지명 | 신청자\n청주율량9 | 478\n");
    }

    @Test
    void 엑셀의_빈_칸은_자리를_지켜_열이_어긋나지_않게_한다() {
        // 둘째 줄은 B칸(모집)이 비어 있다. 빈 칸을 버리면 신청자 12가 모집 자리로 당겨진다
        String sheet = "<sheetData>"
                + "<row r=\"1\"><c r=\"A1\" t=\"inlineStr\"><is><t>형별</t></is></c><c r=\"B1\" t=\"inlineStr\"><is><t>모집</t></is></c>"
                + "<c r=\"C1\" t=\"inlineStr\"><is><t>신청</t></is></c></row>"
                + "<row r=\"2\"><c r=\"A2\"><v>46</v></c><c r=\"C2\"><v>12</v></c><c r=\"D2\"/></row>"
                + "</sheetData>";
        assertThat(ApplyStatusFileReader.sheetText(sheet, List.of())).isEqualTo("형별 | 모집 | 신청\n46 |  | 12\n");
    }
}
