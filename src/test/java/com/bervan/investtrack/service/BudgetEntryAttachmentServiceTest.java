package com.bervan.investtrack.service;

import com.bervan.budget.entry.BudgetEntry;
import com.bervan.budget.entry.BudgetEntryAttachment;
import com.bervan.budget.entry.BudgetEntryAttachmentRepository;
import com.bervan.budget.entry.BudgetEntryRepository;
import com.bervan.common.service.AuthService;
import com.bervan.investtrack.api.BudgetEntryDto;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class BudgetEntryAttachmentServiceTest {
    private final BudgetEntryRepository entryRepository = mock(BudgetEntryRepository.class);
    private final BudgetEntryAttachmentRepository attachmentRepository = mock(BudgetEntryAttachmentRepository.class);
    private final BudgetAttachmentImageCompressor imageCompressor = mock(BudgetAttachmentImageCompressor.class);
    private final UUID entryId = UUID.randomUUID();
    private final BudgetEntry entry = new BudgetEntry();
    private MockedStatic<AuthService> authService;
    private BudgetEntryAttachmentService service;

    @BeforeEach
    void setUp() {
        entry.setId(entryId);
        when(entryRepository.findByIdForUpdate(entryId)).thenReturn(Optional.of(entry));
        when(entryRepository.findById(entryId)).thenReturn(Optional.of(entry));
        when(attachmentRepository.sumFileSizeByEntryId(entryId)).thenReturn(0L);
        when(attachmentRepository.countByBudgetEntry_Id(entryId)).thenReturn(0L);
        when(attachmentRepository.findMetadataByEntryId(entryId)).thenReturn(List.of());
        authService = mockStatic(AuthService.class);
        authService.when(() -> AuthService.hasAccess(anyCollection())).thenReturn(true);
        service = new BudgetEntryAttachmentService(entryRepository, attachmentRepository, imageCompressor);
    }

    @AfterEach
    void tearDown() {
        authService.close();
    }

    @Test
    void acceptsAnAttachmentTotalAtExactlyFiveMegabytes() throws Exception {
        MockMultipartFile file = file("exact.bin", new byte[]{1});
        byte[] storedContent = new byte[5_000_000];
        when(imageCompressor.compress(file)).thenReturn(new BudgetAttachmentImageCompressor.CompressedFile(
                "exact.bin", "application/octet-stream", storedContent));

        service.addAttachments(entryId, List.of(file));

        verify(attachmentRepository).save(argThat(attachment -> attachment.getFileSize() == 5_000_000L
                && attachment.getContent().length == 5_000_000));
    }

    @Test
    void allowsEntriesWithNoAttachments() {
        var summary = service.addAttachments(entryId, List.of());

        assertThat(summary.attachments()).isEmpty();
        assertThat(summary.totalSizeBytes()).isZero();
        verifyNoInteractions(imageCompressor);
        verify(attachmentRepository, never()).save(any(BudgetEntryAttachment.class));
    }

    @Test
    void countsMixedFilesTogetherAgainstTheEntryLimit() throws Exception {
        when(attachmentRepository.sumFileSizeByEntryId(entryId)).thenReturn(4_000_000L);
        MockMultipartFile image = new MockMultipartFile("files", "receipt.jpg", "image/jpeg", new byte[]{1});
        MockMultipartFile document = file("invoice.pdf", new byte[]{2});
        when(imageCompressor.compress(image)).thenReturn(compressed("receipt.jpg", 500_000));
        when(imageCompressor.compress(document)).thenReturn(compressed("invoice.pdf", 500_000));

        service.addAttachments(entryId, List.of(image, document));

        verify(attachmentRepository, times(2)).save(any(BudgetEntryAttachment.class));
    }

    @Test
    void rejectsAggregateOverflowWithoutSavingAnyIncomingAttachment() throws Exception {
        when(attachmentRepository.sumFileSizeByEntryId(entryId)).thenReturn(4_000_000L);
        MockMultipartFile file = file("overflow.bin", new byte[]{1});
        when(imageCompressor.compress(file)).thenReturn(compressed("overflow.bin", 1_000_001));

        assertThatThrownBy(() -> service.addAttachments(entryId, List.of(file)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("fit within 5 MB");

        verify(attachmentRepository, never()).save(any(BudgetEntryAttachment.class));
    }

    @Test
    void rejectsTheEleventhAttachmentBeforeProcessingIt() throws Exception {
        when(attachmentRepository.countByBudgetEntry_Id(entryId)).thenReturn(10L);
        MockMultipartFile file = file("eleventh.bin", new byte[]{1});

        assertThatThrownBy(() -> service.addAttachments(entryId, List.of(file)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("no more than 10");

        verifyNoInteractions(imageCompressor);
        verify(attachmentRepository, never()).save(any(BudgetEntryAttachment.class));
    }

    @Test
    void processesEveryUploadBeforeSavingAnyWhenOneFileIsInvalid() throws Exception {
        MockMultipartFile first = file("first.txt", new byte[]{1});
        MockMultipartFile invalid = file("invalid.jpg", new byte[]{2});
        when(imageCompressor.compress(first)).thenReturn(compressed("first.txt", 1));
        when(imageCompressor.compress(invalid)).thenThrow(new IllegalArgumentException("invalid image"));

        assertThatThrownBy(() -> service.addAttachments(entryId, List.of(first, invalid)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Could not process attachment");

        verify(attachmentRepository, never()).save(any(BudgetEntryAttachment.class));
    }

    @Test
    void deniesAttachmentOperationsForAnEntryTheUserCannotAccess() {
        authService.when(() -> AuthService.hasAccess(anyCollection())).thenReturn(false);

        assertThatThrownBy(() -> service.addAttachments(entryId, List.of(file("secret.txt", new byte[]{1}))))
                .isInstanceOf(ResponseStatusException.class);

        verifyNoInteractions(imageCompressor);
        verify(attachmentRepository, never()).save(any(BudgetEntryAttachment.class));
    }

    @Test
    void removesAnAttachmentAndItsStoredContent() {
        UUID attachmentId = UUID.randomUUID();
        BudgetEntryAttachment attachment = new BudgetEntryAttachment();
        attachment.setId(attachmentId);
        attachment.setBudgetEntry(entry);
        attachment.setContent(new byte[]{1, 2, 3});
        when(attachmentRepository.findByIdAndBudgetEntry_Id(attachmentId, entryId)).thenReturn(Optional.of(attachment));

        service.deleteAttachment(entryId, attachmentId);

        verify(attachmentRepository).delete(attachment);
    }

    @Test
    void deniesDownloadAndDeletionWhenTheUserCannotAccessTheEntry() {
        UUID attachmentId = UUID.randomUUID();
        authService.when(() -> AuthService.hasAccess(anyCollection())).thenReturn(false);

        assertThatThrownBy(() -> service.getAttachment(entryId, attachmentId))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.deleteAttachment(entryId, attachmentId))
                .isInstanceOf(ResponseStatusException.class);

        verifyNoInteractions(attachmentRepository);
    }

    @Test
    void ordinaryBudgetEntryResponsesDoNotExposeAttachmentBinaryContent() throws Exception {
        BudgetEntryDto dto = new BudgetEntryDto();
        dto.setId(entryId);
        dto.setName("Lunch");
        String json = new ObjectMapper().writeValueAsString(dto);

        assertThat(json).contains("Lunch").doesNotContain("attachments", "content");
    }

    private MockMultipartFile file(String name, byte[] content) {
        return new MockMultipartFile("files", name, "application/octet-stream", content);
    }

    private BudgetAttachmentImageCompressor.CompressedFile compressed(String name, int size) {
        return new BudgetAttachmentImageCompressor.CompressedFile(name, "application/octet-stream", new byte[size]);
    }
}
