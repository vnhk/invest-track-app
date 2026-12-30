package com.bervan.investtrack.api;

import com.bervan.common.config.EntityConfigValidator;
import com.bervan.common.mapper.BervanDTOMapper;
import com.bervan.investtrack.model.Vehicle;
import com.bervan.investtrack.service.VehicleService;
import com.bervan.investtrack.service.VehicleSnapshotService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/invest-track/vehicle")
public class VehicleRestController extends AssetRestController<
        Vehicle, VehicleCreateRequest, VehicleResponseDto> {
    private final VehicleService assets;

    protected VehicleRestController(VehicleService service, VehicleSnapshotService snapshots,
            BervanDTOMapper mapper, EntityConfigValidator validator) {
        super(service, snapshots, mapper, validator, Vehicle.class, VehicleCreateRequest.class,
                VehicleResponseDto.class, "vehicles", "vehicle");
        this.assets = service;
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestBody VehicleCreateRequest req) {
        return super.create(req, VehicleResponseDto.class);
    }

    @Override
    protected void deleteAsset(UUID id) {
        assets.deleteVehicle(id);
    }

    @Override
    protected Map<String, Object> metrics(Vehicle asset) {
        return metrics(asset.getInitialValue(), asset.getCurrentValue(), asset.getReturnRate(),
                asset.getInitialDate(), asset.getLatestDate(), asset.getSnapshots());
    }

    @Override
    protected void removeSnapshot(UUID snapshotId) {
        assets.deleteSnapshot(snapshotId);
    }
}
