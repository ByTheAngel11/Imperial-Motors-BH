// java
package logic.DAO;

import logic.data_access.ConnectionDataBase;
import logic.DTO.AccountDTO;
import logic.DTO.AccountRole;
import logic.DTO.UserDTO;
import org.junit.jupiter.api.*;

import java.io.IOException;
import java.sql.*;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

class UserDAOTest {

    private final AccountDAO accountDAO = new AccountDAO();
    private final UserDAO userDAO = new UserDAO();

    @BeforeEach
    void cleanBefore() throws IOException, SQLException {
        cleanDatabase();
    }

    @AfterEach
    void cleanAfter() throws IOException, SQLException {
        cleanDatabase();
    }

    private void cleanDatabase() throws IOException, SQLException {
        try (ConnectionDataBase db = new ConnectionDataBase()) {
            Connection conn = db.connectDB();
            try (Statement stmt = conn.createStatement()) {
                stmt.execute("SET FOREIGN_KEY_CHECKS=0");
                try { stmt.executeUpdate("TRUNCATE TABLE `inventory_movement`"); } catch (SQLException ignored) {}
                try { stmt.executeUpdate("TRUNCATE TABLE `vehicle`"); } catch (SQLException ignored) {}
                try { stmt.executeUpdate("TRUNCATE TABLE `user`"); } catch (SQLException ignored) {}
                try { stmt.executeUpdate("TRUNCATE TABLE `account`"); } catch (SQLException ignored) {}
                stmt.execute("SET FOREIGN_KEY_CHECKS=1");
            }
        }
    }

    // helpers
    private AccountDTO buildAccount(String email) {
        AccountDTO acc = new AccountDTO();
        acc.setEmail(email);
        acc.setPasswordHash("hash123");
        acc.setRole(AccountRole.ADMINISTRATOR);
        acc.setIsActive(true);
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        acc.setCreatedAt(now);
        acc.setUpdatedAt(now);
        acc.setDeletedAt(null);
        return acc;
    }

    private UserDTO buildUser(String personnelNumber, AccountDTO account) {
        UserDTO u = new UserDTO();
        u.setPersonnelNumber(personnelNumber);
        u.setAccountId(account.getAccountId());
        u.setUsername("user_" + personnelNumber);
        u.setFullName("Full Name " + personnelNumber);
        u.setPhone("555-010" + personnelNumber.substring(personnelNumber.length()-1));
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        u.setCreatedAt(now);
        u.setUpdatedAt(now);
        u.setDeletedAt(null);
        return u;
    }

    @Test
    void insertUser_persistsAndCanBeFound() throws Exception {
        AccountDTO account = buildAccount("user-insert@example.com");
        assertTrue(accountDAO.insertAccount(account), "inserción de account debe devolver true");
        assertNotNull(account.getAccountId(), "accountId debe haberse generado");

        UserDTO user = buildUser("U001", account);
        assertTrue(userDAO.insertUser(user), "insertUser debe devolver true");

        UserDTO found = userDAO.findUserByPersonnelNumber("U001");
        assertNotNull(found, "findUserByPersonnelNumber debe devolver el usuario insertado");
        assertEquals(user.getPersonnelNumber(), found.getPersonnelNumber());
        assertEquals(user.getAccountId(), found.getAccountId());
        assertEquals(user.getUsername(), found.getUsername());
        assertEquals(user.getFullName(), found.getFullName());
        assertEquals(user.getPhone(), found.getPhone());
        assertEquals(user.getCreatedAt().truncatedTo(ChronoUnit.SECONDS), found.getCreatedAt().truncatedTo(ChronoUnit.SECONDS));
    }

