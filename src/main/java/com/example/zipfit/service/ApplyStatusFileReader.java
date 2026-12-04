package com.example.zipfit.service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.springframework.web.util.HtmlUtils;

// 신청현황 첨부 중 pdf가 아닌 파일(hwpx, xlsx)에서 글자를 꺼낸다. 둘 다 zip 안에 XML이 든 형식이다.
// 받은 파일은 믿을 수 없는 자료라 디스크에 풀지 않고 메모리에서만 읽고, 푼 크기에 상한을 둔다.
final class ApplyStatusFileReader {
    private static final long MAX_UNZIPPED = 30L * 1024 * 1024; // 압축을 푼 전체 크기 상한
    private static final Pattern SHARED_STRING = Pattern.compile("<si>(.*?)</si>|<si/>", Pattern.DOTALL);
    private static final Pattern SHEET_ROW = Pattern.compile("<row[^>]*>(.*?)</row>", Pattern.DOTALL);
    private static final Pattern CELL = Pattern.compile("<c\\b([^>]*?)(?:/>|>(.*?)</c>)", Pattern.DOTALL);
    private static final Pattern CELL_VALUE = Pattern.compile("<v>(.*?)</v>", Pattern.DOTALL);
    private static final Pattern CELL_COLUMN = Pattern.compile("\\br=\"([A-Z]{1,3})\\d+\"");
    private static final int MAX_COLUMNS = 200; // 칸 자리를 맞출 때 채울 빈 칸의 상한

    private ApplyStatusFileReader() {
    }

    // 읽을 수 있는 형식인지 (파일 이름의 확장자로)
    static boolean isSupported(String fileName) {
        String name = fileName == null ? "" : fileName.toLowerCase();
        return name.endsWith(".hwpx") || name.endsWith(".xlsx");
    }

    // 표의 칸은 " | ", 줄은 줄바꿈으로 나눈 글자. 읽지 못하면 빈 글자
    static String readText(byte[] bytes, String fileName) throws IOException {
        Map<String, String> entries = unzip(bytes);
        String name = fileName.toLowerCase();
        if (name.endsWith(".hwpx")) {
            StringBuilder text = new StringBuilder();
            for (Map.Entry<String, String> entry : entries.entrySet()) {
                if (entry.getKey().matches("Contents/section\\d+\\.xml")) {
                    text.append(hwpxText(entry.getValue())).append('\n');
                }
            }
            return text.toString().strip();
        }
        List<String> shared = sharedStrings(entries.getOrDefault("xl/sharedStrings.xml", ""));
        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, String> entry : entries.entrySet()) {
            if (entry.getKey().matches("xl/worksheets/sheet\\d+\\.xml")) {
                text.append(sheetText(entry.getValue(), shared)).append('\n');
            }
        }
        return text.toString().strip();
    }

    static String hwpxText(String xml) {
        String marked = xml.replaceAll("</hp:tc>", " | ").replaceAll("</hp:tr>", "\n").replaceAll("</hp:p>", " ");
        return plain(marked).replaceAll("[ \\t]+", " ").replaceAll(" ?\\n ?", "\n").strip();
    }

    static List<String> sharedStrings(String xml) {
        List<String> strings = new ArrayList<>();
        Matcher item = SHARED_STRING.matcher(xml);
        while (item.find()) {
            // 발음 표기(<rPh>)는 본문이 아니라 뺀다
            strings.add(item.group(1) == null ? "" : plain(item.group(1).replaceAll("(?s)<rPh.*?</rPh>", "")).strip());
        }
        return strings;
    }

    static String sheetText(String xml, List<String> shared) {
        StringBuilder text = new StringBuilder();
        Matcher row = SHEET_ROW.matcher(xml);
        while (row.find()) {
            List<String> cells = new ArrayList<>();
            Matcher cell = CELL.matcher(row.group(1));
            while (cell.find()) {
                String attributes = cell.group(1);
                String inner = cell.group(2) == null ? "" : cell.group(2);
                Matcher value = CELL_VALUE.matcher(inner);
                String shown;
                if (attributes.contains("t=\"s\"") && value.find()) {
                    int index = parseIndex(value.group(1));
                    shown = index >= 0 && index < shared.size() ? shared.get(index) : "";
                } else if (value.find()) {
                    shown = plain(value.group(1)).strip();
                } else {
                    shown = plain(inner).strip(); // 칸 안에 바로 적힌 글자(inlineStr)
                }
                // 엑셀은 빈 칸을 아예 적지 않는다. 칸 자리(A, B, C…)만큼 빈 칸을 채워야 아래위 줄의 열이 어긋나지 않는다
                Matcher column = CELL_COLUMN.matcher(attributes);
                int index = column.find() ? columnIndex(column.group(1)) : cells.size();
                while (cells.size() < Math.min(index, MAX_COLUMNS)) {
                    cells.add("");
                }
                cells.add(shown);
            }
            while (!cells.isEmpty() && cells.getLast().isEmpty()) {
                cells.removeLast(); // 줄 끝의 빈 칸은 뗀다
            }
            if (!cells.isEmpty()) {
                text.append(String.join(" | ", cells)).append('\n');
            }
        }
        return text.toString();
    }

    // 열 이름을 0부터 세는 번호로: A → 0, B → 1, AA → 26
    private static int columnIndex(String letters) {
        int index = 0;
        for (char letter : letters.toCharArray()) {
            index = index * 26 + (letter - 'A' + 1);
        }
        return index - 1;
    }

    private static int parseIndex(String text) {
        try {
            return Integer.parseInt(text.strip());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    // 태그를 떼고 &amp; 같은 글자를 되돌림
    private static String plain(String xml) {
        return HtmlUtils.htmlUnescape(xml.replaceAll("<[^>]+>", ""));
    }

    // zip 안의 XML 파일을 이름순으로. 이름과 내용만 메모리로 읽는다
    private static Map<String, String> unzip(byte[] bytes) throws IOException {
        Map<String, String> entries = new TreeMap<>();
        long total = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            byte[] buffer = new byte[8192];
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory() || !entry.getName().endsWith(".xml")) {
                    continue;
                }
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                int read;
                while ((read = zip.read(buffer)) > 0) {
                    total += read;
                    if (total > MAX_UNZIPPED) {
                        throw new IOException("압축을 푼 크기가 상한을 넘음");
                    }
                    out.write(buffer, 0, read);
                }
                entries.put(entry.getName(), out.toString(StandardCharsets.UTF_8));
            }
        }
        return entries;
    }
}
