package com.example.zipfit.service;

import java.nio.file.Path;

public record ShNoticeUploadedEvent(
        long noticeId, Path pdf
) {
}
