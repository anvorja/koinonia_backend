package com.koinonia.market.model.gateways;

import com.koinonia.market.model.Application;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface ApplicationRepository {
    /** @return {@code false} when this person had already applied */
    boolean add(Application application);

    void update(Application application);

    Optional<Application> find(UUID id);

    List<Application> findByAd(UUID adId);

    List<Application> findByAccount(UUID accountId);

    /** Only how many: the office never reads them. */
    Map<UUID, Integer> count(Collection<UUID> ads);

    void delete(UUID id);

    void deleteByAccount(UUID accountId);
}
