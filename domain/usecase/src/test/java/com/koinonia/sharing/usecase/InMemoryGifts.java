package com.koinonia.sharing.usecase;

import com.koinonia.sharing.model.Gift;
import com.koinonia.sharing.model.Need;
import com.koinonia.sharing.model.gateways.GiftRepository;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

class InMemoryGifts implements GiftRepository {
    final Map<UUID, Gift> gifts = new LinkedHashMap<>();
    final Map<UUID, Need> needs = new LinkedHashMap<>();

    @Override
    public Optional<Gift> findForChange(UUID id) {
        return find(id);
    }

    @Override
    public Optional<Gift> find(UUID id) {
        return Optional.ofNullable(gifts.get(id));
    }

    @Override
    public List<Gift> findByGiver(UUID accountId) {
        return gifts.values().stream().filter(each -> each.giverId().equals(accountId)).toList();
    }

    @Override
    public List<Gift> findOpen() {
        return gifts.values().stream().filter(each -> each.status() != Gift.Status.RETURNED
                && each.status() != Gift.Status.HANDED).toList();
    }

    @Override
    public void add(Gift gift) {
        gifts.put(gift.id(), gift);
    }

    @Override
    public boolean update(Gift gift) {
        return gifts.get(gift.id()).version() == gift.version() - 1 && gifts.put(gift.id(), gift) != null;
    }

    @Override
    public void delete(UUID id) {
        gifts.remove(id);
    }

    @Override
    public Optional<Need> findNeed(UUID id) {
        return Optional.ofNullable(needs.get(id));
    }

    @Override
    public Optional<Need> findNeedForChange(UUID id) {
        return findNeed(id);
    }

    @Override
    public Optional<Need> findReceiverForChange(UUID giftId) {
        return needs.values().stream().filter(each -> giftId.equals(each.giftId())
                && each.status() != Need.Status.WAITING && each.status() != Need.Status.DECLINED).findFirst();
    }

    @Override
    public List<Need> findNeedsOf(UUID accountId) {
        return needs.values().stream().filter(each -> each.accountId().equals(accountId)).toList();
    }

    @Override
    public List<Need> findOpenNeeds() {
        return needs.values().stream().filter(each -> each.isOpen() || each.status() == Need.Status.HANDED).toList();
    }

    @Override
    public void addNeed(Need need) {
        needs.put(need.id(), need);
    }

    @Override
    public boolean updateNeed(Need need) {
        return needs.get(need.id()).version() == need.version() - 1 && needs.put(need.id(), need) != null;
    }

    @Override
    public void deleteNeed(UUID id) {
        needs.remove(id);
    }

    @Override
    public int deleteBefore(Instant ended, Instant forgotten) {
        final int before = needs.size();
        needs.values().removeIf(each -> each.changedAt().isBefore(each.isOpen() ? forgotten : ended));
        return before - needs.size();
    }
}
