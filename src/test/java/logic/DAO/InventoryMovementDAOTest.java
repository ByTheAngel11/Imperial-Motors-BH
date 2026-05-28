package logic.DAO;

import logic.DTO.AccountDTO;
import logic.DTO.AccountRole;
import logic.DTO.InventoryMovementDTO;
import logic.DTO.InventoryMovementType;
import logic.DTO.VehicleDTO;
import logic.DTO.VehicleStatus;
import logic.data_access.ConnectionDataBase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class InventoryMovementDAOTest {

    private final InventoryMovementDAO dao = new InventoryMovementDAO();
    private final AccountDAO accountDao = new AccountDAO();
    private final VehicleDAO vehicleDao = new VehicleDAO();

    private Long createdAccountId = null;
    private Long createdVehicleId = null;

    @BeforeEach
    void setUp() throws Exception {
        // limpiar movimientos previos de pruebas por si acaso
        try (ConnectionDataBase db = new ConnectionDataBase();
             Connection conn = db.connectDB();
             Statement st = conn.createStatement()) {
            st.execute("SET FOREIGN_KEY_CHECKS=0");
            st.executeUpdate("DELETE FROM inventory_movement WHERE note LIKE 'test_mv_%'");
            st.execute("SET FOREIGN_KEY_CHECKS=1");
        }

        long ts = System.currentTimeMillis();

        // crear cuenta de prueba
        AccountDTO acc = new AccountDTO();
        acc.setEmail("test_acc_" + ts + "@example.com");
        acc.setPasswordHash("testhash");
        acc.setRole(AccountRole.ADMINISTRATOR);
        acc.setIsActive(true);
        LocalDateTime now = LocalDateTime.now();
        acc.setCreatedAt(now);
        acc.setUpdatedAt(now);
        acc.setDeletedAt(null);
        boolean accInserted = accountDao.insertAccount(acc);
        assertTrue(accInserted, "No se pudo insertar account de prueba en @BeforeEach");
        createdAccountId = acc.getAccountId();
        assertNotNull(createdAccountId);

        // crear vehículo de prueba con VIN único (máx 17 chars)
        String vin;
        try (ConnectionDataBase db2 = new ConnectionDataBase();
             Connection conn2 = db2.connectDB();
             PreparedStatement ps = conn2.prepareStatement("SELECT COUNT(*) FROM vehicle WHERE vin = ?")) {

            boolean exists;
            do {
                String raw = UUID.randomUUID().toString().replace("-", "").toUpperCase();
                vin = raw.length() > 17 ? raw.substring(0, 17) : raw;
                ps.setString(1, vin);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    exists = rs.getInt(1) > 0;
                }
            } while (exists);
        }

        VehicleDTO v = new VehicleDTO();
        v.setVin(vin);
        v.setMake("Make");
        v.setModel("Model");
        v.setModelYear((short) 2022);
        v.setColor("Negro");
        v.setMileageKm(null);
        v.setPrice(BigDecimal.valueOf(1000));
        v.setStatus(VehicleStatus.DISPONIBLE);
        v.setSupplierId(null);
        v.setAcquisitionDate(null);
        v.setCreatedAt(now);
        v.setUpdatedAt(now);
        v.setDeletedAt(null);
        boolean vehInserted = vehicleDao.insertVehicle(v);
        assertTrue(vehInserted, "No se pudo insertar vehicle de prueba en @BeforeEach");
        createdVehicleId = v.getVehicleId();
        assertNotNull(createdVehicleId);
    }

    @AfterEach
    void tearDown() throws Exception {
        // eliminar movimientos de prueba
        try (ConnectionDataBase db = new ConnectionDataBase();
             Connection conn = db.connectDB();
             Statement st = conn.createStatement()) {
            st.execute("SET FOREIGN_KEY_CHECKS=0");
            st.executeUpdate("DELETE FROM inventory_movement WHERE note LIKE 'test_mv_%'");
            st.execute("SET FOREIGN_KEY_CHECKS=1");
        }

        // eliminación lógica de account y vehicle creados (si fueron creados)
        if (createdAccountId != null) {
            try {
                accountDao.deleteAccount(createdAccountId);
            } catch (Exception ignored) {}
            createdAccountId = null;
        }
        if (createdVehicleId != null) {
            try {
                vehicleDao.deleteVehicle(createdVehicleId);
            } catch (Exception ignored) {}
            createdVehicleId = null;
        }
    }

    @Test
    void insertInventoryMovementCreatesAndMaps() throws Exception {
        InventoryMovementDTO movement = new InventoryMovementDTO();
        movement.setVehicleId(createdVehicleId);
        movement.setType(InventoryMovementType.ALTA);
        movement.setRefTable(null);
        movement.setRefId(null);
        movement.setNote("test_mv_insertCreatesAndMaps");
        movement.setAccountId(createdAccountId);
        movement.setCreatedAt(LocalDateTime.now());

        boolean inserted = dao.insertInventoryMovement(movement);
        assertTrue(inserted, "insertInventoryMovement debe devolver true");
        assertNotNull(movement.getMovementId());
        assertTrue(movement.getMovementId() > 0);

        InventoryMovementDTO found = dao.findInventoryMovementById(movement.getMovementId());
        assertNotNull(found);
        assertEquals(movement.getVehicleId(), found.getVehicleId());
        assertEquals(movement.getType(), found.getType());
        assertEquals(movement.getNote(), found.getNote());
        assertEquals(movement.getAccountId(), found.getAccountId());
    }

    @Test
    void getLastMovementByVehicleIdReturnsLatest() throws Exception {
        long vehicleId = createdVehicleId;

        InventoryMovementDTO older = new InventoryMovementDTO();
        older.setVehicleId(vehicleId);
        older.setType(InventoryMovementType.AJUSTE);
        older.setNote("test_mv_older");
        older.setAccountId(createdAccountId);
        older.setCreatedAt(LocalDateTime.now().minusMinutes(10));

        InventoryMovementDTO newer = new InventoryMovementDTO();
        newer.setVehicleId(vehicleId);
        newer.setType(InventoryMovementType.VENTA);
        newer.setNote("test_mv_newer");
        newer.setAccountId(createdAccountId);
        newer.setCreatedAt(LocalDateTime.now());

        assertTrue(dao.insertInventoryMovement(older), "Inserción older debe tener éxito");
        assertTrue(dao.insertInventoryMovement(newer), "Inserción newer debe tener éxito");

        InventoryMovementDTO last = dao.getLastMovementByVehicleId(vehicleId);
        assertNotNull(last);
        assertEquals(newer.getType(), last.getType());
        assertEquals(newer.getNote(), last.getNote());
    }
}
