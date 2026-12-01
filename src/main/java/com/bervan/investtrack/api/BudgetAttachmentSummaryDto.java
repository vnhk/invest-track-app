package com.bervan.investtrack.api;

import com.bervan.budget.entry.BudgetEntryAttachmentRepository;

import java.util.List;

public record BudgetAttachmentSummaryDto(
        List<AttachmentDto> attachments,
        long totalSizeBytes,
        long maximumEntrySizeBytes,
        int maximumAttachmentCount
) {
    public static AttachmentDto from(BudgetEntryAttachmentRepository.AttachmentMetadata metadata) {
        return new AttachmentDto(metadata.getId(), metadata.getFileName(), metadata.getContentType(),
                metadata.getFileSize(), metadata.getCreatedAt());
    }

    public record AttachmentDto(
            java.util.UUID id,
            String fileName,
            String contentType,
            Long fileSize,
            java.time.LocalDateTime createdAt
    ) {
    }
}
