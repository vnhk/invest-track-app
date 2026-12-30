package com.bervan.investtrack.service;

import com.bervan.common.model.BervanOwnedBaseEntity;
import com.bervan.common.search.SearchRequest;
import com.bervan.common.search.SearchService;
import com.bervan.common.search.model.SearchOperation;
import com.bervan.common.search.model.SortDirection;
import com.bervan.common.service.AuthService;
import com.bervan.common.service.BaseService;
import com.bervan.history.model.BaseRepository;
import com.bervan.investtrack.api.AssetSnapshotCreateRequest;
import com.bervan.investtrack.api.AssetSnapshotDto;
import org.springframework.data.domain.Pageable;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public abstract class AssetSnapshotService<A, S extends BervanOwnedBaseEntity<UUID>> extends BaseService<UUID, S> {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private final Class<S> type;
    private final String group;
    private final String parentId;

    protected AssetSnapshotService(BaseRepository<S, UUID> repository, SearchService search, Class<S> type,
                                   String group, String parentId) {
        super(repository, search);
        this.type = type;
        this.group = group;
        this.parentId = parentId;
    }

    protected List<S> findByAssetId(UUID id) {
        var request = new SearchRequest();
        request.addCriterion(group, type, parentId, SearchOperation.EQUALS_OPERATION, id);
        return load(request, Pageable.ofSize(1_000_000), "snapshotDate", SortDirection.DESC, null).stream().toList();
    }

    public List<AssetSnapshotDto> list(UUID id) {
        return findByAssetId(id).stream().map(row -> toDto(id, row)).toList();
    }

    public Optional<S> findSnapshot(UUID id, UUID snapshotId) {
        return findByAssetId(id).stream().filter(row -> row.getId().equals(snapshotId)).findFirst();
    }

    public AssetSnapshotDto createSnapshot(UUID id, A asset, AssetSnapshotCreateRequest request) {
        S row = newSnapshot(asset);
        row.setId(UUID.randomUUID());
        apply(row, request);
        row.setDeleted(false);
        row.addOwner(AuthService.getLoggedUser().orElseThrow());
        return toDto(id, save(row));
    }

    public Optional<AssetSnapshotDto> updateSnapshot(UUID id, UUID snapshotId, AssetSnapshotCreateRequest request) {
        return findSnapshot(id, snapshotId).map(row -> {
            apply(row, request);
            return toDto(id, save(row));
        });
    }

    public String exportSnapshotsToCsv(UUID id) {
        var csv = new StringBuilder("Snapshot Date,Asset Value,Notes\n");
        for (S row : findByAssetId(id)) {
            var snapshot = toDto(id, row);
            String notes = snapshot.getNotes() == null ? "" : snapshot.getNotes().replace("\"", "\"\"");
            csv.append(snapshot.getSnapshotDate().format(DATE)).append(',')
                    .append(snapshot.getAssetValue()).append(",\"").append(notes).append("\"\n");
        }
        return csv.toString();
    }

    protected abstract S newSnapshot(A asset);
    protected abstract void apply(S row, AssetSnapshotCreateRequest request);
    protected abstract AssetSnapshotDto toDto(UUID id, S row);
}
