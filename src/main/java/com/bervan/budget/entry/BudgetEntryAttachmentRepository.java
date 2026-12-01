package com.bervan.budget.entry;

import com.bervan.history.model.BaseRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface BudgetEntryAttachmentRepository extends BaseRepository<BudgetEntryAttachment, UUID> {

    interface AttachmentMetadata {
        UUID getId();
        String getFileName();
        String getContentType();
        Long getFileSize();
        java.time.LocalDateTime getCreatedAt();
    }

    @Query("select a.id as id, a.fileName as fileName, a.contentType as contentType, " +
            "a.fileSize as fileSize, a.createdAt as createdAt " +
            "from BudgetEntryAttachment a where a.budgetEntry.id = :entryId order by a.createdAt")
    List<AttachmentMetadata> findMetadataByEntryId(@Param("entryId") UUID entryId);

    long countByBudgetEntry_Id(UUID entryId);

    @Query("select coalesce(sum(a.fileSize), 0) from BudgetEntryAttachment a where a.budgetEntry.id = :entryId")
    Long sumFileSizeByEntryId(@Param("entryId") UUID entryId);

    Optional<BudgetEntryAttachment> findByIdAndBudgetEntry_Id(UUID attachmentId, UUID entryId);

    void deleteAllByBudgetEntry_Id(UUID entryId);
}