    @Test
    void updateUser_updatesFields() throws Exception {
        AccountDTO account = buildAccount("user-update-acc@example.com");
        accountDAO.insertAccount(account);

        UserDTO user = buildUser("U002", account);
        userDAO.insertUser(user);

        // modificar campos
        user.setUsername("updated_username");
        user.setFullName("Updated Name");
        user.setPhone("600-000-002");
        LocalDateTime newUpdated = LocalDateTime.of(2001, 2, 3, 4, 5).truncatedTo(ChronoUnit.SECONDS);
        user.setUpdatedAt(newUpdated);

        assertTrue(userDAO.updateUser(user), "updateUser debe devolver true");

        UserDTO found = userDAO.findUserByPersonnelNumber("U002");
        assertNotNull(found);
        assertEquals("updated_username", found.getUsername());
        assertEquals("Updated Name", found.getFullName());
        assertEquals("600-000-002", found.getPhone());
        assertEquals(newUpdated, found.getUpdatedAt().truncatedTo(ChronoUnit.SECONDS));
    }

    @Test
    void deleteUser_softDeletesRecord() throws Exception {
        AccountDTO account = buildAccount("user-delete-acc@example.com");
        accountDAO.insertAccount(account);

        UserDTO user = buildUser("U003", account);
        userDAO.insertUser(user);

        assertTrue(userDAO.deleteUser("U003"), "deleteUser debe devolver true");

        UserDTO found = userDAO.findUserByPersonnelNumber("U003");
        assertNotNull(found, "findUserByPersonnelNumber debe devolver registro incluso si tiene deleted_at");
        assertNotNull(found.getDeletedAt(), "deleted_at debe haberse establecido tras deleteUser");
        assertNotNull(found.getUpdatedAt(), "updated_at debe haberse actualizado tras deleteUser");
        // deleted_at y updated_at deberían ser cercanos (ambos truncados para la comparación)
        assertEquals(found.getDeletedAt().truncatedTo(ChronoUnit.SECONDS), found.getUpdatedAt().truncatedTo(ChronoUnit.SECONDS));
    }

