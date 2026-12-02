package com.ranit.connectionHub.notification_service.dto;

import org.springframework.data.domain.Page;

import java.util.List;

/** Stable JSON shape for paginated results (Spring's PageImpl is not meant to be serialised as-is). */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public static <T> PageResponse<T> of(Page<?> page, List<T> content) {
        return new PageResponse<>(content, page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }
}
