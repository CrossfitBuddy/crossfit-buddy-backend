package ru.nsu.crossfitbuddy.core.workout;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import ru.nsu.crossfitbuddy.core.dto.workout.OwnWorkoutRequest;
import ru.nsu.crossfitbuddy.core.dto.workout.WorkoutResponse;
import ru.nsu.crossfitbuddy.core.entity.CurrentUser;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.entity.Workout;
import ru.nsu.crossfitbuddy.core.entity.WorkoutStatus;
import ru.nsu.crossfitbuddy.core.entity.WorkoutType;
import ru.nsu.crossfitbuddy.core.exception.ApiException;
import ru.nsu.crossfitbuddy.core.mapper.WorkoutCreationMapper;
import ru.nsu.crossfitbuddy.core.repository.WorkoutCreationRepository;
import ru.nsu.crossfitbuddy.core.repository.WorkoutRepository;
import ru.nsu.crossfitbuddy.core.service.WorkoutCreationService;
import ru.nsu.crossfitbuddy.core.service.WorkoutPolicy;

import java.util.Collections;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkoutServiceModificationTest {

    @Mock
    private WorkoutRepository workoutRepository;

    @Mock
    private WorkoutCreationRepository creationRepository;

    @Mock
    private WorkoutPolicy policy;

    @Mock
    private WorkoutCreationMapper mapper;

    @Mock
    private EntityManager entityManager;

    @InjectMocks
    private WorkoutCreationService creationService;

    private CurrentUser currentUser;
    private Workout ownedWorkout;
    private Workout assignedWorkout;

    @AfterEach
    void tearDown() {
        verifyNoMoreInteractions(
                workoutRepository,
                creationRepository,
                policy,
                mapper,
                entityManager
        );
    }

    @BeforeEach
    void setUp() {
        currentUser = new CurrentUser(UUID.randomUUID(), "u@x.io", UserRole.ATHLETE.name());

        ownedWorkout = new Workout();
        ownedWorkout.setId(UUID.randomUUID());
        ownedWorkout.setCreatedBy(currentUser.id());
        ownedWorkout.setType(WorkoutType.OWN);
        ownedWorkout.setStatus(WorkoutStatus.DRAFT);

        assignedWorkout = new Workout();
        assignedWorkout.setId(UUID.randomUUID());
        assignedWorkout.setCreatedBy(UUID.randomUUID()); // чужая
        assignedWorkout.setType(WorkoutType.ASSIGNED);
        assignedWorkout.setStatus(WorkoutStatus.DRAFT);
    }

    @Test
    void update_ShouldModifyFields_WhenValidOwnWorkout() {
        UUID id = ownedWorkout.getId();
        OwnWorkoutRequest request = mock(OwnWorkoutRequest.class);
        when(request.stages()).thenReturn(Collections.emptyList());

        when(workoutRepository.findAccessibleById(id, currentUser.id(), UserRole.ATHLETE))
                .thenReturn(Optional.of(ownedWorkout));

        when(mapper.toResponse(any(Workout.class))).thenReturn(mock(WorkoutResponse.class));

        WorkoutResponse result = creationService.update(id, currentUser, request);

        assertNotNull(result);
        verify(creationRepository).lockStages(any());
        verify(creationRepository).lockFormats(any());
        verify(creationRepository).lockAvailableExercises(any(), any());
        verify(policy).requireWorkoutModification(currentUser, ownedWorkout);
        verify(entityManager).refresh(ownedWorkout, LockModeType.PESSIMISTIC_WRITE);
        verify(entityManager, times(2)).flush();
        verify(mapper).updateEntity(eq(ownedWorkout), eq(request), any(), any(), any());
    }

    @Test
    void update_ShouldThrowConflict_WhenWorkoutIsInProgress() {
        ownedWorkout.setStatus(WorkoutStatus.IN_PROGRESS);
        when(workoutRepository.findAccessibleById(ownedWorkout.getId(), currentUser.id(), UserRole.ATHLETE))
                .thenReturn(Optional.of(ownedWorkout));

        OwnWorkoutRequest request = mock(OwnWorkoutRequest.class);

        ApiException ex = assertThrows(ApiException.class,
                () -> creationService.update(ownedWorkout.getId(), currentUser, request));

        assertEquals(HttpStatus.CONFLICT, ex.status());
        assertEquals("WORKOUT_NOT_EDITABLE", ex.code());

        verify(policy).requireWorkoutModification(currentUser, ownedWorkout);
        verify(entityManager).refresh(ownedWorkout, LockModeType.PESSIMISTIC_WRITE);
    }

    @Test
    void update_ShouldThrowForbidden_WhenAssignedWorkout() {
        when(workoutRepository.findAccessibleById(assignedWorkout.getId(), currentUser.id(), UserRole.ATHLETE))
                .thenReturn(Optional.of(assignedWorkout));

        doThrow(new ApiException(HttpStatus.FORBIDDEN, "WORKOUT_MODIFICATION_FORBIDDEN", "Only the creator can modify an OWN or SHARED workout."))
                .when(policy).requireWorkoutModification(currentUser, assignedWorkout);

        OwnWorkoutRequest request = mock(OwnWorkoutRequest.class);

        ApiException ex = assertThrows(ApiException.class,
                () -> creationService.update(assignedWorkout.getId(), currentUser, request));

        assertEquals(HttpStatus.FORBIDDEN, ex.status());

        verify(entityManager).refresh(assignedWorkout, LockModeType.PESSIMISTIC_WRITE);
    }
}