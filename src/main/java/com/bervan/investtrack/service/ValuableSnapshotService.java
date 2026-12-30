package com.bervan.investtrack.service;

import com.bervan.common.search.SearchService;
import com.bervan.history.model.BaseRepository;
import com.bervan.investtrack.api.AssetSnapshotCreateRequest;
import com.bervan.investtrack.api.AssetSnapshotDto;
import com.bervan.investtrack.model.Valuable;
import com.bervan.investtrack.model.ValuableSnapshot;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class ValuableSnapshotService extends AssetSnapshotService<Valuable, ValuableSnapshot> {
    protected ValuableSnapshotService(BaseRepository<ValuableSnapshot, UUID> repository, SearchService searchService) {
        super(repository, searchService, ValuableSnapshot.class, "VALUABLE_ID", "valuable.id");
    }

    public List<ValuableSnapshot> findByValuableId(UUID id) {
        return findByAssetId(id);
    }

    @Override
    protected ValuableSnapshot newSnapshot(Valuable asset) {
        var row = new ValuableSnapshot();
        row.setValuable(asset);
        return row;
    }

    @Override
    protected void apply(ValuableSnapshot row, AssetSnapshotCreateRequest req) {
        if (req.getSnapshotDate() != null) row.setSnapshotDate(req.getSnapshotDate());
        if (req.getAssetValue() != null) row.setAssetValue(req.getAssetValue());
        if (req.getNotes() != null) row.setNotes(req.getNotes());
    }

    @Override
    protected AssetSnapshotDto toDto(UUID id, ValuableSnapshot row) {
        return new AssetSnapshotDto(row.getId(), id, row.getSnapshotDate(), row.getAssetValue(), row.getNotes());
    }
}
