package com.bervan.investtrack.service;

import com.bervan.common.BervanBaseRepositoryImpl;
import com.bervan.common.search.SearchService;
import com.bervan.common.user.User;
import com.bervan.common.user.UserToUserRelation;
import com.bervan.investtrack.api.SnapshotCreateRequest;
import com.bervan.investtrack.api.WalletRestController;
import com.bervan.investtrack.model.Wallet;
import com.bervan.investtrack.model.WalletSnapshot;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy;
import org.junit.jupiter.api.*;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class WalletDeletionTest {
    private static SessionFactory factory;
    private EntityManager db;
    private WalletService wallets;
    private WalletSnapshotService snapshots;
    private WalletRestController controller;
    private final User owner = new User();

    @BeforeAll
    static void schema() {
        var config = new Configuration()
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:wallet_deletion;MODE=MariaDB;NON_KEYWORDS=USER")
                .setPhysicalNamingStrategy(new CamelCaseToUnderscoresNamingStrategy())
                .setProperty("hibernate.hbm2ddl.auto", "create-drop")
                .setProperty("hibernate.hbm2ddl.halt_on_error", "true");
        List.of(User.class, UserToUserRelation.class, Wallet.class, WalletSnapshot.class)
                .forEach(config::addAnnotatedClass);
        factory = config.buildSessionFactory();
    }

    @AfterAll
    static void closeFactory() {
        if (factory != null) factory.close();
    }

    @BeforeEach
    void setup() {
        db = factory.createEntityManager();
        var repos = new JpaRepositoryFactory(db);
        repos.setRepositoryBaseClass(BervanBaseRepositoryImpl.class);
        var search = new SearchService();
        ReflectionTestUtils.setField(search, "entityManager", db);
        var repository = repos.getRepository(WalletRepository.class);
        snapshots = new WalletSnapshotService(repos.getRepository(WalletSnapshotRepository.class), search, repository);
        wallets = new WalletService(repository, search, snapshots);
        controller = new WalletRestController(wallets, snapshots, null, null, null, null) {};
        owner.setId(UUID.randomUUID());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(owner, null));
        db.getTransaction().begin();
        db.persist(owner);
    }

    @AfterEach
    void close() {
        SecurityContextHolder.clearContext();
        if (db.getTransaction().isActive()) db.getTransaction().rollback();
        db.close();
    }

    @Test
    void inheritedDeleteMarksAllSnapshotsIncludingOneOutsideTheLoadedCollection() {
        var wallet = wallet(owner);
        var first = snapshot(wallet, 1);
        var other = wallet(owner);
        snapshot(other, 1);
        restart();
        Wallet loaded = db.find(Wallet.class, wallet.getId());
        assertEquals(1, loaded.getSnapshots().size());
        var request = new SnapshotCreateRequest();
        request.setPortfolioValue(BigDecimal.TEN);
        request.setSnapshotDate(LocalDate.of(2027, 2, 1));
        assertTrue(controller.createSnapshot(loaded.getId(), request).getStatusCode().is2xxSuccessful());
        db.flush();
        assertEquals(1, loaded.getSnapshots().size());

        assertEquals(204, controller.delete(wallet.getId()).getStatusCode().value());
        restart();
        assertNull(db.find(Wallet.class, wallet.getId()));
        assertEquals(1L, ((Number) db.createNativeQuery("select count(*) from wallet where id = ?1 and deleted = true")
                .setParameter(1, wallet.getId()).getSingleResult()).longValue());
        assertTrue(snapshots.findByWalletId(wallet.getId()).isEmpty());
        assertEquals(2, rows(wallet, true));
        assertEquals(0, rows(wallet, false));
        assertEquals(1, rows(other, false));
        assertEquals(404, controller.delete(wallet.getId()).getStatusCode().value());
        assertThrows(ResponseStatusException.class, () -> snapshots.save(first));
    }

    @Test
    void rollbackRetainsBothWalletAndSnapshotsAndForeignWalletIsProtected() {
        var wallet = wallet(owner);
        snapshot(wallet, 1);
        var stranger = new User();
        stranger.setId(UUID.randomUUID());
        db.persist(stranger);
        var foreign = wallet(stranger);
        snapshot(foreign, 1);
        restart();
        wallets.deleteById(wallet.getId());
        db.flush();
        assertEquals(1, rows(wallet, true));
        db.getTransaction().rollback();
        db.clear();
        db.getTransaction().begin();
        assertNotNull(db.find(Wallet.class, wallet.getId()));
        assertEquals(1, rows(wallet, false));
        assertEquals(404, controller.delete(foreign.getId()).getStatusCode().value());
        assertThrows(ResponseStatusException.class, () -> wallets.deleteById(foreign.getId()));
        assertEquals(1, rows(foreign, false));
    }

    private Wallet wallet(User user) {
        Wallet wallet = new Wallet("Example", "", "PLN");
        wallet.setId(UUID.randomUUID());
        wallet.addOwner(user);
        db.persist(wallet);
        return wallet;
    }

    private WalletSnapshot snapshot(Wallet wallet, int month) {
        var snapshot = new WalletSnapshot();
        snapshot.setId(UUID.randomUUID());
        snapshot.setWallet(wallet);
        snapshot.setSnapshotDate(LocalDate.of(2027, month, 1));
        snapshot.setPortfolioValue(BigDecimal.TEN);
        snapshot.setMonthlyEarnings(BigDecimal.ZERO);
        snapshot.setMonthlyDeposit(BigDecimal.ZERO);
        snapshot.setMonthlyWithdrawal(BigDecimal.ZERO);
        wallet.getOwners().forEach(snapshot::addOwner);
        db.persist(snapshot);
        return snapshot;
    }

    private void restart() {
        db.getTransaction().commit();
        db.clear();
        db.getTransaction().begin();
    }

    // Bypass the Hibernate deleted filter to distinguish retained rows from physical removal.
    private long rows(Wallet wallet, boolean deleted) {
        return ((Number) db.createNativeQuery("select count(*) from wallet_snapshot where wallet_id = ?1 and deleted = ?2")
                .setParameter(1, wallet.getId()).setParameter(2, deleted).getSingleResult()).longValue();
    }
}
