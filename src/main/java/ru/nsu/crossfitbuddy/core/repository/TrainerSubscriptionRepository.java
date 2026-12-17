package ru.nsu.crossfitbuddy.core.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.nsu.crossfitbuddy.core.entity.SubscriptionStatus;
import ru.nsu.crossfitbuddy.core.entity.TrainerSubscription;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TrainerSubscriptionRepository extends JpaRepository<TrainerSubscription, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select subscription
        from TrainerSubscription subscription
        where subscription.id = :id
        """)
    Optional<TrainerSubscription> findByIdForUpdate(
        @Param("id")
        UUID id
    );

    @Query("""
        select subscription
        from TrainerSubscription subscription
        where subscription.athlete.id = :athleteId
          and subscription.trainer.id = :trainerId
        """)
    Optional<TrainerSubscription> findByAthleteAndTrainer(
        @Param("athleteId")
        UUID athleteId,

        @Param("trainerId")
        UUID trainerId
    );

    @Query("""
        select subscription
        from TrainerSubscription subscription
        where subscription.athlete.id = :athleteId
          and subscription.trainer.id in :trainerIds
        """)
    List<TrainerSubscription> findForAthleteAndTrainers(
        @Param("athleteId")
        UUID athleteId,

        @Param("trainerIds")
        Collection<UUID> trainerIds
    );

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("""
        select subscription
        from TrainerSubscription subscription
        where subscription.trainer.id = :trainerId
          and subscription.athlete.id in :athleteIds
        order by subscription.athlete.id
        """)
    List<TrainerSubscription> findForTrainerAndAthletesForShare(
        @Param("trainerId")
        UUID trainerId,

        @Param("athleteIds")
        Collection<UUID> athleteIds
    );

    Page<TrainerSubscription> findByTrainer_IdAndStatusOrderByUpdatedAtAscIdAsc(
        UUID trainerId,
        SubscriptionStatus status,
        Pageable pageable);

    Optional<TrainerSubscription> findByTrainer_IdAndAthlete_IdAndStatus(
            UUID trainerId, UUID athleteId, SubscriptionStatus status
    );

    List<TrainerSubscription> findAllByTrainer_IdAndStatus(UUID trainerId, SubscriptionStatus status);
}
