package com.bervan.investtrack.api;

import com.bervan.common.config.EntityConfigValidator;
import com.bervan.common.controller.BaseOwnedController;
import com.bervan.common.controller.ImportResult;
import com.bervan.common.mapper.BervanDTOMapper;
import com.bervan.common.model.BervanOwnedBaseEntity;
import com.bervan.investtrack.service.AssetSnapshotService;
import com.bervan.common.service.BaseService;
import com.bervan.core.model.BaseDTO;
import com.bervan.core.model.BaseModel;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;

/** Shared API for individually valued assets. Wallets have a separate cash flow contract. */
public abstract class AssetRestController<A extends BervanOwnedBaseEntity<UUID> & BaseModel<UUID>,
        Q extends BaseDTO<UUID>, D extends BaseDTO<UUID>>
        extends BaseOwnedController<A, UUID> {
    private final AssetSnapshotService<A, ?> snapshots;
    private final Class<A> assetType;
    private final Class<Q> requestType;
    private final Class<D> responseType;
    private final String exportName;
    private final String csvName;

    protected AssetRestController(BaseService<UUID, A> service, AssetSnapshotService<A, ?> snapshots,
                                  BervanDTOMapper mapper, EntityConfigValidator validator,
                                  Class<A> assetType, Class<Q> requestType, Class<D> responseType,
                                  String exportName, String csvName) {
        super(service, mapper, validator, assetType.getSimpleName());
        this.snapshots = snapshots;
        this.assetType = assetType;
        this.requestType = requestType;
        this.responseType = responseType;
        this.exportName = exportName;
        this.csvName = csvName;
    }

    @GetMapping
    public ResponseEntity<Page<D>> list(@RequestParam MultiValueMap<String, String> allParams,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return super.search(allParams, page, size, responseType, assetType);
    }

    @GetMapping("/{id}")
    public ResponseEntity<D> getById(@PathVariable UUID id) {
        return super.getById(id, responseType);
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> update(@PathVariable UUID id, @RequestBody Q req) {
        req.setId(id);
        return super.update(req);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(@PathVariable UUID id) {
        deleteAsset(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/snapshots")
    public ResponseEntity<List<AssetSnapshotDto>> getSnapshots(@PathVariable UUID id) {
        return ResponseEntity.ok(snapshots.list(id));
    }

    @PostMapping("/{id}/snapshots")
    public ResponseEntity<AssetSnapshotDto> createSnapshot(@PathVariable UUID id,
                                                          @RequestBody AssetSnapshotCreateRequest req) {
        return service.loadById(id)
                .map(asset -> ResponseEntity.ok(snapshots.createSnapshot(id, asset, req)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PutMapping("/{id}/snapshots/{snapshotId}")
    public ResponseEntity<AssetSnapshotDto> updateSnapshot(@PathVariable UUID id, @PathVariable UUID snapshotId,
                                                          @RequestBody AssetSnapshotCreateRequest req) {
        return snapshots.updateSnapshot(id, snapshotId, req).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}/snapshots/{snapshotId}")
    public ResponseEntity<Void> deleteSnapshot(@PathVariable UUID id, @PathVariable UUID snapshotId) {
        if (snapshots.findSnapshot(id, snapshotId).isEmpty()) return ResponseEntity.notFound().build();
        removeSnapshot(snapshotId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/snapshots/export")
    public ResponseEntity<byte[]> exportSnapshotsCsv(@PathVariable UUID id) {
        String filename = csvName + "-" + id + "-snapshots.csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(snapshots.exportSnapshotsToCsv(id).getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/{id}/metrics")
    public ResponseEntity<Map<String, Object>> getMetrics(@PathVariable UUID id) {
        return service.loadById(id).map(asset -> ResponseEntity.ok(metrics(asset)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    protected Map<String, Object> metrics(BigDecimal initial, BigDecimal current, BigDecimal rate,
                                          LocalDate first, LocalDate last, List<?> rows) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("initialValue", initial);
        result.put("currentValue", current);
        result.put("returnRate", rate);
        result.put("totalGain", current.subtract(initial));
        result.put("initialDate", first);
        result.put("latestDate", last);
        result.put("snapshotsCount", rows == null ? 0 : rows.size());
        return result;
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam MultiValueMap<String, String> allParams) {
        return super.exportAll(allParams, responseType, exportName, assetType);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImportResult> importData(@RequestParam("file") MultipartFile file) {
        return super.importAll(file, requestType);
    }

    protected abstract void deleteAsset(UUID id);
    protected abstract Map<String, Object> metrics(A asset);
    protected abstract void removeSnapshot(UUID snapshotId);
}
