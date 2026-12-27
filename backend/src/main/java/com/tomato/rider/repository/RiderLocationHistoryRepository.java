package com.tomato.rider.repository;

import com.tomato.rider.domain.RiderLocationHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface RiderLocationHistoryRepository extends JpaRepository<RiderLocationHistory, UUID> {

    List<RiderLocationHistory> findTop50ByRiderIdOrderByRecordedAtDesc(UUID riderId);

    @Modifying
    @Query("DELETE FROM RiderLocationHistory h WHERE h.receivedAt < :cutoff")
    int deleteOlderThan(@Param("cutoff") Instant cutoff);
}
