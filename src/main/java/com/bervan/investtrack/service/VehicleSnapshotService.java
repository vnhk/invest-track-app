package com.bervan.investtrack.service;

import com.bervan.common.search.SearchService;
import com.bervan.history.model.BaseRepository;
import com.bervan.investtrack.api.AssetSnapshotCreateRequest;
import com.bervan.investtrack.api.AssetSnapshotDto;
import com.bervan.investtrack.model.Vehicle;
import com.bervan.investtrack.model.VehicleSnapshot;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class VehicleSnapshotService extends AssetSnapshotService<Vehicle, VehicleSnapshot> {
    protected VehicleSnapshotService(BaseRepository<VehicleSnapshot, UUID> repository, SearchService searchService) {
        super(repository, searchService, VehicleSnapshot.class, "VEHICLE_ID", "vehicle.id");
    }

    public List<VehicleSnapshot> findByVehicleId(UUID id) {
        return findByAssetId(id);
    }

    @Override
    protected VehicleSnapshot newSnapshot(Vehicle asset) {
        var row = new VehicleSnapshot();
        row.setVehicle(asset);
        return row;
    }

    @Override
    protected void apply(VehicleSnapshot row, AssetSnapshotCreateRequest req) {
        if (req.getSnapshotDate() != null) row.setSnapshotDate(req.getSnapshotDate());
        if (req.getAssetValue() != null) row.setAssetValue(req.getAssetValue());
        if (req.getNotes() != null) row.setNotes(req.getNotes());
    }

    @Override
    protected AssetSnapshotDto toDto(UUID id, VehicleSnapshot row) {
        return new AssetSnapshotDto(row.getId(), id, row.getSnapshotDate(), row.getAssetValue(), row.getNotes());
    }
}
