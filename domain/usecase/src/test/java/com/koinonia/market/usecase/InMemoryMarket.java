package com.koinonia.market.usecase;

import com.koinonia.market.model.Ad;
import com.koinonia.market.model.Application;
import com.koinonia.market.model.MarketEvent;
import com.koinonia.market.model.gateways.AdRepository;
import com.koinonia.market.model.gateways.ApplicationRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

final class InMemoryMarket implements AdRepository {
    final Map<UUID, Ad> ads = new LinkedHashMap<>();
    final Map<UUID, Application> sent = new LinkedHashMap<>();
    final List<MarketEvent> events = new ArrayList<>();
    final List<String> forgotten = new ArrayList<>();
    final ApplicationRepository applications = new Applications();
    boolean late;

    @Override
    public void add(Ad ad) {
        ads.put(ad.id(), ad);
    }

    @Override
    public boolean update(Ad ad) {
        if (late) {
            return false;
        }
        add(ad);
        return true;
    }

    @Override
    public Optional<Ad> find(UUID id) {
        return Optional.ofNullable(ads.get(id));
    }

    @Override
    public Optional<Ad> findForChange(UUID id) {
        return find(id);
    }

    @Override
    public List<Ad> findByOwner(UUID accountId) {
        return ads.values().stream().filter(each -> each.ownerId().equals(accountId)).toList();
    }

    @Override
    public List<Ad> findShown(LocalDate today) {
        return ads.values().stream().filter(each -> each.isShown(today)).toList();
    }

    @Override
    public List<Ad> findWaiting() {
        return ads.values().stream().filter(each -> each.status() == Ad.Status.WAITING).toList();
    }

    @Override
    public List<Ad> findOverJobs(LocalDate today) {
        return ads.values().stream().filter(each -> each.isJob() && each.status() == Ad.Status.PUBLISHED
                && !each.isShown(today)).toList();
    }

    @Override
    public List<Ad> takeEnding(LocalDate by) {
        return ads.values().stream().filter(each -> !each.isJob() && each.status() == Ad.Status.PUBLISHED
                && !each.lastDay().isAfter(by)).toList();
    }

    @Override
    public void delete(UUID id) {
        ads.remove(id);
        sent.values().removeIf(each -> each.adId().equals(id));
    }

    @Override
    public int forget(Instant closedBefore, LocalDate idleSince) {
        forgotten.add(closedBefore + " " + idleSince);
        return 1;
    }

    @Override
    public void log(MarketEvent event) {
        events.add(event);
    }

    private final class Applications implements ApplicationRepository {
        @Override
        public boolean add(Application application) {
            if (sent.values().stream().anyMatch(each -> each.adId().equals(application.adId())
                    && each.accountId().equals(application.accountId()))) {
                return false;
            }
            sent.put(application.id(), application);
            return true;
        }

        @Override
        public void update(Application application) {
            sent.put(application.id(), application);
        }

        @Override
        public Optional<Application> find(UUID id) {
            return Optional.ofNullable(sent.get(id));
        }

        @Override
        public List<Application> findByAd(UUID adId) {
            return sent.values().stream().filter(each -> each.adId().equals(adId)).toList();
        }

        @Override
        public List<Application> findByAccount(UUID accountId) {
            return sent.values().stream().filter(each -> each.accountId().equals(accountId)).toList();
        }

        @Override
        public Map<UUID, Integer> count(Collection<UUID> ads) {
            return sent.values().stream().filter(each -> ads.contains(each.adId()))
                    .collect(Collectors.toMap(Application::adId, each -> 1, Integer::sum));
        }

        @Override
        public void delete(UUID id) {
            sent.remove(id);
        }

        @Override
        public void deleteByAccount(UUID accountId) {
            sent.values().removeIf(each -> each.accountId().equals(accountId));
        }
    }
}
