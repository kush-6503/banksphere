
package com.banksphere.dto;

import com.banksphere.entity.AppUser;
import com.banksphere.entity.BankAccount;
import com.banksphere.entity.Transfer;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class ApiDtos {

    private ApiDtos() {}

    public record Register(
            @NotBlank String fullName,
            @Email @NotBlank String email,
            @NotBlank @Size(min = 10) String password
    ) {}

    public record Login(
            @Email @NotBlank String email,
            @NotBlank String password
    ) {}

    public record UserView(
            Long id,
            String fullName,
            String email,
            String role
    ) {
        public static UserView of(AppUser u) {
            return new UserView(
                    u.getId(),
                    u.fullName,
                    u.getEmail(),
                    u.role
            );
        }
    }

    public record NewAccount(
            @NotBlank
            @Pattern(regexp = "CHECKING|SAVINGS")
            String accountType
    ) {}

    public record AccountView(
            Long id,
            String accountNumber,
            String accountType,
            String currency,
            BigDecimal balance,
            String status
    ) {
        public static AccountView of(BankAccount a) {
            return new AccountView(
                    a.getId(),
                    a.accountNumber,
                    a.accountType,
                    a.currency,
                    a.balance,
                    a.status
            );
        }
    }

    public record NewTransfer(
            @NotNull Long sourceAccountId,
            @NotNull Long destinationAccountId,
            @NotNull
            @DecimalMin("0.01")
            @Digits(integer = 17, fraction = 2)
            BigDecimal amount,
            @NotBlank
            @Size(max = 100)
            String idempotencyKey
    ) {}

    public record TransferView(
            UUID id,
            Long sourceAccountId,
            Long destinationAccountId,
            BigDecimal amount,
            String status,
            String idempotencyKey,
            Instant createdAt
    ) {
        public static TransferView of(Transfer t) {
            return new TransferView(
                    t.id,
                    t.source.getId(),
                    t.destination.getId(),
                    t.amount,
                    t.status,
                    t.idempotencyKey,
                    t.createdAt
            );
        }
    }

    public record Funding(
            @NotNull
            @DecimalMin("0.01")
            @DecimalMax("10000.00")
            @Digits(integer = 5, fraction = 2)
            BigDecimal amount
    ) {}
}
