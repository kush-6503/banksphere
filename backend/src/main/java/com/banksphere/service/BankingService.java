
package com.banksphere.service;

import com.banksphere.dto.ApiDtos.*;
import com.banksphere.entity.*;
import com.banksphere.exception.ApiException;
import com.banksphere.repository.*;

import jakarta.persistence.criteria.Predicate;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;

@Service
public class BankingService {

    private final UserRepository users;
    private final AccountRepository accounts;
    private final TransferRepository transfers;
    private final LedgerRepository ledger;
    private final AuditRepository audits;
    private final DemoFundingRepository fundings;

    private static final SecureRandom RAND = new SecureRandom();

    @Value("${app.demo-funding-enabled:false}")
    private boolean demoFundingEnabled;

    public BankingService(
            UserRepository u,
            AccountRepository a,
            TransferRepository t,
            LedgerRepository l,
            AuditRepository ev,
            DemoFundingRepository f
    ) {
        users = u;
        accounts = a;
        transfers = t;
        ledger = l;
        audits = ev;
        fundings = f;
    }

    private ApiException bad(String message) {
        return new ApiException(
                HttpStatus.BAD_REQUEST,
                message
        );
    }

    public AppUser current(String email) {
        return users.findByEmailIgnoreCase(email)
                .orElseThrow(() ->
                        new ApiException(
                                HttpStatus.UNAUTHORIZED,
                                "Authentication required"
                        )
                );
    }

    private void audit(
            AppUser user,
            String action,
            String type,
            String id
    ) {
        AuditEvent event = new AuditEvent();
        event.actor = user;
        event.action = action;
        event.resourceType = type;
        event.resourceId = id;
        audits.save(event);
    }

    @Transactional
    public AccountView createAccount(
            String email,
            NewAccount req
    ) {
        AppUser user = current(email);

        BankAccount account = new BankAccount();
        account.owner = user;
        account.accountType = req.accountType();

        account.accountNumber =
                "BS" + String.format(
                        "%018d",
                        Math.abs(
                                RAND.nextLong()
                                        % 100000000000000000L
                        )
                );

        account = accounts.saveAndFlush(account);

        audit(
                user,
                "ACCOUNT_CREATED",
                "ACCOUNT",
                account.id.toString()
        );

        return AccountView.of(account);
    }

    @Transactional(readOnly = true)
    public List<AccountView> owned(String email) {
        return accounts
                .findByOwnerIdOrderByIdAsc(current(email).id)
                .stream()
                .map(AccountView::of)
                .toList();
    }

    @Transactional(readOnly = true)
    public AccountView one(
            String email,
            Long id
    ) {
        BankAccount account = accounts.findById(id)
                .orElseThrow(() ->
                        new ApiException(
                                HttpStatus.NOT_FOUND,
                                "Account not found"
                        )
                );

        if (!account.getOwner().getId()
                .equals(current(email).id)) {
            throw new ApiException(
                    HttpStatus.NOT_FOUND,
                    "Account not found"
            );
        }

        return AccountView.of(account);
    }

    @Transactional
    public TransferView send(
            String email,
            NewTransfer req
    ) {
        if (req.sourceAccountId()
                .equals(req.destinationAccountId())) {
            throw bad("Accounts must differ");
        }

        if (req.amount().signum() <= 0
                || req.amount().scale() > 2) {
            throw bad(
                    "Amount must be positive with at most two decimals"
            );
        }

        AppUser principal = current(email);

        // Lock user to serialize retry requests.
        AppUser lockedUser = users.lockUser(principal.id)
                .orElseThrow();

        Optional<Transfer> prior =
                transfers.findByInitiatedByIdAndIdempotencyKey(
                        lockedUser.id,
                        req.idempotencyKey()
                );

        // Existing transfer: verify idempotency.
        if (prior.isPresent()) {
            Transfer existing = prior.get();

            boolean sourceMatches =
                    existing.source.getId()
                            .equals(req.sourceAccountId());

            boolean destinationMatches =
                    existing.destination.getId()
                            .equals(req.destinationAccountId());

            boolean amountMatches =
                    existing.amount.compareTo(req.amount()) == 0;

            if (!sourceMatches
                    || !destinationMatches
                    || !amountMatches) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "Idempotency key used for different request"
                );
            }