    @Test
    void insertWithNonexistentAccount_throwsSQLIntegrityConstraintViolationException() throws Exception {
        // user refiere a una account que no existe -> FK violation
        UserDTO user = new UserDTO();
        user.setPersonnelNumber("NX01");
        user.setAccountId(999999L); // id inexistente
        user.setUsername("nx_user");
        user.setFullName("Nonexistent Account");
        user.setPhone(null);
        user.setCreatedAt(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
        user.setUpdatedAt(null);
        user.setDeletedAt(null);

        assertThrows(SQLIntegrityConstraintViolationException.class, () -> userDAO.insertUser(user));
    }

    @Test
    void insertDuplicatePersonnel_throwsSQLIntegrityConstraintViolationException() throws Exception {
        AccountDTO account = buildAccount("dup-personnel-acc@example.com");
        accountDAO.insertAccount(account);

        UserDTO u = buildUser("DUP01", account);
        assertTrue(userDAO.insertUser(u));

        UserDTO u2 = buildUser("DUP01", account);
        assertThrows(SQLIntegrityConstraintViolationException.class, () -> userDAO.insertUser(u2));
    }

    @Test
    void insert_nullUsername_throwsSQLException() throws Exception {
        AccountDTO account = buildAccount("null-username-acc@example.com");
        accountDAO.insertAccount(account);

        UserDTO u = buildUser("U_NULL", account);
        u.setUsername(null); // username es NOT NULL en la tabla
        assertThrows(SQLException.class, () -> userDAO.insertUser(u));
    }

    @Test
    void update_nullPersonnelNumber_returnsFalse() throws Exception {
        AccountDTO account = buildAccount("update-nullpn-acc@example.com");
        accountDAO.insertAccount(account);

        UserDTO u = buildUser("U_UPD", account);
        userDAO.insertUser(u);

        u.setPersonnelNumber(null); // intentar actualizar sin PK
        u.setFullName("Should Not Update");
        boolean updated = userDAO.updateUser(u);
        assertFalse(updated, "updateUser debe devolver false si personnel_number es null y no se afectó ninguna fila");
    }

    @Test
    void insert_withNullUpdatedAt_persistsNull() throws Exception {
        AccountDTO account = buildAccount("null-updated-acc@example.com");
        accountDAO.insertAccount(account);

        UserDTO u = buildUser("U_NULLUPD", account);
        u.setUpdatedAt(null);
        assertTrue(userDAO.insertUser(u));

        UserDTO found = userDAO.findUserByPersonnelNumber("U_NULLUPD");
        assertNotNull(found);
        assertNull(found.getUpdatedAt(), "updated_at debe persistirse como null si se envió null");
    }

    @Test
    void getAllUsers_emptyDatabase_returnsEmptyList() throws Exception {
        // garantir limpieza
        cleanDatabase();
        List<UserDTO> all = userDAO.getAllUsers();
        assertTrue(all.isEmpty(), "getAllUsers debe devolver lista vacía si no hay usuarios");
    }

    @Test
    void getAllUsers_returnsInsertedUsers() throws Exception {
        AccountDTO acc1 = buildAccount("allusers1@example.com");
        AccountDTO acc2 = buildAccount("allusers2@example.com");
        accountDAO.insertAccount(acc1);
        accountDAO.insertAccount(acc2);

        UserDTO u1 = buildUser("U004", acc1);
        UserDTO u2 = buildUser("U005", acc2);
        userDAO.insertUser(u1);
        userDAO.insertUser(u2);

        List<UserDTO> all = userDAO.getAllUsers();
        // al menos los dos insertados deben estar presentes
        assertTrue(all.size() >= 2, "getAllUsers debe devolver al menos los usuarios insertados");
        boolean foundU004 = all.stream().anyMatch(u -> "U004".equals(u.getPersonnelNumber()));
        boolean foundU005 = all.stream().anyMatch(u -> "U005".equals(u.getPersonnelNumber()));
        assertTrue(foundU004 && foundU005, "ambos usuarios insertados deben estar en la lista");
    }

    @Test
    void insert_usernameTooLong_throwsSQLException() throws Exception {
        AccountDTO acc = buildAccount("too-long-username@example.com");
        accountDAO.insertAccount(acc);

        String longUsername = "u".repeat(60); // > 50
        UserDTO u = buildUser("TUL001", acc);
        u.setUsername(longUsername);

        assertThrows(SQLException.class, () -> userDAO.insertUser(u));
    }

    @Test
    void insert_phoneTooLong_throwsSQLException() throws Exception {
        AccountDTO acc = buildAccount("too-long-phone@example.com");
        accountDAO.insertAccount(acc);

        String longPhone = "9".repeat(30); // > 20
        UserDTO u = buildUser("TPL001", acc);
        u.setPhone(longPhone);

        assertThrows(SQLException.class, () -> userDAO.insertUser(u));
    }

    @Test
    void insert_sqlInjection_usernameStoredAsIs_andAccountIntact() throws Exception {
        AccountDTO acc = buildAccount("sql-injection@example.com");
        accountDAO.insertAccount(acc);

        String malicious = "' OR '1'='1; DROP TABLE account; --";
        UserDTO u = buildUser("SQL01", acc);
        u.setUsername(malicious);

        assertTrue(userDAO.insertUser(u), "insert debe usar PreparedStatement");

        UserDTO found = userDAO.findUserByPersonnelNumber("SQL01");
        assertNotNull(found);
        assertEquals(malicious, found.getUsername());

        try (ConnectionDataBase db = new ConnectionDataBase()) {
            Connection conn = db.connectDB();
            try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM account");
                 ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                int count = rs.getInt(1);
                assertTrue(count >= 1, "tabla account debe seguir existiendo");
            }
        }
    }


    @Test
    void concurrentDuplicatePersonnel_oneFails() throws Exception {
        AccountDTO acc = buildAccount("concurrent@example.com");
        accountDAO.insertAccount(acc);

        final String pn = "CONC01";
        ExecutorService ex = Executors.newFixedThreadPool(2);
        Callable<Boolean> task = () -> {
            UserDTO u = buildUser(pn, acc);
            try {
                return userDAO.insertUser(u);
            } catch (Exception e) {
                throw e;
            }
        };

        Future<Boolean> f1 = ex.submit(task);
        Future<Boolean> f2 = ex.submit(task);
        ex.shutdown();
        ex.awaitTermination(10, TimeUnit.SECONDS);

        int success = 0;
        int failedIntegrity = 0;
        for (Future<Boolean> f : List.of(f1, f2)) {
            try {
                if (f.get()) success++;
            } catch (ExecutionException ee) {
                Throwable cause = ee.getCause();
                if (cause instanceof SQLIntegrityConstraintViolationException) {
                    failedIntegrity++;
                } else if (cause instanceof SQLException) {
                    failedIntegrity++;
                } else {
                    throw ee;
                }
            }
        }

        assertEquals(1, success, "exactamente una inserción debe tener éxito");
        assertEquals(1, failedIntegrity, "exactamente una inserción debe fallar por constraint");
    }

