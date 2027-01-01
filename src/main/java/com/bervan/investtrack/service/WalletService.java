package com.bervan.investtrack.service;

import com.bervan.common.search.SearchRequest;
import com.bervan.common.search.SearchService;
import com.bervan.common.search.model.SearchOperation;
import com.bervan.common.service.BaseService;
import com.bervan.common.service.AuthService;
import com.bervan.investtrack.model.Wallet;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Set;
import java.util.UUID;

@Service
public class WalletService extends BaseService<UUID, Wallet> {

    private final WalletRepository wallets;
    private final WalletSnapshotService snapshotService;

    protected WalletService(WalletRepository repository, SearchService searchService, WalletSnapshotService snapshotService) {
        super(repository, searchService);
        this.wallets = repository;
        this.snapshotService = snapshotService;
    }

    @Override
    public Wallet save(Wallet data) {
        if (data.getId() == null) {
            String name = data.getName();
            Set<Wallet> loaded = getWalletByName(name);
            if (!loaded.isEmpty()) {
                throw new IllegalArgumentException("Wallet with name " + name + " already exists");
            }

        }
        return super.save(data);
    }

    public Set<Wallet> getWalletByName(String name) {
        SearchRequest request = new SearchRequest();
        request.addCriterion("WALLET_NAME", Wallet.class, "name", SearchOperation.EQUALS_OPERATION, name);
        return load(request, Pageable.ofSize(1));
    }


    @Override
    @Transactional
    public void delete(Wallet wallet) {
        deleteById(wallet.getId());
    }

    @Override
    @Transactional
    public void deleteById(UUID walletId) {
        Wallet wallet = wallets.findByIdForUpdate(walletId)
                .filter(row -> row.hasAccess(AuthService.getLoggedUserId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        snapshotService.softDeleteForWallet(walletId);
        super.delete(wallet);
    }

    @Transactional
    public void deleteSnapshot(UUID snapshotId) {
        snapshotService.deleteById(snapshotId);
    }

    @Transactional(readOnly = true)
    public Wallet getWalletWithSnapshots(String walletName) {
        Wallet wallet = getWalletByName(walletName).iterator().next();
        wallet.getSnapshots().size(); // This triggers lazy loading
        return wallet;
    }

    @Override
    public Wallet findById(UUID walletId) {
        return repository.findById(walletId).orElseThrow(() -> new IllegalArgumentException("Wallet with id " + walletId + " not found"));
    }
}
