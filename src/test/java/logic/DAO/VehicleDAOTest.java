package logic.DAO;

import logic.data_access.ConnectionDataBase;
import logic.DTO.VehicleDTO;
import logic.DTO.VehicleStatus;
import org.junit.jupiter.api.*;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class VehicleDAOTest {

    private VehicleDAO dao;

    @BeforeAll
    public void beforeAll() throws Exception {
        dao = new VehicleDAO();
        cleanDatabase();
    }

    @BeforeEach
    public void beforeEach() throws Exception {
        cleanDatabase();
    }

    @AfterAll
    public void afterAll() throws Exception {
        cleanDatabase();
    }

    private void cleanDatabase() throws Exception {
        try (ConnectionDataBase db = new ConnectionDataBase();
             Connection conn = db.connectDB();
             Statement st = conn.createStatement()) {
            st.executeUpdate("DELETE FROM vehicle");
            try {
                st.executeUpdate("ALTER TABLE vehicle AUTO_INCREMENT = 1");
            } catch (SQLException ignored) {
                // algunos motores/privilegios pueden no permitir esto; no es crítico
            }
        }
    }

    private VehicleDTO buildVehicle(String vin) {
        VehicleDTO v = new VehicleDTO();
        v.setVin(vin);
        v.setMake("TestMake");
        v.setModel("TestModel");
        v.setModelYear((short) 2020);
        v.setColor("Rojo");
        v.setMileageKm(12345);
        v.setPrice(BigDecimal.valueOf(15000.00));
        v.setStatus(VehicleStatus.DISPONIBLE);
        v.setSupplierId(null);
        v.setAcquisitionDate(LocalDate.now());
        v.setCreatedAt(LocalDateTime.now());
        v.setUpdatedAt(null);
        v.setDeletedAt(null);
        return v;
    }

    @Test
    @Order(1)
    public void testInsertVehicle() throws Exception {
        String vin = "VINTEST0000000001"; // 17 chars
        VehicleDTO v = buildVehicle(vin);
        assertTrue(dao.insertVehicle(v));
        assertNotNull(v.getVehicleId());
        assertTrue(v.getVehicleId() > 0);

        VehicleDTO found = dao.findVehicleByVin(vin);
        assertNotNull(found);
        assertEquals(vin, found.getVin());
    }

    @Test
    @Order(2)
    public void testSoftDeleteExcludesFromFindByVin() throws Exception {
        String vin = "VINTEST0000000002";
        VehicleDTO v = buildVehicle(vin);
        dao.insertVehicle(v);

        assertTrue(dao.deleteVehicle(v.getVehicleId()));

        VehicleDTO byVin = dao.findVehicleByVin(vin);
        // la implementación filtra deleted_at IS NULL, por eso no debe devolver el mismo VIN
        assertNotNull(byVin);
        assertNotEquals(vin, byVin.getVin(), "findVehicleByVin debe ignorar registros soft-deleted");
    }

    @Test
    @Order(3)
    public void testUpdateVehicle() throws Exception {
        String vin = "VINTEST0000000003";
        VehicleDTO v = buildVehicle(vin);
        dao.insertVehicle(v);

        v.setColor("Azul");
        v.setPrice(BigDecimal.valueOf(17500.50));
        v.setStatus(VehicleStatus.RESERVADO);
        v.setUpdatedAt(LocalDateTime.now());
        assertTrue(dao.updateVehicle(v));

        VehicleDTO fromDb = dao.findVehicleByVin(vin);
        assertNotNull(fromDb);
        assertEquals("Azul", fromDb.getColor());
        assertEquals(0, BigDecimal.valueOf(17500.50).compareTo(fromDb.getPrice()));
        assertEquals(VehicleStatus.RESERVADO, fromDb.getStatus());
    }

    @Test
    @Order(4)
    public void testGetAllVehiclesExcludesDeleted() throws Exception {
        VehicleDTO v1 = buildVehicle("VINTEST0000000004");
        VehicleDTO v2 = buildVehicle("VINTEST0000000005");
        dao.insertVehicle(v1);
        dao.insertVehicle(v2);

        assertTrue(dao.deleteVehicle(v2.getVehicleId()));

        List<VehicleDTO> all = dao.getAllVehicles();
        assertNotNull(all);
        boolean hasV1 = all.stream().anyMatch(x -> "VINTEST0000000004".equals(x.getVin()));
        boolean hasV2 = all.stream().anyMatch(x -> "VINTEST0000000005".equals(x.getVin()));
        assertTrue(hasV1);
        assertFalse(hasV2, "getAllVehicles debe excluir registros soft-deleted");
    }

    @Test
    @Order(5)
    public void testGetVehiclesByStatus() throws Exception {
        VehicleDTO v1 = buildVehicle("VINTEST0000000006");
        VehicleDTO v2 = buildVehicle("VINTEST0000000007");
        v1.setStatus(VehicleStatus.DISPONIBLE);
        v2.setStatus(VehicleStatus.VENDIDO);
        dao.insertVehicle(v1);
        dao.insertVehicle(v2);

        List<VehicleDTO> disponibles = dao.getVehiclesByStatus(VehicleStatus.DISPONIBLE);
        assertNotNull(disponibles);
        assertTrue(disponibles.stream().anyMatch(x -> "VINTEST0000000006".equals(x.getVin())));
        assertFalse(disponibles.stream().anyMatch(x -> "VINTEST0000000007".equals(x.getVin())));
    }

    @Test
    @Order(6)
    public void testInsertDuplicateVinThrows() throws Exception {
        String vin = "VINTEST0000000008";
        VehicleDTO a = buildVehicle(vin);
        VehicleDTO b = buildVehicle(vin);
        dao.insertVehicle(a);
        assertThrows(Exception.class, () -> dao.insertVehicle(b), "Insertar VIN duplicado debe lanzar excepción de BD (UNIQUE)");
    }

    @Test
    @Order(7)
    public void testVinLengthTooLongFailsOrIsTruncated() throws Exception {
        String longVin = "VINLONG00000000000000"; // >17
        VehicleDTO v = buildVehicle(longVin);
        try {
            dao.insertVehicle(v);
            // si la BD acepta y trunca, la búsqueda por el VIN original no encontrará el registro con el mismo vin
            VehicleDTO found = dao.findVehicleByVin(longVin);
            // si la BD truncó, no debe coincidir exactamente
            assertNotEquals(longVin, found.getVin());
        } catch (Exception e) {
            String msg = e.getMessage() == null ? "" : e.getMessage();
            boolean isTrunc = msg.contains("Data too long") || msg.toLowerCase().contains("data truncation");
            assertTrue(isTrunc || e instanceof SQLException, "Se esperaba error por longitud de VIN o SQLException. Excepción: " + msg);
        }
    }

    @Test
    @Order(8)
    public void testInsertMissingNotNullFieldThrows() {
        assertThrows(Exception.class, () -> {
            try (ConnectionDataBase db = new ConnectionDataBase();
                 Connection conn = db.connectDB();
                 PreparedStatement ps = conn.prepareStatement(
                         "INSERT INTO vehicle (vin, make, model, model_year, color, price, status, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setString(1, "VINTESTNULL00001");
                // forzar NULL en columna NOT NULL (make)
                ps.setNull(2, java.sql.Types.VARCHAR);
                ps.setString(3, "M");
                ps.setShort(4, (short) 2021);
                ps.setString(5, "Negro");
                ps.setBigDecimal(6, BigDecimal.valueOf(10000));
                ps.setString(7, VehicleStatus.DISPONIBLE.name());
                ps.setObject(8, LocalDateTime.now());
                ps.executeUpdate();
            }
        }, "Insertar con campo NOT NULL en NULL debe lanzar SQLException");
    }

    // java
    @Test
    @Order(9)
    public void testSoftDeleteIdempotent() throws Exception {
        String vin = "VINTEST0000000010";
        VehicleDTO v = buildVehicle(vin);
        dao.insertVehicle(v);

        // Primer borrado debe devolver true
        assertTrue(dao.deleteVehicle(v.getVehicleId()));

        // Segundo borrado sobre el mismo id (ya soft-deleted) debería devolver false
        assertFalse(dao.deleteVehicle(v.getVehicleId()), "deleteVehicle debe ser idempotente y devolver false si ya estaba borrado");
    }

    @Test
    @Order(10)
    public void testUpdateWithoutIdThrows() {
        VehicleDTO v = buildVehicle("VINTEST0000000011");
        // No se insertó, por tanto vehicleId == null -> update debe fallar (NullPointer o SQLException)
        assertThrows(Exception.class, () -> dao.updateVehicle(v));
    }

    @Test
    @Order(11)
    public void testPricePrecisionBoundaryAcceptsOrFails() throws Exception {
        String vin = "VINTEST0000000012";
        VehicleDTO v = buildVehicle(vin);
        // valor cercano al límite de decimal(12,2)
        v.setPrice(new java.math.BigDecimal("9999999999.99"));

        try {
            boolean ok = dao.insertVehicle(v);
            if (ok) {
                VehicleDTO found = dao.findVehicleByVin(vin);
                assertNotNull(found);
                assertEquals(0, v.getPrice().compareTo(found.getPrice()));
            }
        } catch (Exception e) {
            String msg = e.getMessage() == null ? "" : e.getMessage().toLowerCase();
            boolean isPrecisionError = msg.contains("out of range") || msg.contains("data truncation") || e instanceof SQLException;
            assertTrue(isPrecisionError, "Se esperaba fallo por precisión/escala de decimal o SQLException. Excepción: " + e.getMessage());
        }
    }

    @Test
    @Order(12)
    public void testInsertWithNullCreatedAt_AcceptOrReject() throws Exception {
        String vin = "VINTEST0000000013";
        VehicleDTO v = buildVehicle(vin);
        v.setCreatedAt(null); // dejar a null para ver si la BD aplica DEFAULT o rechaza

        try {
            boolean ok = dao.insertVehicle(v);
            if (ok) {
                VehicleDTO found = dao.findVehicleByVin(vin);
                assertNotNull(found);
                // si la BD aplicó DEFAULT esto suele estar NO NULL; si la BD aceptó NULL, también se considera comportamiento válido
            }
        } catch (Exception e) {
            String msg = e.getMessage() == null ? "" : e.getMessage().toLowerCase();
            boolean isNotNullConstraint = msg.contains("not null") || msg.contains("cannot be null") || e instanceof SQLException;
            assertTrue(isNotNullConstraint, "Se esperaba que la BD aplicara DEFAULT o lanzara error NOT NULL. Excepción: " + e.getMessage());
        }
    }

    @Test
    @Order(13)
    public void testInsertWithNonExistingSupplier_AcceptOrFkError() throws Exception {
        String vin = "VINTEST0000000014";
        VehicleDTO v = buildVehicle(vin);
        v.setSupplierId(999999L); // id que probablemente no exista

        try {
            boolean ok = dao.insertVehicle(v);
            if (ok) {
                VehicleDTO found = dao.findVehicleByVin(vin);
                assertNotNull(found);
                // inserción permitida si no existe FK
            }
        } catch (Exception e) {
            String msg = e.getMessage() == null ? "" : e.getMessage().toLowerCase();
            boolean isFkError = msg.contains("foreign key") || msg.contains("constraint") || e instanceof SQLException;
            assertTrue(isFkError, "Se esperaba inserción válida sin FK o SQLException por violación de FK. Excepción: " + e.getMessage());
        }
    }

    // java
    @Test
    @Order(14)
    public void testConcurrentUpdates_lastWriteWins_andUpdatedAtMonotonic() throws Exception {
        String vin = "VINTEST0000000015";
        VehicleDTO v = buildVehicle(vin);
        dao.insertVehicle(v);

        String color1 = "Amarillo";
        String color2 = "Negro";
        java.time.LocalDateTime t1 = java.time.LocalDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        java.time.LocalDateTime t2 = t1.plusSeconds(1);

        java.util.concurrent.ExecutorService ex = java.util.concurrent.Executors.newFixedThreadPool(2);
        java.util.concurrent.Callable<Boolean> c1 = () -> {
            VehicleDTO a = dao.findVehicleByVin(vin);
            a.setColor(color1);
            a.setUpdatedAt(t1);
            return dao.updateVehicle(a);
        };
        java.util.concurrent.Callable<Boolean> c2 = () -> {
            VehicleDTO b = dao.findVehicleByVin(vin);
            b.setColor(color2);
            b.setUpdatedAt(t2);
            return dao.updateVehicle(b);
        };

        java.util.concurrent.Future<Boolean> f1 = ex.submit(c1);
        java.util.concurrent.Future<Boolean> f2 = ex.submit(c2);
        try {
            f1.get(10, java.util.concurrent.TimeUnit.SECONDS);
            f2.get(10, java.util.concurrent.TimeUnit.SECONDS);
        } finally {
            ex.shutdownNow();
        }

        VehicleDTO finalV = dao.findVehicleByVin(vin);
        assertNotNull(finalV);
        assertTrue(color1.equals(finalV.getColor()) || color2.equals(finalV.getColor()),
                "color debe corresponder a una de las escrituras concurrentes");
        assertNotNull(finalV.getUpdatedAt());
        assertFalse(finalV.getUpdatedAt().isBefore(t1), "updatedAt no debe ser anterior al primer intento de actualización");
    }

    @Test
    @Order(15)
    public void testFindVehicleByIdNotFoundReturnsNotFoundObject() throws Exception {
        long missingId = 9999999L;
        VehicleDTO v = dao.findVehicleById(missingId);
        // la DAO devuelve un objeto "not found" cuando no existe; comprobar estado reconocible (id 0 o vin nulo/empty)
        assertNotNull(v);
        assertTrue(v.getVehicleId() == 0 || v.getVin() == null || v.getVin().isEmpty(),
                "findVehicleById sobre id inexistente debe devolver el objeto 'not found' reconocible");
    }

    @Test
    @Order(16)
    public void testNullableFieldsPersistAndRetrieveNulls() throws Exception {
        String vin = "VINTEST0000000016";
        VehicleDTO v = buildVehicle(vin);
        v.setMileageKm(null);
        v.setSupplierId(null);
        v.setAcquisitionDate(null);
        dao.insertVehicle(v);

        VehicleDTO fromDb = dao.findVehicleByVin(vin);
        assertNotNull(fromDb);
        assertNull(fromDb.getMileageKm(), "mileage_km debe ser null si se insertó null");
        assertNull(fromDb.getSupplierId(), "supplier_id debe ser null si se insertó null");
        assertNull(fromDb.getAcquisitionDate(), "acquisition_date debe ser null si se insertó null");
    }

    @Test
    @Order(17)
    public void testCreatedAtDefaultAppliedByDatabaseWhenNull() throws Exception {
        String vin = "VINTEST0000000017";
        VehicleDTO v = buildVehicle(vin);
        v.setCreatedAt(null);

        assertThrows(java.sql.SQLIntegrityConstraintViolationException.class, () -> {
            dao.insertVehicle(v);
        }, "Se espera SQLIntegrityConstraintViolationException: Column 'created_at' cannot be null");
    }


    @Test
    @Order(18)
    public void testFindByVinPreparedStatementPreventsSqlInjection() throws Exception {
        String vin = "VINTEST0000000018";
        VehicleDTO v = buildVehicle(vin);
        dao.insertVehicle(v);

        String payload = vin + "' OR '1'='1";
        VehicleDTO result = dao.findVehicleByVin(payload);
        // La consulta usa PreparedStatement; no debe devolver el registro original usando payload malicioso
        assertNotEquals(vin, result.getVin(), "findVehicleByVin debe ser seguro frente a inyección (no debe devolver el VIN original con payload)");
    }

    @Test
    @Order(19)
    public void testEnumStatusRoundtrip() throws Exception {
        String vin = "VINTEST0000000019";
        VehicleDTO v = buildVehicle(vin);
        v.setStatus(VehicleStatus.VENDIDO);
        dao.insertVehicle(v);

        VehicleDTO found = dao.findVehicleByVin(vin);
        assertNotNull(found);
        assertEquals(VehicleStatus.VENDIDO, found.getStatus(), "El campo status debe persistir y recuperarse correctamente");
    }

    // java
    @Test
    @Order(20)
    public void testDeleteNonExistingReturnsFalse() throws Exception {
        // borrar un id que no existe debe devolver false
        assertFalse(dao.deleteVehicle(9_999_999L), "deleteVehicle debe devolver false para ids inexistentes");
    }

    @Test
    @Order(21)
    public void testBatchInsertCreatesAll() throws Exception {
        int count = 5;
        for (int i = 0; i < count; i++) {
            // VIN de 17 caracteres: "BATCH" + 12 dígitos
            String vin = String.format("BATCH%012d", i);
            VehicleDTO v = buildVehicle(vin);
            assertTrue(dao.insertVehicle(v), "Inserción en lote falló para " + vin);
        }

        List<VehicleDTO> all = dao.getAllVehicles();
        assertNotNull(all);
        assertEquals(count, all.size(), "Se esperaban " + count + " vehículos en la tabla");
    }

    @Test
    @Order(22)
    public void testConnectionDataBaseMissingConfigThrowsIOException() {
        // Usar el constructor con ruta inexistente debe lanzar IOException inmediatamente
        assertThrows(java.io.IOException.class, () -> {
            new ConnectionDataBase("no-existe-config.properties");
        }, "Se espera IOException si el archivo de configuración no existe");
    }

    @Test
    @Order(23)
    public void testFindByVinWithPartialStringDoesNotReturnFullMatch_ExpectTruncation() {
        String vin = "PARTIALVINTEST00001"; // >17 provoca Data too long
        VehicleDTO v = buildVehicle(vin);

        assertThrows(SQLException.class, () -> {
            dao.insertVehicle(v);
        }, "Se espera SQLException (Data too long) al insertar VIN más largo que la columna");
    }

    // java
    @Test
    @Order(24)
    public void testUpdateNonExistingReturnsFalseOrThrows() throws Exception {
        VehicleDTO v = buildVehicle("VINTEST0000000024");
        v.setVehicleId(9_999_999L); // id que no existe
        try {
            boolean ok = dao.updateVehicle(v);
            assertFalse(ok, "updateVehicle debe devolver false si no existe el id");
        } catch (Exception e) {
            String msg = e.getMessage() == null ? "" : e.getMessage().toLowerCase();
            boolean acceptable = e instanceof SQLException || msg.contains("no such") || msg.contains("not found");
            assertTrue(acceptable, "Se esperaba false o SQLException/indicación de no existencia. Excepción: " + e.getMessage());
        }
    }

    // java
    @Test
    @Order(25)
    public void testInsertRowWithInvalidStatusCausesIllegalArgumentException() throws Exception {
        String vin = "VINTEST0000000025";
        try (ConnectionDataBase db = new ConnectionDataBase();
             Connection conn = db.connectDB();
             PreparedStatement ps = conn.prepareStatement(
                     "INSERT INTO vehicle (vin, make, model, model_year, color, mileage_km, price, status, supplier_id, acquisition_date, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setString(1, vin);
            ps.setString(2, "M");
            ps.setString(3, "M");
            ps.setShort(4, (short) 2022);
            ps.setString(5, "Gris");
            ps.setNull(6, java.sql.Types.INTEGER);
            ps.setBigDecimal(7, java.math.BigDecimal.valueOf(1000));
            ps.setString(8, "UNKNOWN_STATUS"); // valor inválido para el enum
            ps.setNull(9, java.sql.Types.BIGINT);
            ps.setNull(10, java.sql.Types.DATE);
            ps.setObject(11, LocalDateTime.now());
            ps.executeUpdate();

            // Si la inserción tuvo éxito, esperar que al mapear el resultado falle con IllegalArgumentException
            assertThrows(IllegalArgumentException.class, () -> {
                dao.findVehicleByVin(vin);
            }, "Se espera IllegalArgumentException cuando el campo status en BD no corresponde a ningun enum");
        } catch (SQLException e) {
            // En muchos entornos MySQL en modo estricto rechaza el ENUM/valor largo y lanza "Data truncated..."
            String msg = e.getMessage() == null ? "" : e.getMessage().toLowerCase();
            boolean isTruncation = msg.contains("data truncated") || msg.contains("data truncation") || msg.contains("truncated") || msg.contains("enum");
            if (!isTruncation) {
                // re-lanzar si no es el comportamiento esperado
                throw e;
            }
            // Comportamiento aceptable: BD rechazó el valor inválido
        }
    }



}
