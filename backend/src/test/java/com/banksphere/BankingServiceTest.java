
package com.banksphere;

import com.banksphere.dto.ApiDtos.*;
import com.banksphere.entity.*;
import com.banksphere.exception.ApiException;
import com.banksphere.repository.*;
import com.banksphere.service.BankingService;

import org.junit.jupiter.api.*;

import java.math.BigDecimal;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class BankingServiceTest {

    UserRepository users = mock(UserRepository.class);
    AccountRepository accounts = mock(AccountRepository.class);
    TransferRepository transfers = mock(TransferRepository.class);
    LedgerRepository ledger = mock(LedgerRepository.class);
    AuditRepository audit = mock(AuditRepository.class);
    DemoFundingRepository fundings = mock(DemoFundingRepository.class);

    BankingService service = new BankingService(
            users,
            accounts,
            transfers,
            ledger,
            audit,
            fundings
    );

    AppUser user;
    BankAccount source;
    BankAccount destination;

    @BeforeEach
    void setup() {

        user = new AppUser();
        user.id = 1L;
        user.email = "demo@example.com";

        source = new BankAccount();
        source.id = 1L;
        source.owner = user;
        source.balance = new BigDecimal("100.00");

        destination = new BankAccount();
        destination.id = 2L;
        destination.owner = user;
        destination.balance = new BigDecimal("40.00");

        when(users.findByEmailIgnoreCase(user.email))
                .thenReturn(Optional.of(user));

        when(users.lockUser(1L))
                .thenReturn(Optional.of(user));

        when(accounts.lockAccount(1L))
                .thenReturn(Optional.of(source));

        when(accounts.lockAccount(2L))
                .thenReturn(Optional.of(destination));

        // Return the saved transfer instead of Mockito's default null.
        when(transfers.saveAndFlush(any(Transfer.class)))
                .thenAnswer(invocation ->
                        invocation.getArgument(0, Transfer.class)
                );
    }

    @Test
    void transferIsBalancedAndRecorded() {

        when(transfers.findByInitiatedByIdAndIdempotencyKey(
                1L,
                "key"
        )).thenReturn(Optional.empty());

        TransferView receipt = service.send(
                user.email,
                new NewTransfer(
                        1L,
                        2L,
                        new BigDecimal("30.00"),
                        "key"
                )
        );

        assertEquals(
                new BigDecimal("70.00"),
                source.balance
        );

        assertEquals(
                new BigDecimal("70.00"),
                destination.balance
        );

        assertEquals(
                new BigDecimal("30.00"),
                receipt.amount()
        );

        assertEquals(1L, receipt.sourceAccountId());
        assertEquals(2L, receipt.destinationAccountId());

        verify(transfers).saveAndFlush(any(Transfer.class));
        verify(ledger, times(2)).save(any(LedgerEntry.class));
        verify(audit).save(any(AuditEvent.class));
    }

    @Test
    void overdraftRejectedWithoutWrites() {

        assertThrows(
                ApiException.class,
                () -> service.send(
                        user.email,
                        new NewTransfer(
                                1L,
                                2L,
                                new BigDecimal("200.00"),
                                "key"
                        )
                )
        );

        assertEquals(
                new BigDecimal("100.00"),
                source.balance
        );

        verify(ledger, never()).save(any(LedgerEntry.class));
        verify(transfers, never()).saveAndFlush(any(Transfer.class));
    }

    @Test
    void sameAccountRejected() {

        assertThrows(
                ApiException.class,
                () -> service.send(
                        user.email,
                        new NewTransfer(
                                1L,
                                1L,
                                BigDecimal.ONE,
                                "key"
                        )
                )
        );
    }

    @Test
    void negativeRejected() {

        assertThrows(
                ApiException.class,
                () -> service.send(
                        user.email,
                        new NewTransfer(
                                1L,
                                2L,
                                new BigDecimal("-1"),
                                "key"
                        )
                )
        );
    }

    @Test
    void retryReturnsSameReceipt() {

        Transfer prior = new Transfer();
        prior.source = source;
        prior.destination = destination;
        prior.amount = new BigDecimal("20.00");
        prior.idempotencyKey = "k";

        when(transfers.findByInitiatedByIdAndIdempotencyKey(
                1L,
                "k"
        )).thenReturn(Optional.of(prior));

        TransferView receipt = service.send(
                user.email,
                new NewTransfer(
                        1L,
                        2L,
                        new BigDecimal("20.00"),
                        "k"
                )
        );

        assertEquals(prior.id, receipt.id());

        verify(ledger, never()).save(any(LedgerEntry.class));
        verify(transfers, never()).saveAndFlush(any(Transfer.class));
    }

    @Test
    void retryWithDifferentAmountRejected() {

        Transfer prior = new Transfer();
        prior.source = source;
        prior.destination = destination;
        prior.amount = new BigDecimal("20.00");

        when(transfers.findByInitiatedByIdAndIdempotencyKey(
                1L,
                "k"
        )).thenReturn(Optional.of(prior));

        assertThrows(
                ApiException.class,
                () -> service.send(
                        user.email,
                        new NewTransfer(
                                1L,
                                2L,
                                new BigDecimal("30.00"),
                                "k"
                        )
                )
        );

        verify(ledger, never()).save(any(LedgerEntry.class));
    }

    @Test
    void strangerCannotDebit() {

        AppUser other = new AppUser();
        other.id = 2L;

        source.owner = other;

        assertThrows(
                ApiException.class,
                () -> service.send(
                        user.email,
                        new NewTransfer(
                                1L,
                                2L,
                                new BigDecimal("10.00"),
                                "k"
                        )
                )
        );

        verify(ledger, never()).save(any(LedgerEntry.class));
    }
}