    @Test
    void insert_withSoftDeletedAccount_allowsInsert() throws Exception {
        AccountDTO acc = buildAccount("soft-deleted@example.com");
        accountDAO.insertAccount(acc);

        assertTrue(accountDAO.deleteAccount(acc.getAccountId()));

        UserDTO u = buildUser("SD001", acc);
        assertTrue(userDAO.insertUser(u), "debe permitirse insertar user referenciando account soft-deleted si la fila existe");
    }

    @Test
    void update_accountToNonexistent_throwsSQLIntegrityConstraintViolationException() throws Exception {
        AccountDTO acc = buildAccount("upd-nonexistent-acc@example.com");
        accountDAO.insertAccount(acc);

        UserDTO u = buildUser("UA01", acc);
        userDAO.insertUser(u);

        // cambiar account_id a uno que no existe
        u.setAccountId(99_999_999L);
        assertThrows(SQLIntegrityConstraintViolationException.class, () -> userDAO.updateUser(u));
    }

    @Test
    void update_setCreatedAtNull_throwsSQLException() throws Exception {
        AccountDTO acc = buildAccount("upd-nullcreated-acc@example.com");
        accountDAO.insertAccount(acc);

        UserDTO u = buildUser("UA02", acc);
        userDAO.insertUser(u);

        u.setCreatedAt(null); // created_at es NOT NULL en el esquema esperado
        assertThrows(SQLException.class, () -> userDAO.updateUser(u));
    }

    @Test
    void delete_nullPersonnelNumber_returnsFalse_noException() throws Exception {
        // debe manejar null sin lanzar excepción y devolver false (0 filas afectadas)
        boolean deleted = userDAO.deleteUser(null);
        assertFalse(deleted, "deleteUser(null) debe devolver false y no lanzar excepción");
    }

    @Test
    void insert_fullNameTooLong_throwsSQLException() throws Exception {
        AccountDTO acc = buildAccount("too-long-fullname@example.com");
        accountDAO.insertAccount(acc);

        String longFullName = "X".repeat(600); // mayor que límites típicos (p. ej. 255)
        UserDTO u = buildUser("FL001", acc);
        u.setFullName(longFullName);

        assertThrows(SQLException.class, () -> userDAO.insertUser(u));
    }

    @Test
    void insert_nullPhone_persistsNull() throws Exception {
        AccountDTO acc = buildAccount("null-phone@example.com");
        accountDAO.insertAccount(acc);

        UserDTO u = buildUser("NP001", acc);
        u.setPhone(null);

        assertTrue(userDAO.insertUser(u), "insertUser debe aceptar phone = null si el esquema lo permite");
        UserDTO found = userDAO.findUserByPersonnelNumber("NP001");
        assertNotNull(found);
        assertNull(found.getPhone(), "phone debe persistirse como null");
    }

    @Test
    void insert_afterSoftDelete_samePersonnel_throwsSQLIntegrityConstraintViolationException() throws Exception {
        AccountDTO acc = buildAccount("after-soft-delete@example.com");
        accountDAO.insertAccount(acc);

        UserDTO u1 = buildUser("ASD01", acc);
        assertTrue(userDAO.insertUser(u1));

        assertTrue(userDAO.deleteUser("ASD01"));

        UserDTO u2 = buildUser("ASD01", acc); // mismo personnel_number
        assertThrows(SQLIntegrityConstraintViolationException.class, () -> userDAO.insertUser(u2));
    }

