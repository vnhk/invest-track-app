package com.bervan.investtrack.service;

import com.bervan.common.search.SearchService;
import com.bervan.history.model.BaseRepository;
import com.bervan.investtrack.api.AssetSnapshotCreateRequest;
import com.bervan.investtrack.api.AssetSnapshotDto;
import com.bervan.investtrack.model.RealEstate;
import com.bervan.investtrack.model.RealEstateSnapshot;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class RealEstateSnapshotService extends AssetSnapshotService<RealEstate, RealEstateSnapshot> {
    protected RealEstateSnapshotService(BaseRepository<RealEstateSnapshot, UUID> repository, SearchService searchService) {
        super(repository, searchService, RealEstateSnapshot.class, "REAL_ESTATE_ID", "realEstate.id");
    }

    public List<RealEstateSnapshot> findByRealEstateId(UUID id) {
        return findByAssetId(id);
    }

    @Override
    protected RealEstateSnapshot newSnapshot(RealEstate asset) {
        var row = new RealEstateSnapshot();
        row.setRealEstate(asset);
        return row;
    }

    @Override
    protected void apply(RealEstateSnapshot row, AssetSnapshotCreateRequest req) {
        if (req.getSnapshotDate() != null) row.setSnapshotDate(req.getSnapshotDate());
        if (req.getAssetValue() != null) row.setAssetValue(req.getAssetValue());
        if (req.getNotes() != null) row.setNotes(req.getNotes());
    }

    @Override
    protected AssetSnapshotDto toDto(UUID id, RealEstateSnapshot row) {
        return new AssetSnapshotDto(row.getId(), id, row.getSnapshotDate(), row.getAssetValue(), row.getNotes());
    }
}
