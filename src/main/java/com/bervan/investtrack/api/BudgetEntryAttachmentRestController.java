package com.bervan.investtrack.api;

import com.bervan.budget.entry.BudgetEntryAttachment;
import com.bervan.investtrack.service.BudgetEntryAttachmentService;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/invest-track/budget-entries")
public class BudgetEntryAttachmentRestController {
    private final BudgetEntryAttachmentService attachmentService;

    public BudgetEntryAttachmentRestController(BudgetEntryAttachmentService attachmentService) {
        this.attachmentService = attachmentService;
    }

    @GetMapping("/{entryId}/attachments")
    public ResponseEntity<BudgetAttachmentSummaryDto> list(@PathVariable UUID entryId) {
        return ResponseEntity.ok(attachmentService.getSummary(entryId));
    }

    @PostMapping(value = "/{entryId}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<BudgetAttachmentSummaryDto> upload(@PathVariable UUID entryId,
                                                              @RequestParam("files") List<MultipartFile> files) {
        return ResponseEntity.ok(attachmentService.addAttachments(entryId, files));
    }

    @GetMapping("/{entryId}/attachments/{attachmentId}")
    public ResponseEntity<ByteArrayResource> download(@PathVariable UUID entryId,
                                                      @PathVariable UUID attachmentId) {
        BudgetEntryAttachment attachment = attachmentService.getAttachment(entryId, attachmentId);
        MediaType contentType;
        try {
            contentType = MediaType.parseMediaType(attachment.getContentType());
        } catch (Exception ignored) {
            contentType = MediaType.APPLICATION_OCTET_STREAM;
        }
        ContentDisposition disposition = (contentType.getType().equals("image")
                ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(attachment.getFileName(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
                .contentType(contentType)
                .contentLength(attachment.getFileSize())
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(new ByteArrayResource(attachment.getContent()));
    }

    @DeleteMapping("/{entryId}/attachments/{attachmentId}")
    public ResponseEntity<Void> delete(@PathVariable UUID entryId,
                                       @PathVariable UUID attachmentId) {
        attachmentService.deleteAttachment(entryId, attachmentId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/attachment-limits")
    public ResponseEntity<BudgetAttachmentLimitsDto> limits() {
        return ResponseEntity.ok(attachmentService.getLimits());
    }
}