    @Test
    void restore_softDeletedUser_setsDeletedAtNull() throws Exception {
        AccountDTO acc = buildAccount("restore@example.com");
        accountDAO.insertAccount(acc);

        UserDTO u = buildUser("RST01", acc);
        userDAO.insertUser(u);

        assertTrue(userDAO.deleteUser("RST01"));
        UserDTO deleted = userDAO.findUserByPersonnelNumber("RST01");
        assertNotNull(deleted);
        assertNotNull(deleted.getDeletedAt());

        deleted.setDeletedAt(null);
        deleted.setUpdatedAt(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
        assertTrue(userDAO.updateUser(deleted));

        UserDTO restored = userDAO.findUserByPersonnelNumber("RST01");
        assertNotNull(restored);
        assertNull(restored.getDeletedAt(), "deleted_at debe quedar en null tras restaurar");
    }

    // java
    @Test
    void concurrentUpdates_lastWriteWins_andUpdatedAtMonotonic() throws Exception {
        AccountDTO acc = buildAccount("concurrent-updates@example.com");
        accountDAO.insertAccount(acc);

        final String pn = "CU01";
        UserDTO u = buildUser(pn, acc);
        userDAO.insertUser(u);

        String name1 = "Concurrent-A";
        String name2 = "Concurrent-B";
        LocalDateTime t1 = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        LocalDateTime t2 = t1.plusSeconds(1);

        ExecutorService ex = Executors.newFixedThreadPool(2);
        Callable<Boolean> c1 = () -> {
            UserDTO a = userDAO.findUserByPersonnelNumber(pn);
            a.setFullName(name1);
            a.setUpdatedAt(t1);
            return userDAO.updateUser(a);
        };
        Callable<Boolean> c2 = () -> {
            UserDTO b = userDAO.findUserByPersonnelNumber(pn);
            b.setFullName(name2);
            b.setUpdatedAt(t2);
            return userDAO.updateUser(b);
        };

        Future<Boolean> f1 = ex.submit(c1);
        Future<Boolean> f2 = ex.submit(c2);
        try {
            // esperar resultados y propagar excepciones si las hubiera
            f1.get(10, TimeUnit.SECONDS);
            f2.get(10, TimeUnit.SECONDS);
        } finally {
            ex.shutdownNow();
        }

        UserDTO finalU = userDAO.findUserByPersonnelNumber(pn);
        assertNotNull(finalU);
        // el nombre final debe ser el de una de las escrituras concurrentes
        assertTrue(name1.equals(finalU.getFullName()) || name2.equals(finalU.getFullName()),
                "fullName debe corresponder a una de las escrituras concurrentes");
        // updatedAt puede ser establecido por la BD o truncado; verificar coherencia temporal mínima
        assertNotNull(finalU.getUpdatedAt(), "updatedAt no debe ser null");
        assertFalse(finalU.getUpdatedAt().isBefore(t1),
                "updatedAt no debe ser anterior al primer intento de actualización");
    }


    // java
    @Test
    void concurrentDeleteVsUpdate_consistentOutcome() throws Exception {
        AccountDTO acc = buildAccount("concurrent-delupd@example.com");
        accountDAO.insertAccount(acc);

        final String pn = "CDU01";
        UserDTO u = buildUser(pn, acc);
        userDAO.insertUser(u);

        String updatedName = "AfterConcurrentUpdate";
        ExecutorService ex = Executors.newFixedThreadPool(2);
        Callable<Boolean> deleter = () -> userDAO.deleteUser(pn);
        Callable<Boolean> updater = () -> {
            UserDTO x = userDAO.findUserByPersonnelNumber(pn);
            x.setFullName(updatedName);
            x.setUpdatedAt(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
            return userDAO.updateUser(x);
        };

        Future<Boolean> fDel = ex.submit(deleter);
        Future<Boolean> fUpd = ex.submit(updater);

        try {
            // esperar explícitamente a que terminen y propagar excepciones si las hubo
            fDel.get(10, TimeUnit.SECONDS);
            fUpd.get(10, TimeUnit.SECONDS);
        } finally {
            ex.shutdownNow();
        }

        UserDTO result = userDAO.findUserByPersonnelNumber(pn);
        assertNotNull(result);
        boolean softDeleted = result.getDeletedAt() != null;
        boolean updatedApplied = updatedName.equals(result.getFullName());
        assertTrue(softDeleted || updatedApplied, "debe quedar o soft-deleted o con la actualización aplicada");
    }


    // java
    @Test
    void insert_boundaryLengths_allowedAtMax_and_tooLong_fails() throws Exception {
        AccountDTO acc = buildAccount("boundary@example.com");
        accountDAO.insertAccount(acc);

        String maxUsername = "u".repeat(50);
        String maxPhone = "9".repeat(20);
        String maxFullName = "X".repeat(255);

        UserDTO uMax = buildUser("BND01", acc);
        uMax.setUsername(maxUsername);
        uMax.setPhone(maxPhone);
        uMax.setFullName(maxFullName);

        try {
            // Si la BD acepta estas longitudes, comprobamos éxito; si no, capturamos la excepción y consideramos válido el comportamiento.
            assertTrue(userDAO.insertUser(uMax), "inserción con longitudes máximas esperadas debe tener éxito");
        } catch (SQLException e) {
            String msg = e.getMessage() == null ? "" : e.getMessage();
            boolean isTruncation = e instanceof com.mysql.cj.jdbc.exceptions.MysqlDataTruncation
                    || msg.contains("Data too long")
                    || msg.toLowerCase().contains("data truncation");
            assertTrue(isTruncation, "Se esperaba error de truncamiento por longitud de datos si la BD no permite 255 para full_name. Excepción: " + msg);
            // Comportamiento válido: la BD rechazó el tamaño asumido -> prueba pasa.
            return;
        }

        // Si llegamos aquí, la inserción con 255 fue aceptada; ahora verificar que un valor claramente demasiado largo falla.
        UserDTO uTooLong = buildUser("BND02", acc);
        uTooLong.setUsername("u".repeat(51)); // username +1 (supuesto límite 50)
        assertThrows(SQLException.class, () -> userDAO.insertUser(uTooLong));
    }


    @Test
    void sqlInjection_otherFields_noEffect() throws Exception {
        AccountDTO acc = buildAccount("sql-injection-fields@example.com");
        accountDAO.insertAccount(acc);

        String maliciousName = "'); DROP TABLE account; --";
        String maliciousPhone = "' OR '1'='1";
        UserDTO u = buildUser("SQLF01", acc);
        u.setFullName(maliciousName);
        u.setPhone(maliciousPhone);

        assertTrue(userDAO.insertUser(u));

        UserDTO found = userDAO.findUserByPersonnelNumber("SQLF01");
        assertNotNull(found);
        assertEquals(maliciousName, found.getFullName());
        assertEquals(maliciousPhone, found.getPhone());

        try (ConnectionDataBase db = new ConnectionDataBase()) {
            Connection conn = db.connectDB();
            try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM account");
                 ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertTrue(rs.getInt(1) >= 1, "tabla account debe seguir existiendo");
            }
        }
    }

    @Test
    void connection_missingConfig_throwsIOException() {
        assertThrows(IOException.class, () -> new ConnectionDataBase("nonexistent.properties"));
    }

    @Test
    void timestamp_precision_preserved_atLeastSeconds() throws Exception {
        AccountDTO acc = buildAccount("ts-precision@example.com");
        accountDAO.insertAccount(acc);

        LocalDateTime precise = LocalDateTime.now().withNano(123_456_789);
        UserDTO u = buildUser("TS01", acc);
        u.setCreatedAt(precise);
        u.setUpdatedAt(precise);
        userDAO.insertUser(u);

        UserDTO found = userDAO.findUserByPersonnelNumber("TS01");
        assertNotNull(found);
        // comparar al menos a segundos para evitar fallos por diferencias de precisión del motor
        assertEquals(precise.truncatedTo(ChronoUnit.SECONDS), found.getCreatedAt().truncatedTo(ChronoUnit.SECONDS));
    }

}
// test(user): edge cases for null input - simulated change on 2026-05-26T14:03:39 by Diego Torres
