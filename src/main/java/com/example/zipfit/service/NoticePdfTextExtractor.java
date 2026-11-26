package com.example.zipfit.service;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

@Component
public class NoticePdfTextExtractor { // 공고문 pdf에서 글자를 쪽별로 꺼냄
    private static final int MIN_TEXT_LENGTH = 1000; // 이보다 적으면 못 읽은 것으로 봄

    public record PageText(int page, String text) {
    } // 쪽 번호와 글자

    public List<PageText> extract(Path path) throws IOException {
        try (PDDocument document = Loader.loadPDF(path.toFile())) { // 끝나면 pdf닫기
            PDFTextStripper stripper = new PDFTextStripper(); // 글자 꺼내는 도구
            List<PageText> pages = new ArrayList<>(); // 쪽별 결과 모음 목록
            for (int page = 1; page <= document.getNumberOfPages(); page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                pages.add(new PageText(page, stripper.getText(document).strip())); // 앞뒤 공백 제거
            }
            return pages;
        }
    }
    // 글자가 너무 적으면 true (이미지 pdf 등)
    public boolean isUnreadable(List<PageText> pages) {
        int total = 0; // 전체 글자 수
        for (PageText page : pages) {
            total += page.text().length();
        }
        return total < MIN_TEXT_LENGTH;
    }
}
