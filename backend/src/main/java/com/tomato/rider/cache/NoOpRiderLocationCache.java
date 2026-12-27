package com.tomato.rider.cache;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
@Profile("test")
public class NoOpRiderLocationCache implements RiderLocationCache {

    private final Map<UUID, CachedLocation> store = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> activeGeo = new ConcurrentHashMap<>();

    @Override
    public void saveLatestLocation(CachedLocation location, boolean addToActiveGeo) {
        store.put(location.riderId(), location);
        if (addToActiveGeo) {
            activeGeo.put(location.riderId(), true);
        } else {
            activeGeo.remove(location.riderId());
        }
    }

    @Override
    public Optional<CachedLocation> getLatestLocation(UUID riderId) {
        return Optional.ofNullable(store.get(riderId));
    }

    @Override
    public void removeFromActiveGeo(UUID riderId) {
        activeGeo.remove(riderId);
    }

    public boolean isInActiveGeo(UUID riderId) {
        return activeGeo.containsKey(riderId);
    }

    public void clearAll() {
        store.clear();
        activeGeo.clear();
    }
}
