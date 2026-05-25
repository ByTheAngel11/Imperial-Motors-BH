package logic.DAO;

import logic.data_access.ConnectionDataBase;
import logic.DTO.AccountDTO;
import logic.DTO.AccountRole;
import org.junit.jupiter.api.*;

import java.io.IOException;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AccountDAOTest {

    private AccountDAO dao;

    @BeforeEach
    void setUp() throws IOException, SQLException {
        dao = new AccountDAO();
        try (ConnectionDataBase db = new ConnectionDataBase()) {
            Connection conn = db.connectDB();
            cleanDatabase(conn);
        }
    }

    @AfterEach
    void tearDown() throws IOException, SQLException {
        try (ConnectionDataBase db = new ConnectionDataBase()) {
            Connection conn = db.connectDB();
            cleanDatabase(conn);
        }
    }

    private void cleanDatabase(Connection conn) {
        String[] tables = new String[] { "inventory_movement", "vehicle", "user", "account" };
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("SET FOREIGN_KEY_CHECKS=0");
            for (String t : tables) {
                try {
                    stmt.executeUpdate("TRUNCATE TABLE `" + t + "`");
                } catch (SQLException ignored) {
                }
            }
            stmt.execute("SET FOREIGN_KEY_CHECKS=1");
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void insertAccount() throws Exception {
        AccountDTO account = buildAccount("a1@example.com");
        boolean inserted = dao.insertAccount(account);
        assertTrue(inserted);
        assertNotNull(account.getAccountId());
    }

    @Test
    void updateAccount() throws Exception {
        AccountDTO account = buildAccount("a2@example.com");
        dao.insertAccount(account);

        account.setEmail("updated2@example.com");
        account.setIsActive(false);
        LocalDateTime now = LocalDateTime.now();
        account.setUpdatedAt(now);

        boolean updated = dao.updateAccount(account);
        assertTrue(updated);

        AccountDTO found = dao.findAccountById(account.getAccountId());
        assertNotNull(found);
        assertEquals("updated2@example.com", found.getEmail());
        assertFalse(found.getIsActive());
    }

    @Test
    void deleteAccount_setsDeletedAndDeactivates() throws Exception {
        AccountDTO account = buildAccount("a3@example.com");
        dao.insertAccount(account);

        boolean deleted = dao.deleteAccount(account.getAccountId());
        assertTrue(deleted);

        AccountDTO found = dao.findAccountById(account.getAccountId());
        assertNotNull(found);
        assertFalse(found.getIsActive());
        assertNotNull(found.getDeletedAt());
    }

    @Test
    void findAccountById_returnsInserted() throws Exception {
        AccountDTO account = buildAccount("a4@example.com");
        dao.insertAccount(account);

        AccountDTO found = dao.findAccountById(account.getAccountId());
        assertNotNull(found);
        assertEquals(account.getEmail(), found.getEmail());
    }

    @Test
    void getAllAccounts_returnsAllInserted() throws Exception {
        AccountDTO a1 = buildAccount("list1@example.com");
        AccountDTO a2 = buildAccount("list2@example.com");
        dao.insertAccount(a1);
        dao.insertAccount(a2);

        List<AccountDTO> all = dao.getAllAccounts();
        assertTrue(all.size() >= 2);
        boolean has1 = all.stream().anyMatch(a -> "list1@example.com".equals(a.getEmail()));
        boolean has2 = all.stream().anyMatch(a -> "list2@example.com".equals(a.getEmail()));
        assertTrue(has1 && has2);
    }

    @Test
    void findAccountByEmail_respectsDeletedAt() throws Exception {
        AccountDTO account = buildAccount("emailtest@example.com");
        dao.insertAccount(account);

        AccountDTO found = dao.findAccountByEmail("emailtest@example.com");
        assertNotNull(found);
        assertEquals(account.getEmail(), found.getEmail());

        dao.deleteAccount(account.getAccountId());

        AccountDTO afterDelete = dao.findAccountByEmail("emailtest@example.com");
        assertNull(afterDelete, "findAccountByEmail debe ignorar cuentas con deleted_at no nulo");
    }

    @Test
    void insertDuplicateEmail_throwsSQLException() throws Exception {
        AccountDTO a1 = buildAccount("dup@example.com");
        AccountDTO a2 = buildAccount("dup@example.com");
        dao.insertAccount(a1);

        assertThrows(SQLException.class, () -> dao.insertAccount(a2));
    }


    @Test
    void findAccountByEmail_notFound_returnsNull() throws Exception {
        AccountDTO found = dao.findAccountByEmail("noexiste@example.com");
        assertNull(found);
    }

    @Test
    void findAccountById_notFound_returnsNull() throws Exception {
        AccountDTO found = dao.findAccountById(999999L);
        assertNull(found);
    }

    @Test
    void updateNonExistingAccount_returnsFalse() throws Exception {
        AccountDTO non = buildAccount("nonexist@example.com");
        non.setAccountId(999999L);
        boolean result = dao.updateAccount(non);
        assertFalse(result);
    }

    @Test
    void deleteNonExistingAccount_returnsFalse() throws Exception {
        boolean result = dao.deleteAccount(999999L);
        assertFalse(result);
    }

    @Test
    void getAllAccounts_includesDeletedRecords() throws Exception {
        AccountDTO acc = buildAccount("incldeleted@example.com");
        dao.insertAccount(acc);

        dao.deleteAccount(acc.getAccountId());

        List<AccountDTO> all = dao.getAllAccounts();
        boolean found = all.stream()
                .anyMatch(a -> "incldeleted@example.com".equals(a.getEmail()) && a.getDeletedAt() != null && !a.getIsActive());
        assertTrue(found, "getAllAccounts debe incluir registros marcados como deleted (consulta actual no filtra)");
    }

    @Test
    void insertAccount_nullEmail_throwsSQLException() throws Exception {
        AccountDTO account = buildAccount(null);
        assertThrows(SQLException.class, () -> dao.insertAccount(account));
    }

    @Test
    void getAllAccounts_empty_returnsEmptyList() throws Exception {
        List<AccountDTO> all = dao.getAllAccounts();
        assertTrue(all.isEmpty(), "getAllAccounts debe devolver lista vacía cuando no hay registros");
    }

    @Test
    void roleRoundtrip_preservesRole() throws Exception {
        AccountDTO account = buildAccount("role@example.com");
        account.setRole(AccountRole.EMPLOYEE);
        dao.insertAccount(account);

        AccountDTO found = dao.findAccountById(account.getAccountId());
        assertNotNull(found);
        assertEquals(AccountRole.EMPLOYEE, found.getRole());
    }

    // java
    @Test
    void update_preservesCreatedAt_and_updatesUpdatedAt() throws Exception {
        AccountDTO account = buildAccount("created@example.com");
        // normalizar la precisión a segundos para evitar diferencias por truncado en la BD
        LocalDateTime created = account.getCreatedAt().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        account.setCreatedAt(created);

        dao.insertAccount(account);

        LocalDateTime newUpdated = LocalDateTime.of(2000, 1, 1, 0, 0);
        account.setUpdatedAt(newUpdated);
        account.setEmail("created-upd@example.com");
        boolean updated = dao.updateAccount(account);
        assertTrue(updated);

        AccountDTO found = dao.findAccountById(account.getAccountId());
        assertNotNull(found);
        assertEquals(created, found.getCreatedAt().truncatedTo(java.time.temporal.ChronoUnit.SECONDS),
                "created_at no debe cambiar tras update (comparación truncada a segundos)");
        assertEquals(newUpdated, found.getUpdatedAt(), "updated_at debe reflejar el valor enviado");
    }


    @Test
    void deleteAlreadyDeleted_updatesTimestampAndReturnsTrue() throws Exception {
        AccountDTO account = buildAccount("dblex@example.com");
        dao.insertAccount(account);

        boolean first = dao.deleteAccount(account.getAccountId());
        assertTrue(first);

        AccountDTO afterFirst = dao.findAccountById(account.getAccountId());
        assertNotNull(afterFirst.getDeletedAt());

        Thread.sleep(20);

        boolean second = dao.deleteAccount(account.getAccountId());
        assertTrue(second);

        AccountDTO afterSecond = dao.findAccountById(account.getAccountId());
        assertNotNull(afterSecond.getDeletedAt());
        assertFalse(afterSecond.getDeletedAt().isBefore(afterFirst.getDeletedAt()));
    }

    @Test
    void findAccountByEmail_withSpecialCharacters_returnsInserted() throws Exception {
        String email = "weird+test.o'reilly@example.com";
        AccountDTO account = buildAccount(email);
        dao.insertAccount(account);

        AccountDTO found = dao.findAccountByEmail(email);
        assertNotNull(found);
        assertEquals(email, found.getEmail());
    }

    @Test
    void insertWithDeletedAt_isIgnoredByFindByEmail_butFindByIdReturnsIt() throws Exception {
        AccountDTO acc = buildAccount("deleted-before@example.com");
        acc.setDeletedAt(LocalDateTime.now());
        dao.insertAccount(acc);

        AccountDTO byEmail = dao.findAccountByEmail("deleted-before@example.com");
        assertNull(byEmail, "findAccountByEmail debe ignorar cuentas con deleted_at no nulo");

        AccountDTO byId = dao.findAccountById(acc.getAccountId());
        assertNotNull(byId, "findAccountById debe devolver el registro aunque tenga deleted_at");
        assertNotNull(byId.getDeletedAt());
    }

    @Test
    void insert_nullPasswordHash_throwsSQLException() {
        AccountDTO acc = buildAccount("nopass@example.com");
        acc.setPasswordHash(null);
        assertThrows(SQLException.class, () -> dao.insertAccount(acc));
    }

    @Test
    void insert_isActiveFalse_isPersisted() throws Exception {
        AccountDTO acc = buildAccount("inactive@example.com");
        acc.setIsActive(false);
        dao.insertAccount(acc);

        AccountDTO found = dao.findAccountById(acc.getAccountId());
        assertNotNull(found);
        assertFalse(found.getIsActive(), "is_active debe persistirse como false");
    }

    @Test
    void update_setUpdatedAtNull_persistsNull() throws Exception {
        AccountDTO acc = buildAccount("nullupd@example.com");
        dao.insertAccount(acc);

        acc.setUpdatedAt(null);
        acc.setEmail("nullupd-changed@example.com");
        boolean updated = dao.updateAccount(acc);
        assertTrue(updated);

        AccountDTO found = dao.findAccountById(acc.getAccountId());
        assertNotNull(found);
        assertNull(found.getUpdatedAt(), "updated_at debe ser null tras la actualización si se envió null");
    }

    @Test
    void invalidDataType_throwsSQLException() throws Exception {
        try (ConnectionDataBase db = new ConnectionDataBase()) {
            Connection conn = db.connectDB();
            try (Statement stmt = conn.createStatement()) {
                String sql = "INSERT INTO account (account_id, email, password_hash, role, is_active, created_at, updated_at) " +
                        "VALUES ('notnum', 'badtype@example.com', 'h', 'administrator', 1, NOW(), NOW())";
                assertThrows(SQLException.class, () -> stmt.executeUpdate(sql));
            }
        }
    }


    @Test
    void malformedSql_throwsSQLSyntaxErrorException() throws Exception {
        try (ConnectionDataBase db = new ConnectionDataBase()) {
            Connection conn = db.connectDB();
            try (Statement stmt = conn.createStatement()) {
                // SQL malformado intencionalmente -> debe lanzar SQLSyntaxErrorException
                assertThrows(SQLSyntaxErrorException.class, () -> stmt.execute("INSER INTO account (email) VALUES ('x')"));
            }
        }
    }

    @Test
    void insertDuplicate_throwsSQLIntegrityConstraintViolationException() throws Exception {
        AccountDTO a1 = buildAccount("mysql-dup@example.com");
        AccountDTO a2 = buildAccount("mysql-dup@example.com");
        dao.insertAccount(a1);
        assertThrows(SQLIntegrityConstraintViolationException.class, () -> dao.insertAccount(a2));
    }

    private AccountDTO buildAccount(String email) {
        AccountDTO acc = new AccountDTO();
        acc.setEmail(email);
        acc.setPasswordHash("hash123");
        acc.setRole(AccountRole.ADMINISTRATOR);
        acc.setIsActive(true);
        LocalDateTime now = LocalDateTime.now();
        acc.setCreatedAt(now);
        acc.setUpdatedAt(now);
        acc.setDeletedAt(null);
        return acc;
    }
}
// test(account): add coverage for findByEmail - simulated change on 2026-05-25T14:03:39 by Mariana Gutierrez
