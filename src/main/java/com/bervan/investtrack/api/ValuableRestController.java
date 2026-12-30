package com.bervan.investtrack.api;

import com.bervan.common.config.EntityConfigValidator;
import com.bervan.common.mapper.BervanDTOMapper;
import com.bervan.investtrack.model.Valuable;
import com.bervan.investtrack.service.ValuableService;
import com.bervan.investtrack.service.ValuableSnapshotService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/invest-track/valuable")
public class ValuableRestController extends AssetRestController<
        Valuable, ValuableCreateRequest, ValuableResponseDto> {
    private final ValuableService assets;

    protected ValuableRestController(ValuableService service, ValuableSnapshotService snapshots,
            BervanDTOMapper mapper, EntityConfigValidator validator) {
        super(service, snapshots, mapper, validator, Valuable.class, ValuableCreateRequest.class,
                ValuableResponseDto.class, "valuables", "valuable");
        this.assets = service;
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestBody ValuableCreateRequest req) {
        return super.create(req, ValuableResponseDto.class);
    }

    @Override
    protected void deleteAsset(UUID id) {
        assets.deleteValuable(id);
    }

    @Override
    protected Map<String, Object> metrics(Valuable asset) {
        return metrics(asset.getInitialValue(), asset.getCurrentValue(), asset.getReturnRate(),
                asset.getInitialDate(), asset.getLatestDate(), asset.getSnapshots());
    }

    @Override
    protected void removeSnapshot(UUID snapshotId) {
        assets.deleteSnapshot(snapshotId);
    }
}