            return TransferView.of(existing);
        }

        // Lock both accounts in consistent ID order.
        long lo = Math.min(
                req.sourceAccountId(),
                req.destinationAccountId()
        );

        long hi = Math.max(
                req.sourceAccountId(),
                req.destinationAccountId()
        );

        BankAccount low = accounts.lockAccount(lo)
                .orElseThrow(() ->
                        new ApiException(
                                HttpStatus.NOT_FOUND,
                                "Account not found"
                        )
                );

        BankAccount high = accounts.lockAccount(hi)
                .orElseThrow(() ->
                        new ApiException(
                                HttpStatus.NOT_FOUND,
                                "Account not found"
                        )
                );

        BankAccount from =
                low.getId().equals(req.sourceAccountId())
                        ? low : high;

        BankAccount to =
                high.getId().equals(req.destinationAccountId())
                        ? high : low;

        // Validate source-account ownership.
        if (!from.getOwner().getId()
                .equals(principal.getId())) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "Source account is not yours"
            );
        }

        if (!"ACTIVE".equals(from.status)
                || !"ACTIVE".equals(to.status)) {
            throw bad("An account is not active");
        }

        if (!Objects.equals(from.currency, to.currency)) {
            throw bad("Currency mismatch");
        }

        if (from.balance.compareTo(req.amount()) < 0) {
            throw bad("Insufficient virtual funds");
        }

        // Update virtual balances.
        from.balance = from.balance.subtract(req.amount());
        to.balance = to.balance.add(req.amount());

        // Create transfer.
        Transfer transfer = new Transfer();
        transfer.initiatedBy = lockedUser;
        transfer.source = from;
        transfer.destination = to;
        transfer.amount = req.amount();
        transfer.idempotencyKey = req.idempotencyKey();

        // Persist and flush before constructing the response.
        transfer = transfers.saveAndFlush(transfer);

        // Create matching debit and credit ledger entries.
        LedgerEntry debit = new LedgerEntry();
        debit.transfer = transfer;
        debit.account = from;
        debit.entryType = "DEBIT";
        debit.signedAmount = req.amount().negate();

        LedgerEntry credit = new LedgerEntry();
        credit.transfer = transfer;
        credit.account = to;
        credit.entryType = "CREDIT";
        credit.signedAmount = req.amount();

        ledger.save(debit);
        ledger.save(credit);

        audit(
                principal,
                "TRANSFER_COMPLETED",
                "TRANSFER",
                transfer.id.toString()
        );

        accounts.flush();
        ledger.flush();

        return TransferView.of(transfer);
    }

    @Transactional(readOnly = true)
    public TransferView transfer(
            String email,
            UUID id
    ) {
        Transfer transfer = transfers.findById(id)
                .orElseThrow(() ->
                        new ApiException(
                                HttpStatus.NOT_FOUND,
                                "Transfer not found"
                        )
                );

        Long userId = current(email).getId();

        boolean ownsSource =
                transfer.source.getOwner()
                        .getId().equals(userId);

        boolean ownsDestination =
                transfer.destination.getOwner()
                        .getId().equals(userId);

        if (!ownsSource && !ownsDestination) {
            throw new ApiException(
                    HttpStatus.NOT_FOUND,
                    "Transfer not found"
            );
        }

        return TransferView.of(transfer);
    }

    @Transactional(readOnly = true)
    public Page<TransferView> history(
            String email,
            int page,
            int size,
            String reference,
            String direction,
            Instant from,
            Instant to
    ) {
        if (page < 0 || size < 1 || size > 100) {
            throw bad("Invalid pagination");
        }

        String dir = direction == null
                ? "ALL"
                : direction.toUpperCase(Locale.ROOT);

        if (!Set.of(
                "ALL",
                "INCOMING",
                "OUTGOING"
        ).contains(dir)) {
            throw bad("Invalid direction");
        }

        if (from != null && to != null && from.isAfter(to)) {
            throw bad("Invalid date range");
        }

        if (reference != null && reference.length() > 100) {
            throw bad("Reference too long");
        }

        List<Long> accountIds =
                accounts.findByOwnerIdOrderByIdAsc(
                                current(email).getId()
                        )
                        .stream()
                        .map(BankAccount::getId)
                        .toList();

        if (accountIds.isEmpty()) {
            return Page.empty(PageRequest.of(page, size));
        }

        Specification<Transfer> spec = (root, query, cb) -> {
            Predicate source =
                    root.get("source").get("id").in(accountIds);

            Predicate destination =
                    root.get("destination").get("id").in(accountIds);

            Predicate predicate = switch (dir) {
                case "OUTGOING" -> source;
                case "INCOMING" -> destination;
                default -> cb.or(source, destination);
            };

            // PostgreSQL UUID-to-text search fix.
            if (reference != null && !reference.isBlank()) {
                predicate = cb.and(
                        predicate,
                        cb.like(
                                cb.function(
                                        "text",
                                        String.class,
                                        root.get("id")
                                ),
                                "%"
                                        + reference.trim()
                                                .toLowerCase(Locale.ROOT)
                                        + "%"
                        )
                );
            }

            if (from != null) {
                predicate = cb.and(
                        predicate,
                        cb.greaterThanOrEqualTo(
                                root.get("createdAt"),
                                from
                        )
                );
            }

            if (to != null) {
                predicate = cb.and(
                        predicate,
                        cb.lessThanOrEqualTo(
                                root.get("createdAt"),
                                to
                        )
                );
            }

            return predicate;
        };

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Direction.DESC, "createdAt")
                        .and(Sort.by(Sort.Direction.DESC, "id"))
        );

        return transfers.findAll(spec, pageable)
                .map(TransferView::of);
    }

    @Transactional(readOnly = true)
    public Page<TransferView> history(
            String email,
            int page,
            int size
    ) {
        return history(
                email,
                page,
                size,
                null,
                "ALL",
                null,
                null
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> summary(String email) {
        List<BankAccount> mine =
                accounts.findByOwnerIdOrderByIdAsc(
                        current(email).getId()
                );

        BigDecimal total = mine.stream()
                .map(account -> account.balance)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return Map.of(
                "totalBalance", total,
                "currency", "USD",
                "accountCount", mine.size(),
                "recentTransfers",
                history(email, 0, 5).getContent()
        );
    }

    @Transactional
    public AccountView fundDemo(
            String adminEmail,
            Long accountId,
            Funding request
    ) {
        AppUser admin = current(adminEmail);

        if (!demoFundingEnabled) {
            throw new ApiException(
                    HttpStatus.NOT_FOUND,
                    "Demo funding disabled"
            );
        }

        if (!"ADMIN".equals(admin.role)) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "Admin required"
            );
        }

        BankAccount account = accounts.lockAccount(accountId)
                .orElseThrow(() ->
                        new ApiException(
                                HttpStatus.NOT_FOUND,
                                "Account not found"
                        )
                );

        if (!"ACTIVE".equals(account.status)) {
            throw bad("Account inactive");
        }

        account.balance =
                account.balance.add(request.amount());

        DemoFunding funding = new DemoFunding();
        funding.account = account;
        funding.admin = admin;
        funding.amount = request.amount();

        fundings.save(funding);

        audit(
                admin,
                "DEMO_FUNDS_ISSUED",
                "ACCOUNT",
                account.id.toString()
        );

        accounts.flush();

        return AccountView.of(account);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> adminAccounts() {
        return accounts.findAll()
                .stream()
                .map(account -> Map.<String, Object>of(
                        "id", account.getId(),
                        "accountNumber", account.accountNumber,
                        "accountType", account.accountType,
                        "ownerEmail", account.getOwner().getEmail(),
                        "balance", account.balance,
                        "status", account.status
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<Map<String, Object>> adminAudits(int page) {
        return audits.findAllByOrderByIdDesc(
                        PageRequest.of(Math.max(0, page), 20)
                )
                .map(event -> Map.<String, Object>of(
                        "id", event.id,
                        "action", event.action,
                        "resourceType", event.resourceType,
                        "resourceId",
                        event.resourceId == null
                                ? ""
                                : event.resourceId
                ));
    }
}
