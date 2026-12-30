package com.bervan.investtrack.api;

import com.bervan.common.config.EntityConfigValidator;
import com.bervan.common.mapper.BervanDTOMapper;
import com.bervan.common.user.User;
import com.bervan.investtrack.model.Vehicle;
import com.bervan.investtrack.model.VehicleSnapshot;
import com.bervan.investtrack.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AssetControllerTest {
    private final VehicleService assets = mock(VehicleService.class);
    private final VehicleSnapshotService snapshots = spy(new VehicleSnapshotService(null, null) {});
    private final BervanDTOMapper mapper = mock(BervanDTOMapper.class);
    private final EntityConfigValidator validator = mock(EntityConfigValidator.class);
    private final VehicleRestController vehicles = new VehicleRestController(assets, snapshots, mapper, validator);
    private final UUID id = UUID.randomUUID();

    @Test
    void allAssetRoutesKeepTheirRequestTypesAndExportNames() throws Exception {
        var propertySnapshots = mock(RealEstateSnapshotService.class);
        var valuableSnapshots = mock(ValuableSnapshotService.class);
        var mvc = MockMvcBuilders.standaloneSetup(vehicles,
                new RealEstateRestController(mock(RealEstateService.class), propertySnapshots, mapper, validator),
                new ValuableRestController(mock(ValuableService.class), valuableSnapshots, mapper, validator)).build();
        doReturn("csv").when(snapshots).exportSnapshotsToCsv(id);
        when(propertySnapshots.exportSnapshotsToCsv(id)).thenReturn("csv");
        when(valuableSnapshots.exportSnapshotsToCsv(id)).thenReturn("csv");
        for (String type : List.of("vehicle", "valuable", "real-estate")) {
            String path = "/api/invest-track/" + type + "/" + id;
            mvc.perform(get(path + "/snapshots/export"))
                    .andExpect(status().isOk()).andExpect(content().string("csv"))
                    .andExpect(header().string("Content-Disposition",
                            "attachment; filename=\"" + type + "-" + id + "-snapshots.csv\""));
            mvc.perform(put(path).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isNotFound());
        }
        verify(assets).loadById(id);
    }

    @Test
    void missingOrUnrelatedSnapshotsAreNeverChanged() {
        var other = new VehicleSnapshot();
        other.setId(UUID.randomUUID());
        stubRows(other);
        var input = new AssetSnapshotCreateRequest();
        assertEquals(404, vehicles.createSnapshot(id, input).getStatusCode().value());
        assertEquals(404, vehicles.updateSnapshot(id, UUID.randomUUID(), input).getStatusCode().value());
        assertEquals(404, vehicles.deleteSnapshot(id, UUID.randomUUID()).getStatusCode().value());
        verify(snapshots, never()).save(any(VehicleSnapshot.class));
        verify(assets, never()).deleteSnapshot(any());
    }

    @Test
    void snapshotCreationAndPartialUpdateKeepTheOriginalAssetAndOwner() {
        var owner = new User();
        owner.setId(UUID.randomUUID());
        var vehicle = new Vehicle();
        vehicle.setId(id);
        var date = LocalDate.of(2026, 1, 2);
        when(assets.loadById(id)).thenReturn(Optional.of(vehicle));
        doAnswer(call -> {
            VehicleSnapshot snapshot = call.getArgument(0);
            if (vehicle.getSnapshots().isEmpty()) vehicle.getSnapshots().add(snapshot);
            return snapshot;
        }).when(snapshots).save(any(VehicleSnapshot.class));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(owner, null));
        try {
            var created = vehicles.createSnapshot(id, new AssetSnapshotCreateRequest(date, BigDecimal.TEN, "note")).getBody();
            assertNotNull(created.getId());
            var original = vehicle.getSnapshots().get(0);
            assertSame(vehicle, original.getVehicle());
            assertTrue(original.getOwners().contains(owner));
            stubRows(original);
            var changed = vehicles.updateSnapshot(id, created.getId(),
                    new AssetSnapshotCreateRequest(null, BigDecimal.ONE, null)).getBody();
            assertEquals(id, changed.getAssetId());
            assertEquals(date, changed.getSnapshotDate());
            assertEquals("note", changed.getNotes());
            assertEquals(BigDecimal.ONE, changed.getAssetValue());
            assertEquals(1, vehicles.getMetrics(id).getBody().get("snapshotsCount"));
            assertEquals(204, vehicles.deleteSnapshot(id, created.getId()).getStatusCode().value());
            verify(assets).deleteSnapshot(created.getId());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private void stubRows(VehicleSnapshot row) {
        doReturn(List.of(row)).when(snapshots).load(any(), any(), eq("snapshotDate"), any(), isNull());
    }

    @Test
    void csvKeepsDatePrecisionAndEscapesQuotes() {
        var row = new VehicleSnapshot();
        row.setNotes("say \"hello\"");
        row.setAssetValue(new BigDecimal("100.50"));
        row.setSnapshotDate(LocalDate.of(2026, 9, 8));
        stubRows(row);
        assertEquals("Snapshot Date,Asset Value,Notes\n2026-09-08,100.50,\"say \"\"hello\"\"\"\n",
                snapshots.exportSnapshotsToCsv(id));
    }
}
