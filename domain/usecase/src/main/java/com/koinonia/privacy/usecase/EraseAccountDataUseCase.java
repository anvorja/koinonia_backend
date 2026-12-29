package com.koinonia.privacy.usecase;

import com.koinonia.access.AccountDataHolder;
import com.koinonia.privacy.PersonalDataHolder;
import java.util.List;
import java.util.UUID;

/** Everything the consent of the person covered. The proof that they gave it stays, without their name. */
public class EraseAccountDataUseCase implements AccountDataHolder {
    private final List<PersonalDataHolder> holders;

    public EraseAccountDataUseCase(List<PersonalDataHolder> holders) {
        this.holders = holders;
    }

    @Override
    public void eraseAccount(UUID accountId) {
        holders.forEach(holder -> holder.erase(accountId));
    }
}
