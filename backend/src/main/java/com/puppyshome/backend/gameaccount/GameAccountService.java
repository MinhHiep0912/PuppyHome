package com.puppyshome.backend.gameaccount;

import com.puppyshome.backend.audit.AuditService;
import com.puppyshome.backend.auth.AccessContextResolver;
import com.puppyshome.backend.auth.UserEntity;
import com.puppyshome.backend.auth.UserRepository;
import com.puppyshome.backend.gameaccount.dto.GameAccountResponse;
import com.puppyshome.backend.gameaccount.dto.GameAccountStatusRequest;
import com.puppyshome.backend.gameaccount.dto.GameAccountUpsertRequest;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@Service
public class GameAccountService {

    private final GameAccountRepository gameAccountRepository;
    private final UserRepository userRepository;
    private final AccessContextResolver accessContextResolver;
    private final AuditService auditService;

    @PersistenceContext
    private EntityManager entityManager;

    public GameAccountService(
            GameAccountRepository gameAccountRepository,
            UserRepository userRepository,
            AccessContextResolver accessContextResolver,
            AuditService auditService) {
        this.gameAccountRepository = gameAccountRepository;
        this.userRepository = userRepository;
        this.accessContextResolver = accessContextResolver;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<GameAccountResponse> getGameAccounts(Authentication authentication) {
        if (isAdmin(authentication)) {
            return gameAccountRepository.findAllByOrderByIdAsc()
                    .stream()
                    .map(this::toResponse)
                    .toList();
        }

        return gameAccountRepository
                .findAllByCustomer_IdOrderByIdAsc(resolveCustomerId(authentication))
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public GameAccountResponse getGameAccount(
            Authentication authentication,
            Long id) {
        if (isAdmin(authentication)) {
            return toResponse(getRequiredAccount(id));
        }

        return toResponse(getRequiredOwnedAccount(id, resolveCustomerId(authentication)));
    }

    @Transactional
    public GameAccountResponse createGameAccount(
            Authentication authentication,
            GameAccountUpsertRequest request) {
        UserEntity customer = getRequiredCustomer(authentication);

        GameAccountEntity account = new GameAccountEntity(
                customer,
                request.name(),
                Boolean.TRUE.equals(request.nocape()));

        gameAccountRepository.saveAndFlush(account);
        entityManager.refresh(account);
        auditService.record(
                "GAME_ACCOUNT_CREATE",
                "GAME_ACCOUNT",
                account.getId(),
                null,
                accountAuditFields(account),
                null);

        return toResponse(account);
    }

    @Transactional
    public GameAccountResponse updateGameAccount(
            Authentication authentication,
            Long id,
            GameAccountUpsertRequest request) {
        GameAccountEntity account =
                getRequiredOwnedAccount(id, resolveCustomerId(authentication));

        Map<String, Object> before = accountAuditFields(account);
        account.updateDetails(
                request.name(),
                Boolean.TRUE.equals(request.nocape()));

        gameAccountRepository.saveAndFlush(account);
        entityManager.refresh(account);
        auditService.record(
                "GAME_ACCOUNT_UPDATE",
                "GAME_ACCOUNT",
                account.getId(),
                before,
                accountAuditFields(account),
                null);

        return toResponse(account);
    }

    @Transactional
    public void archiveGameAccount(Authentication authentication, Long id) {
        GameAccountEntity account =
                getRequiredOwnedAccount(id, resolveCustomerId(authentication));

        String previousStatus = account.getStatus();
        account.updateStatus(GameAccountEntity.STATUS_ARCHIVED);
        gameAccountRepository.saveAndFlush(account);
        auditService.record(
                "GAME_ACCOUNT_STATUS",
                "GAME_ACCOUNT",
                account.getId(),
                Map.of("status", previousStatus),
                Map.of("status", account.getStatus()),
                null);
    }

    @Transactional
    public GameAccountResponse updateGameAccountStatus(
            Authentication authentication,
            Long id,
            GameAccountStatusRequest request) {
        GameAccountEntity account =
                getRequiredOwnedAccount(id, resolveCustomerId(authentication));

        String previousStatus = account.getStatus();
        account.updateStatus(request.status());
        gameAccountRepository.saveAndFlush(account);
        entityManager.refresh(account);
        auditService.record(
                "GAME_ACCOUNT_STATUS",
                "GAME_ACCOUNT",
                account.getId(),
                Map.of("status", previousStatus),
                Map.of("status", account.getStatus()),
                null);

        return toResponse(account);
    }

    private Map<String, Object> accountAuditFields(GameAccountEntity account) {
        Map<String, Object> fields = new java.util.HashMap<>();
        fields.put("name", account.getName());
        fields.put("nocape", account.isNocape());
        fields.put("status", account.getStatus());
        return fields;
    }

    private boolean isAdmin(Authentication authentication) {
        return accessContextResolver.isAdmin(authentication);
    }

    private Long resolveCustomerId(Authentication authentication) {
        return getRequiredCustomer(authentication).getId();
    }

    private UserEntity getRequiredCustomer(Authentication authentication) {
        return userRepository
                .findByLoginIdentifier(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Không tìm thấy Customer."));
    }

    private GameAccountEntity getRequiredAccount(Long id) {
        return gameAccountRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Không tìm thấy Game Account."));
    }

    private GameAccountEntity getRequiredOwnedAccount(
            Long id,
            Long customerId) {
        GameAccountEntity account = getRequiredAccount(id);

        if (!account.getCustomerId().equals(customerId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Không tìm thấy Game Account.");
        }

        return account;
    }

    private GameAccountResponse toResponse(GameAccountEntity account) {
        return new GameAccountResponse(
                account.getId(),
                account.getCustomerId(),
                account.getName(),
                account.isNocape(),
                account.getStatus(),
                account.getCreatedAt(),
                account.getUpdatedAt());
    }
}
