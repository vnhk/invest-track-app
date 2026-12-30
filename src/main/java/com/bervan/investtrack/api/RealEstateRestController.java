package com.bervan.investtrack.api;

import com.bervan.common.config.EntityConfigValidator;
import com.bervan.common.mapper.BervanDTOMapper;
import com.bervan.investtrack.model.RealEstate;
import com.bervan.investtrack.service.RealEstateService;
import com.bervan.investtrack.service.RealEstateSnapshotService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/invest-track/real-estate")
public class RealEstateRestController extends AssetRestController<
        RealEstate, RealEstateCreateRequest, RealEstateResponseDto> {
    private final RealEstateService assets;

    protected RealEstateRestController(RealEstateService service, RealEstateSnapshotService snapshots,
            BervanDTOMapper mapper, EntityConfigValidator validator) {
        super(service, snapshots, mapper, validator, RealEstate.class, RealEstateCreateRequest.class,
                RealEstateResponseDto.class, "real_estates", "real-estate");
        this.assets = service;
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestBody RealEstateCreateRequest req) {
        return super.create(req, RealEstateResponseDto.class);
    }

    @Override
    protected void deleteAsset(UUID id) {
        assets.deleteRealEstate(id);
    }

    @Override
    protected Map<String, Object> metrics(RealEstate asset) {
        return metrics(asset.getInitialValue(), asset.getCurrentValue(), asset.getReturnRate(),
                asset.getInitialDate(), asset.getLatestDate(), asset.getSnapshots());
    }

    @Override
    protected void removeSnapshot(UUID snapshotId) {
        assets.deleteSnapshot(snapshotId);
    }
}
