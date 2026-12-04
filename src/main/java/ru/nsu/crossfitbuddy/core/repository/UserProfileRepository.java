package ru.nsu.crossfitbuddy.core.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.nsu.crossfitbuddy.core.entity.UserProfile;
import ru.nsu.crossfitbuddy.core.entity.UserRole;

import java.util.Optional;
import java.util.UUID;

public interface UserProfileRepository extends JpaRepository<UserProfile, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select profile from UserProfile profile where profile.id = :id")
    Optional<UserProfile> findForUpdate(
        @Param("id")
        UUID id
    );

    @Query(value = """
        select profile
        from UserProfile profile
        join fetch profile.user account
        where account.enabled = true
          and account.deleted = false
          and :trainerRole member of account.roles
          and exists (
              select trainer.id
              from TrainerProfile trainer
              where trainer.id = profile.id
          )
          and (
              :pattern is null
              or lower(concat(
                  coalesce(profile.firstName, ''),
                  concat(' ', coalesce(profile.lastName, ''))
              ))
                  like :pattern escape '\\'
              or lower(coalesce(profile.legacyDisplayName, '')) like :pattern escape '\\'
              or lower(coalesce(profile.about, '')) like :pattern escape '\\'
          )
        order by lower(coalesce(profile.firstName, profile.legacyDisplayName, account.email)),
                 lower(coalesce(profile.lastName, '')),
                 profile.id
        """,
        countQuery = """
        select count(profile)
        from UserProfile profile
        join profile.user account
        where account.enabled = true
          and account.deleted = false
          and :trainerRole member of account.roles
          and exists (
              select trainer.id
              from TrainerProfile trainer
              where trainer.id = profile.id
          )
          and (
              :pattern is null
              or lower(concat(
                  coalesce(profile.firstName, ''),
                  concat(' ', coalesce(profile.lastName, ''))
              ))
                  like :pattern escape '\\'
              or lower(coalesce(profile.legacyDisplayName, '')) like :pattern escape '\\'
              or lower(coalesce(profile.about, '')) like :pattern escape '\\'
          )
        """)
    Page<UserProfile> searchTrainers(
        @Param("pattern")
        String pattern,

        @Param("trainerRole")
        UserRole trainerRole,

        Pageable pageable
    );
}
