package com.bervan.investtrack.service;

import com.bervan.budget.entry.BudgetEntry;
import com.bervan.budget.entry.BudgetEntryAttachment;
import com.bervan.budget.entry.BudgetEntryAttachmentRepository;
import com.bervan.budget.entry.BudgetEntryRepository;
import com.bervan.common.service.AuthService;
import com.bervan.investtrack.api.BudgetAttachmentSummaryDto;
import com.bervan.investtrack.api.BudgetAttachmentLimitsDto;
import com.bervan.logging.JsonLogger;
import jakarta.transaction.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class BudgetEntryAttachmentService {
    public static final long MAX_ENTRY_SIZE_BYTES = 5_000_000L;
    public static final int MAX_ATTACHMENT_COUNT = 10;
    private final JsonLogger log = JsonLogger.getLogger(getClass(), "budget");

    private final BudgetEntryRepository entryRepository;
    private final BudgetEntryAttachmentRepository attachmentRepository;
    private final BudgetAttachmentImageCompressor imageCompressor;

    public BudgetEntryAttachmentService(BudgetEntryRepository entryRepository,
                                        BudgetEntryAttachmentRepository attachmentRepository,
                                        BudgetAttachmentImageCompressor imageCompressor) {
        this.entryRepository = entryRepository;
        this.attachmentRepository = attachmentRepository;
        this.imageCompressor = imageCompressor;
    }

    @Transactional
    public BudgetAttachmentSummaryDto getSummary(UUID entryId) {
        ensureEntryExists(entryId);
        List<BudgetAttachmentSummaryDto.AttachmentDto> attachments = attachmentRepository
                .findMetadataByEntryId(entryId).stream().map(BudgetAttachmentSummaryDto::from).toList();
        long totalBytes = safeSize(attachmentRepository.sumFileSizeByEntryId(entryId));
        return new BudgetAttachmentSummaryDto(attachments, totalBytes, MAX_ENTRY_SIZE_BYTES, MAX_ATTACHMENT_COUNT);
    }

    public BudgetAttachmentLimitsDto getLimits() {
        return new BudgetAttachmentLimitsDto(MAX_ENTRY_SIZE_BYTES, MAX_ATTACHMENT_COUNT);
    }

    @Transactional
    public BudgetAttachmentSummaryDto addAttachments(UUID entryId, List<MultipartFile> files) {
        BudgetEntry entry = lockEntry(entryId);
        List<MultipartFile> incoming = files == null ? List.of() : files.stream()
                .filter(file -> file != null && !file.isEmpty()).toList();
        if (incoming.isEmpty()) return getSummary(entryId);

        long existingBytes = safeSize(attachmentRepository.sumFileSizeByEntryId(entryId));
        long existingCount = attachmentRepository.countByBudgetEntry_Id(entryId);
        if (existingCount + incoming.size() > MAX_ATTACHMENT_COUNT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A budget entry can have no more than " + MAX_ATTACHMENT_COUNT + " attachments.");
        }

        List<BudgetAttachmentImageCompressor.CompressedFile> processed = new ArrayList<>();
        long incomingBytes = 0;
        try {
            for (MultipartFile file : incoming) {
                BudgetAttachmentImageCompressor.CompressedFile result = imageCompressor.compress(file);
                incomingBytes += result.content().length;
                processed.add(result);
            }
        } catch (IOException | RuntimeException e) {
            MultipartFile failedFile = incoming.get(processed.size());
            String fileName = failedFile.getOriginalFilename() == null ? "<unnamed>" : failedFile.getOriginalFilename();
            log.error("Failed to process budget attachment '{}' (contentType={}, size={} bytes)",
                    fileName, failedFile.getContentType(), failedFile.getSize(), e);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Could not process attachment '" + fileName + "'. Check that the file is a supported, valid image or document.", e);
        }

        if (existingBytes + incomingBytes > MAX_ENTRY_SIZE_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "All attachments for one budget entry must fit within 5 MB after image compression.");
        }

        LocalDateTime now = LocalDateTime.now();
        for (BudgetAttachmentImageCompressor.CompressedFile file : processed) {
            BudgetEntryAttachment attachment = new BudgetEntryAttachment();
            attachment.setId(UUID.randomUUID());
            attachment.setBudgetEntry(entry);
            attachment.setFileName(file.fileName());
            attachment.setContentType(file.contentType());
            attachment.setFileSize((long) file.content().length);
            attachment.setCreatedAt(now);
            attachment.setContent(file.content());
            attachmentRepository.save(attachment);
        }

        return getSummary(entryId);
    }

    @Transactional
    public BudgetEntryAttachment getAttachment(UUID entryId, UUID attachmentId) {
        ensureEntryExists(entryId);
        return attachmentRepository.findByIdAndBudgetEntry_Id(attachmentId, entryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Attachment not found."));
    }

    @Transactional
    public void deleteAttachment(UUID entryId, UUID attachmentId) {
        lockEntry(entryId);
        BudgetEntryAttachment attachment = attachmentRepository.findByIdAndBudgetEntry_Id(attachmentId, entryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Attachment not found."));
        attachmentRepository.delete(attachment);
    }

    @Transactional
    public void deleteAllForEntry(UUID entryId) {
        attachmentRepository.deleteAllByBudgetEntry_Id(entryId);
    }

    private BudgetEntry lockEntry(UUID entryId) {
        BudgetEntry entry = entryRepository.findByIdForUpdate(entryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Budget entry not found."));
        if (Boolean.TRUE.equals(entry.getDeleted())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Budget entry not found.");
        }
        ensureAccess(entry);
        return entry;
    }

    private void ensureEntryExists(UUID entryId) {
        BudgetEntry entry = entryRepository.findById(entryId)
                .filter(candidate -> !Boolean.TRUE.equals(candidate.getDeleted()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Budget entry not found."));
        ensureAccess(entry);
    }

    private void ensureAccess(BudgetEntry entry) {
        if (!AuthService.hasAccess(entry.getOwners())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Budget entry not found.");
        }
    }

    private long safeSize(Long size) {
        return size == null ? 0L : size;
    }
}
