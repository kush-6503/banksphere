
package com.banksphere;

import com.banksphere.dto.ApiDtos.*;
import com.banksphere.entity.*;
import com.banksphere.repository.*;
import com.banksphere.service.BankingService;
import com.banksphere.exception.ApiException;

import jakarta.persistence.EntityManagerFactory;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;

import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
class DatabaseIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void db(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    BankingService service;

    @Autowired
    UserRepository users;

    @Autowired
    AccountRepository accounts;

    @Autowired
    TransferRepository transfers;

    @Autowired
    LedgerRepository ledger;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManagerFactory entityManagerFactory;

    private record Fixture(
            String email,
            Long from,
            Long to
    ) {}

    private Fixture fixture(String prefix) {

        AppUser user = new AppUser();
        user.email = prefix + "-" + UUID.randomUUID() + "@test.invalid";
        user.fullName = "Integration Test";
        user.passwordHash = "unused";
        user = users.saveAndFlush(user);

        BankAccount checking = new BankAccount();
        checking.owner = user;
        checking.accountType = "CHECKING";
        checking.accountNumber =
                "BS" + UUID.randomUUID()
                        .toString()
                        .replace("-", "")
                        .substring(0, 18);
        checking.balance = new BigDecimal("100.00");
        checking = accounts.saveAndFlush(checking);

        BankAccount savings = new BankAccount();
        savings.owner = user;
        savings.accountType = "SAVINGS";
        savings.accountNumber =
                "BT" + UUID.randomUUID()
                        .toString()
                        .replace("-", "")
                        .substring(0, 18);
        savings.balance = new BigDecimal("0.00");
        savings = accounts.saveAndFlush(savings);

        return new Fixture(
                user.email,
                checking.id,
                savings.id
        );
    }

    private List<LedgerEntry> entriesFor(UUID transferId) {

        return ledger.findAll()
                .stream()
                .filter(entry ->
                        entry.transfer != null
                        && transferId.equals(
                                entityManagerFactory
                                        .getPersistenceUnitUtil()
                                        .getIdentifier(entry.transfer)
                        )
                )
                .toList();
    }

    @Test
    void concurrentTransfersCannotOverdraft() throws Exception {

        AppUser user = new AppUser();
        user.email =
                "concurrent-" + System.nanoTime() + "@test.invalid";
        user.fullName = "Concurrent Test";
        user.passwordHash = "unused";
        user = users.save(user);

        BankAccount checking = new BankAccount();
        checking.owner = user;
        checking.accountType = "CHECKING";
        checking.accountNumber = "BS" + System.nanoTime();
        checking.balance = new BigDecimal("100.00");
        checking = accounts.save(checking);

        BankAccount savingsOne = new BankAccount();
        savingsOne.owner = user;
        savingsOne.accountType = "SAVINGS";
        savingsOne.accountNumber = "BT" + System.nanoTime();
        savingsOne = accounts.save(savingsOne);

        BankAccount savingsTwo = new BankAccount();
        savingsTwo.owner = user;
        savingsTwo.accountType = "SAVINGS";
        savingsTwo.accountNumber = "BC" + System.nanoTime();
        savingsTwo = accounts.save(savingsTwo);

        final String email = user.email;
        final Long from = checking.id;
        final Long toOne = savingsOne.id;
        final Long toTwo = savingsTwo.id;

        ExecutorService pool =
                Executors.newFixedThreadPool(2);

        CountDownLatch latch = new CountDownLatch(1);

        Callable<Boolean> first = () -> {
            latch.await();

            try {
                service.send(
                        email,
                        new NewTransfer(
                                from,
                                toOne,
                                new BigDecimal("80.00"),
                                "one"
                        )
                );
                return true;

            } catch (RuntimeException exception) {
                return false;
            }
        };

        Callable<Boolean> second = () -> {
            latch.await();

            try {
                service.send(
                        email,
                        new NewTransfer(
                                from,
                                toTwo,
                                new BigDecimal("80.00"),
                                "two"
                        )
                );
                return true;

            } catch (RuntimeException exception) {
                return false;
            }
        };

        try {
            Future<Boolean> firstResult = pool.submit(first);
            Future<Boolean> secondResult = pool.submit(second);

            latch.countDown();

            int successes =
                    (firstResult.get(20, TimeUnit.SECONDS) ? 1 : 0)
                    + (secondResult.get(20, TimeUnit.SECONDS) ? 1 : 0);

            assertEquals(1, successes);

            assertEquals(
                    0,
                    new BigDecimal("20.00").compareTo(
                            accounts.findById(from)
                                    .orElseThrow()
                                    .balance
                    )
            );

        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void receiptHasTimestampAndBalancedLedger() {

        Fixture fixture = fixture("timestamp");

        TransferView transfer = service.send(
                fixture.email,
                new NewTransfer(
                        fixture.from,
                        fixture.to,
                        new BigDecimal("30.00"),
                        "key"
                )
        );

        assertNotNull(
                transfer.createdAt(),
                "The immediate transfer response must have a timestamp"
        );

        List<LedgerEntry> entries = entriesFor(transfer.id());

        assertEquals(
                2,
                entries.size(),
                "A transfer must create two ledger entries"
        );

        BigDecimal total = entries.stream()
                .map(entry -> entry.signedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertEquals(
                0,
                total.compareTo(BigDecimal.ZERO),
                "Debit and credit ledger entries must balance"
        );

        assertEquals(
                0,
                accounts.findById(fixture.from)
                        .orElseThrow()
                        .balance
                        .compareTo(new BigDecimal("70.00"))
        );
    }

    @Test
    void repeatedRequestsReturnSameTransferWithoutDoubleDebit() {

        Fixture fixture = fixture("retry");

        NewTransfer request = new NewTransfer(
                fixture.from,
                fixture.to,
                new BigDecimal("25.00"),
                "retry-key"
        );

        TransferView first = service.send(fixture.email, request);
        TransferView second = service.send(fixture.email, request);

        assertEquals(first.id(), second.id());

        assertNotNull(first.createdAt());

        assertEquals(
                first.createdAt(),
                second.createdAt()
        );

        assertEquals(
                0,
                accounts.findById(fixture.from)
                        .orElseThrow()
                        .balance
                        .compareTo(new BigDecimal("75.00"))
        );

        assertEquals(
                2,
                entriesFor(first.id()).size(),
                "Retry must not create additional ledger entries"
        );
    }

    @Test
    void simultaneousDuplicateRequestsAreIdempotent()
            throws Exception {

        Fixture fixture = fixture("simultaneous");

        ExecutorService pool =
                Executors.newFixedThreadPool(2);

        CountDownLatch go = new CountDownLatch(1);

        Callable<TransferView> task = () -> {
            go.await();

            return service.send(
                    fixture.email,
                    new NewTransfer(
                            fixture.from,
                            fixture.to,
                            new BigDecimal("40.00"),
                            "same-key"
                    )
            );
        };

        try {
            Future<TransferView> first = pool.submit(task);
            Future<TransferView> second = pool.submit(task);

            go.countDown();

            TransferView firstResult =
                    first.get(25, TimeUnit.SECONDS);

            TransferView secondResult =
                    second.get(25, TimeUnit.SECONDS);

            assertEquals(
                    firstResult.id(),
                    secondResult.id()
            );

            assertEquals(
                    0,
                    accounts.findById(fixture.from)
                            .orElseThrow()
                            .balance
                            .compareTo(new BigDecimal("60.00"))
            );

        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void failedLedgerInsertRollsBackAccountBalances() {

        Fixture fixture = fixture("rollback");

        jdbc.execute(
                "CREATE OR REPLACE FUNCTION "
                + "banksphere_test_fail_ledger() "
                + "RETURNS trigger LANGUAGE plpgsql AS $$ "
                + "BEGIN "
                + "RAISE EXCEPTION 'simulated ledger failure'; "
                + "END $$"
        );

        jdbc.execute(
                "CREATE TRIGGER banksphere_test_ledger_failure "
                + "BEFORE INSERT ON ledger_entries "
                + "FOR EACH ROW "
                + "EXECUTE FUNCTION banksphere_test_fail_ledger()"
        );

        try {

            assertThrows(
                    RuntimeException.class,
                    () -> service.send(
                            fixture.email,
                            new NewTransfer(
                                    fixture.from,
                                    fixture.to,
                                    new BigDecimal("40.00"),
                                    "rollback-test"
                            )
                    )
            );

            assertEquals(
                    0,
                    accounts.findById(fixture.from)
                            .orElseThrow()
                            .balance
                            .compareTo(new BigDecimal("100.00"))
            );

            assertEquals(
                    0,
                    accounts.findById(fixture.to)
                            .orElseThrow()
                            .balance
                            .compareTo(new BigDecimal("0.00"))
            );

        } finally {

            jdbc.execute(
                    "DROP TRIGGER IF EXISTS "
                    + "banksphere_test_ledger_failure "
                    + "ON ledger_entries"
            );

            jdbc.execute(
                    "DROP FUNCTION IF EXISTS "
                    + "banksphere_test_fail_ledger()"
            );
        }
    }

    @Test
    void historyIsFilteredServerSideAndEnforcesOwnership() {

        Fixture customerA = fixture("history-a");
        Fixture customerB = fixture("history-b");

        TransferView transferA = service.send(
                customerA.email,
                new NewTransfer(
                        customerA.from,
                        customerA.to,
                        new BigDecimal("10.00"),
                        "hist-a"
                )
        );

        service.send(
                customerB.email,
                new NewTransfer(
                        customerB.from,
                        customerB.to,
                        new BigDecimal("15.00"),
                        "hist-b"
                )
        );

        var page = service.history(
                customerA.email,
                0,
                20,
                transferA.id().toString().substring(0, 8),
                "OUTGOING",
                null,
                null
        );

        assertEquals(1, page.getTotalElements());

        assertEquals(
                transferA.id(),
                page.getContent().get(0).id()
        );

        assertEquals(
                1,
                service.history(
                        customerA.email,
                        0,
                        20,
                        null,
                        "INCOMING",
                        null,
                        null
                ).getTotalElements()
        );

        UUID customerBTransferId =
                service.history(
                        customerB.email,
                        0,
                        20
                ).getContent().get(0).id();

        assertThrows(
                ApiException.class,
                () -> service.transfer(
                        customerA.email,
                        customerBTransferId
                )
        );
    }
}
