package ru.nsu.crossfitbuddy.core.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.crossfitbuddy.core.dto.response.SubscriptionPartyResponse;
import ru.nsu.crossfitbuddy.core.dto.response.TrainerSearchItemResponse;
import ru.nsu.crossfitbuddy.core.dto.response.TrainerSearchResponse;
import ru.nsu.crossfitbuddy.core.dto.response.TrainerSubscriptionListResponse;
import ru.nsu.crossfitbuddy.core.dto.response.TrainerSubscriptionResponse;
import ru.nsu.crossfitbuddy.core.entity.CurrentUser;
import ru.nsu.crossfitbuddy.core.entity.SubscriptionStatus;
import ru.nsu.crossfitbuddy.core.entity.TrainerSubscription;
import ru.nsu.crossfitbuddy.core.entity.UserProfile;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.exception.ApiException;
import ru.nsu.crossfitbuddy.core.repository.TrainerSubscriptionRepository;
import ru.nsu.crossfitbuddy.core.repository.UserAccountRepository;
import ru.nsu.crossfitbuddy.core.repository.UserProfileRepository;

import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TrainerSubscriptionService {
    private final TrainerSubscriptionRepository subscriptionRepository;
    private final UserAccountRepository userAccountRepository;
    private final UserProfileRepository userProfileRepository;

    @Transactional(readOnly = true)
    public TrainerSearchResponse searchTrainers(
        CurrentUser currentUser,
        String query,
        int page,
        int size
    ) {
        var profiles = userProfileRepository.searchTrainers(
            searchPattern(query),
            UserRole.TRAINER,
            PageRequest.of(page, size)
        );
        var trainerIds = profiles.stream().map(UserProfile::getId).toList();
        var subscriptionsByTrainerId = trainerIds.isEmpty()
            ? Map.<UUID, TrainerSubscription>of()
            : subscriptionRepository.findForAthleteAndTrainers(currentUser.id(), trainerIds)
                .stream()
                .collect(Collectors.toMap(
                    subscription -> subscription.getTrainer().getId(),
                    Function.identity()
                ));
        var items = profiles.stream()
            .map(profile -> {
                var subscription = subscriptionsByTrainerId.get(profile.getId());
                return new TrainerSearchItemResponse(
                    profile.getId(),
                    profile.getDisplayName(),
                    profile.getAbout(),
                    subscription == null ? null : subscription.getId(),
                    subscription == null ? null : subscription.getStatus()
                );
            })
            .toList();
        return new TrainerSearchResponse(
            items,
            profiles.getNumber(),
            profiles.getSize(),
            profiles.getTotalElements(),
            profiles.getTotalPages()
        );
    }

    @Transactional
    public TrainerSubscriptionResponse requestSubscription(
        CurrentUser currentUser,
        UUID trainerId
    ) {
        var athlete = userAccountRepository.findEnabledByIdForUpdate(currentUser.id())
            .orElseThrow(() -> new AccessDeniedException("Account unavailable"));
        var trainer = userAccountRepository.findByIdAndDeletedFalseAndEnabledTrue(trainerId)
            .filter(account -> account.getRoles().contains(UserRole.TRAINER))
            .orElseThrow(TrainerSubscriptionService::trainerNotFound);

        var subscription = subscriptionRepository
            .findByAthleteAndTrainer(athlete.getId(), trainerId)
            .map(TrainerSubscriptionService::repeatRequest)
            .orElseGet(() -> subscriptionRepository.save(
                TrainerSubscription.builder()
                    .athlete(athlete)
                    .trainer(trainer)
                    .build()
            ));
        subscriptionRepository.flush();
        return toResponse(subscription, loadProfiles(subscription));
    }

    @Transactional(readOnly = true)
    public TrainerSubscriptionListResponse incoming(
        CurrentUser currentUser,
        int page,
        int size
    ) {
        return list(currentUser.id(), SubscriptionStatus.PENDING, page, size);
    }

    @Transactional(readOnly = true)
    public TrainerSubscriptionListResponse activeSubscribers(
        CurrentUser currentUser,
        int page,
        int size
    ) {
        return list(currentUser.id(), SubscriptionStatus.ACTIVE, page, size);
    }

    @Transactional
    public TrainerSubscriptionResponse accept(CurrentUser currentUser, UUID subscriptionId) {
        var subscription = findForTrainer(currentUser.id(), subscriptionId);
        requireStatus(
            subscription,
            SubscriptionStatus.PENDING,
            "SUBSCRIPTION_NOT_PENDING",
            "Only a pending subscription request can be accepted."
        );
        subscription.changeStatus(SubscriptionStatus.ACTIVE);
        return flushAndMap(subscription);
    }

    @Transactional
    public TrainerSubscriptionResponse reject(CurrentUser currentUser, UUID subscriptionId) {
        var subscription = findForTrainer(currentUser.id(), subscriptionId);
        requireStatus(
            subscription,
            SubscriptionStatus.PENDING,
            "SUBSCRIPTION_NOT_PENDING",
            "Only a pending subscription request can be rejected."
        );
        subscription.changeStatus(SubscriptionStatus.REJECTED);
        return flushAndMap(subscription);
    }

    @Transactional
    public void terminate(CurrentUser currentUser, UUID subscriptionId) {
        var subscription = subscriptionRepository.findByIdForUpdate(subscriptionId)
            .orElseThrow(TrainerSubscriptionService::subscriptionNotFound);
        var activeRole = UserRole.valueOf(currentUser.activeRole());
        boolean ownsSubscription = switch (activeRole) {
            case ATHLETE -> subscription.getAthlete().getId().equals(currentUser.id());
            case TRAINER -> subscription.getTrainer().getId().equals(currentUser.id());
            default -> false;
        };
        if (!ownsSubscription) {
            throw subscriptionNotFound();
        }
        requireStatus(
            subscription,
            SubscriptionStatus.ACTIVE,
            "SUBSCRIPTION_NOT_ACTIVE",
            "Only an active subscription can be terminated."
        );
        subscription.changeStatus(SubscriptionStatus.CANCELLED);
        subscriptionRepository.flush();
    }

    private static TrainerSubscription repeatRequest(TrainerSubscription subscription) {
        return switch (subscription.getStatus()) {
            case REJECTED, CANCELLED -> {
                subscription.changeStatus(SubscriptionStatus.PENDING);
                yield subscription;
            }
            case PENDING -> throw new ApiException(
                HttpStatus.CONFLICT,
                "SUBSCRIPTION_ALREADY_PENDING",
                "A subscription request is already pending for this trainer."
            );
            case ACTIVE -> throw new ApiException(
                HttpStatus.CONFLICT,
                "SUBSCRIPTION_ALREADY_ACTIVE",
                "The athlete already has an active subscription to this trainer."
            );
        };
    }

    private TrainerSubscriptionListResponse list(
        UUID trainerId,
        SubscriptionStatus status,
        int page,
        int size
    ) {
        Page<TrainerSubscription> subscriptions = subscriptionRepository
            .findByTrainer_IdAndStatusOrderByUpdatedAtAscIdAsc(
                trainerId,
                status,
                PageRequest.of(page, size)
            );
        var profiles = loadProfiles(subscriptions.getContent());
        var items = subscriptions.stream()
            .map(subscription -> toResponse(subscription, profiles))
            .toList();
        return new TrainerSubscriptionListResponse(
            items,
            subscriptions.getNumber(),
            subscriptions.getSize(),
            subscriptions.getTotalElements(),
            subscriptions.getTotalPages()
        );
    }

    private TrainerSubscription findForTrainer(UUID trainerId, UUID subscriptionId) {
        return subscriptionRepository.findByIdForUpdate(subscriptionId)
            .filter(subscription -> subscription.getTrainer().getId().equals(trainerId))
            .orElseThrow(TrainerSubscriptionService::subscriptionNotFound);
    }

    private TrainerSubscriptionResponse flushAndMap(TrainerSubscription subscription) {
        subscriptionRepository.flush();
        return toResponse(subscription, loadProfiles(subscription));
    }

    private Map<UUID, UserProfile> loadProfiles(TrainerSubscription subscription) {
        return loadProfiles(java.util.List.of(subscription));
    }

    private Map<UUID, UserProfile> loadProfiles(Collection<TrainerSubscription> subscriptions) {
        var ids = subscriptions.stream()
            .flatMap(subscription -> java.util.stream.Stream.of(
                subscription.getAthlete().getId(),
                subscription.getTrainer().getId()
            ))
            .collect(Collectors.toSet());
        return userProfileRepository.findAllById(ids).stream()
            .collect(Collectors.toMap(UserProfile::getId, Function.identity()));
    }

    private TrainerSubscriptionResponse toResponse(
        TrainerSubscription subscription,
        Map<UUID, UserProfile> profiles
    ) {
        return new TrainerSubscriptionResponse(
            subscription.getId(),
            toParty(subscription.getAthlete().getId(), profiles),
            toParty(subscription.getTrainer().getId(), profiles),
            subscription.getStatus(),
            subscription.getCreatedAt(),
            subscription.getUpdatedAt()
        );
    }

    private SubscriptionPartyResponse toParty(
        UUID accountId,
        Map<UUID, UserProfile> profiles
    ) {
        var profile = profiles.get(accountId);
        if (profile == null) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "PROFILE_NOT_FOUND",
                "The subscription participant profile was not found."
            );
        }
        return new SubscriptionPartyResponse(
            profile.getId(),
            profile.getDisplayName(),
            profile.getAbout()
        );
    }

    private static void requireStatus(
        TrainerSubscription subscription,
        SubscriptionStatus expected,
        String code,
        String message
    ) {
        if (subscription.getStatus() != expected) {
            throw new ApiException(HttpStatus.CONFLICT, code, message);
        }
    }

    private static String searchPattern(String query) {
        if (query == null || query.isBlank()) {
            return null;
        }
        String escaped = query.strip().toLowerCase(Locale.ROOT)
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_");
        return "%" + escaped + "%";
    }

    private static ApiException trainerNotFound() {
        return new ApiException(
            HttpStatus.NOT_FOUND,
            "TRAINER_NOT_FOUND",
            "Trainer was not found."
        );
    }

    private static ApiException subscriptionNotFound() {
        return new ApiException(
            HttpStatus.NOT_FOUND,
            "SUBSCRIPTION_NOT_FOUND",
            "Subscription was not found."
        );
    }
}
