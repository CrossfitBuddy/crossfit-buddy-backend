package ru.nsu.crossfitbuddy.core.workout;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockModeType;
import org.assertj.core.api.ThrowableAssert;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import ru.nsu.crossfitbuddy.core.entity.CurrentUser;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.entity.Workout;
import ru.nsu.crossfitbuddy.core.entity.WorkoutStatus;
import ru.nsu.crossfitbuddy.core.entity.WorkoutType;
import ru.nsu.crossfitbuddy.core.exception.ApiException;
import ru.nsu.crossfitbuddy.core.repository.WorkoutRepository;
import ru.nsu.crossfitbuddy.core.service.WorkoutPolicy;
import ru.nsu.crossfitbuddy.core.service.WorkoutService;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkoutServiceDeleteTest {

    private static final UUID WORKOUT_ID = UUID.randomUUID();
    private static final UUID OWNER_ID = UUID.randomUUID();
    private static final UUID OTHER_ID = UUID.randomUUID();

    @Mock
    EntityManager entityManager;

    @Mock
    WorkoutRepository workoutRepository;

    @Spy
    WorkoutPolicy workoutPolicy = new WorkoutPolicy();

    @InjectMocks
    WorkoutService service;


    private CurrentUser user(UUID id, UserRole role) {
        return new CurrentUser(id, "u@x.io", role.name());
    }

    private Workout workout(UUID creator, WorkoutType type, WorkoutStatus status) {
        return Workout.builder().id(WORKOUT_ID).createdBy(creator).type(type).status(status).build();
    }

    private void visible(Workout w) {
        when(workoutRepository.findAccessibleById(any(), any(), any())).thenReturn(Optional.of(w));
    }

    private void assertError(ThrowableAssert.ThrowingCallable call, HttpStatus status, String code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.status()).isEqualTo(status);
            assertThat(e.code()).isEqualTo(code);
        });
    }

    private void assertRefreshCalled(Workout w) {
        verify(entityManager).refresh(eq(w), eq(LockModeType.PESSIMISTIC_WRITE));
    }

    @Test
    void ownerDeletesOwnReady() {
        var w = workout(OWNER_ID, WorkoutType.OWN, WorkoutStatus.READY);
        visible(w);
        assertThatCode(() -> service.delete(WORKOUT_ID, user(OWNER_ID, UserRole.ATHLETE), false))
                .doesNotThrowAnyException();
        assertRefreshCalled(w);
        verify(workoutRepository).delete(w);
    }

    @Test
    void ownerDeletesOwnDraft() {
        var w = workout(OWNER_ID, WorkoutType.OWN, WorkoutStatus.DRAFT);
        visible(w);
        assertThatCode(() -> service.delete(WORKOUT_ID, user(OWNER_ID, UserRole.ATHLETE), false))
                .doesNotThrowAnyException();
        assertRefreshCalled(w);
        verify(workoutRepository).delete(w);
    }

    @Test
    void sourceWithAssignedInstancesIsNotDeleted() {
        var w = workout(OWNER_ID, WorkoutType.OWN, WorkoutStatus.READY);
        visible(w);
        when(workoutRepository.existsBySourceWorkout_Id(WORKOUT_ID)).thenReturn(true);

        assertError(() -> service.delete(WORKOUT_ID, user(OWNER_ID, UserRole.TRAINER), false),
                HttpStatus.CONFLICT, "WORKOUT_NOT_DELETABLE");

        assertRefreshCalled(w);
        verify(workoutRepository, never()).delete(any());
    }

    @ParameterizedTest
    @EnumSource(value = WorkoutStatus.class, names = {"IN_PROGRESS", "COMPLETED", "CANCELLED"})
    void ownerCannotDeleteNonDeletableStatus(WorkoutStatus status) {
        var w = workout(OWNER_ID, WorkoutType.OWN, status);
        visible(w);
        assertError(() -> service.delete(WORKOUT_ID, user(OWNER_ID, UserRole.ATHLETE), false),
                HttpStatus.CONFLICT, "WORKOUT_NOT_DELETABLE");
        assertRefreshCalled(w);
        verify(workoutRepository, never()).delete(any());
    }

    @ParameterizedTest
    @EnumSource(WorkoutStatus.class)
    void nonOwnerCannotDeleteVisibleSharedInAnyStatus(WorkoutStatus status) {
        var w = workout(OWNER_ID, WorkoutType.SHARED, status);
        visible(w);
        assertError(() -> service.delete(WORKOUT_ID, user(OTHER_ID, UserRole.ATHLETE), true),
                HttpStatus.FORBIDDEN, "WORKOUT_MODIFICATION_FORBIDDEN");
        assertRefreshCalled(w);
        verify(workoutRepository, never()).delete(any());
    }

    @ParameterizedTest
    @EnumSource(WorkoutStatus.class)
    void adminCannotDeleteOthersInAnyStatus(WorkoutStatus status) {
        var w = workout(OWNER_ID, WorkoutType.SHARED, status);
        visible(w);
        assertError(() -> service.delete(WORKOUT_ID, user(OTHER_ID, UserRole.ADMIN), true),
                HttpStatus.FORBIDDEN, "WORKOUT_MODIFICATION_FORBIDDEN");
        assertRefreshCalled(w);
        verify(workoutRepository, never()).delete(any());
    }

    @Test
    void adminCanDeleteOwnWorkout() {
        var w = workout(OWNER_ID, WorkoutType.OWN, WorkoutStatus.READY);
        visible(w);
        assertThatCode(() -> service.delete(WORKOUT_ID, user(OWNER_ID, UserRole.ADMIN), false))
                .doesNotThrowAnyException();
        assertRefreshCalled(w);
        verify(workoutRepository).delete(w);
    }

    @Test
    void assignedNotDeletableEvenByCreator() {
        var w = workout(OWNER_ID, WorkoutType.ASSIGNED, WorkoutStatus.READY);
        visible(w);
        assertError(() -> service.delete(WORKOUT_ID, user(OWNER_ID, UserRole.TRAINER), false),
                HttpStatus.FORBIDDEN, "WORKOUT_MODIFICATION_FORBIDDEN");
        assertRefreshCalled(w);
        verify(workoutRepository, never()).delete(any());
    }

    @Test
    void sharedWithoutConfirmationRejected() {
        var w = workout(OWNER_ID, WorkoutType.SHARED, WorkoutStatus.READY);
        visible(w);
        assertError(() -> service.delete(WORKOUT_ID, user(OWNER_ID, UserRole.ATHLETE), false),
                HttpStatus.CONFLICT, "SHARED_DELETE_CONFIRM_REQUIRED");
        assertRefreshCalled(w);
        verify(workoutRepository, never()).delete(any());
    }

    @Test
    void sharedWithConfirmationDeletes() {
        var w = workout(OWNER_ID, WorkoutType.SHARED, WorkoutStatus.READY);
        visible(w);
        assertThatCode(() -> service.delete(WORKOUT_ID, user(OWNER_ID, UserRole.ATHLETE), true))
                .doesNotThrowAnyException();
        assertRefreshCalled(w);
        verify(workoutRepository).delete(w);
    }

    @Test
    void startedSharedRejectedByStatusEvenWithoutFlag() {
        var w = workout(OWNER_ID, WorkoutType.SHARED, WorkoutStatus.IN_PROGRESS);
        visible(w);
        assertError(() -> service.delete(WORKOUT_ID, user(OWNER_ID, UserRole.ATHLETE), false),
                HttpStatus.CONFLICT, "WORKOUT_NOT_DELETABLE");
        assertRefreshCalled(w);
        verify(workoutRepository, never()).delete(any());
    }

    @Test
    void confirmationDoesNotBypassStatus() {
        var w = workout(OWNER_ID, WorkoutType.SHARED, WorkoutStatus.IN_PROGRESS);
        visible(w);
        assertError(() -> service.delete(WORKOUT_ID, user(OWNER_ID, UserRole.ATHLETE), true),
                HttpStatus.CONFLICT, "WORKOUT_NOT_DELETABLE");
        assertRefreshCalled(w);
        verify(workoutRepository, never()).delete(any());
    }

    @Test
    void invisibleWorkoutReturns404WithoutLeaking() {
        when(workoutRepository.findAccessibleById(any(), any(), any())).thenReturn(Optional.empty());
        assertError(() -> service.delete(WORKOUT_ID, user(OTHER_ID, UserRole.ATHLETE), true),
                HttpStatus.NOT_FOUND, "WORKOUT_NOT_FOUND");
        verify(entityManager, never()).refresh(any(), any(LockModeType.class));
        verify(workoutRepository, never()).delete(any());
    }

    @Test
    void repeatDeletionIsSafe() {
        var w = workout(OWNER_ID, WorkoutType.OWN, WorkoutStatus.READY);
        when(workoutRepository.findAccessibleById(any(), any(), any()))
                .thenReturn(Optional.of(w)).thenReturn(Optional.empty());

        assertThatCode(() -> service.delete(WORKOUT_ID, user(OWNER_ID, UserRole.ATHLETE), false))
                .doesNotThrowAnyException();
        assertError(() -> service.delete(WORKOUT_ID, user(OWNER_ID, UserRole.ATHLETE), false),
                HttpStatus.NOT_FOUND, "WORKOUT_NOT_FOUND");
        verify(entityManager, times(1)).refresh(eq(w), eq(LockModeType.PESSIMISTIC_WRITE));
        verify(workoutRepository, times(1)).delete(w);
    }

    @Test
    void concurrentRemovalAfterVisibilityReturns404() {
        var w = workout(OWNER_ID, WorkoutType.OWN, WorkoutStatus.READY);
        visible(w);
        doThrow(new EntityNotFoundException())
                .when(entityManager).refresh(any(Workout.class), eq(LockModeType.PESSIMISTIC_WRITE));

        assertError(() -> service.delete(WORKOUT_ID, user(OWNER_ID, UserRole.ATHLETE), false),
                HttpStatus.NOT_FOUND, "WORKOUT_NOT_FOUND");
        verify(workoutRepository, never()).delete(any());
    }
}
