package ru.nsu.crossfitbuddy.core.workout;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ru.nsu.crossfitbuddy.core.dto.response.WorkoutActions;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.entity.Workout;
import ru.nsu.crossfitbuddy.core.entity.WorkoutStatus;
import ru.nsu.crossfitbuddy.core.entity.WorkoutType;
import ru.nsu.crossfitbuddy.core.service.WorkoutPolicy;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class WorkoutPolicyActionsTest {
    @ParameterizedTest
    @CsvSource({
            "ATHLETE,OWN,READY,true,true,true",
            "ATHLETE,SHARED,READY,true,true,true",
            "ATHLETE,OWN,DRAFT,true,false,true",
            "ATHLETE,SHARED,DRAFT,true,false,true",
            "ATHLETE,ASSIGNED,READY,true,false,false",
            "ATHLETE,SHARED,READY,false,false,false",
            "ATHLETE,OWN,READY,false,false,false",
            "ATHLETE,OWN,IN_PROGRESS,true,false,false",
            "ATHLETE,SHARED,COMPLETED,true,false,false",
            "ATHLETE,OWN,CANCELLED,true,false,false",
            "TRAINER,OWN,READY,true,false,true",
            "ADMIN,OWN,READY,true,false,true"
    })
    void actionsRespectOwnerTypeStatusAndActiveRole(UserRole role, WorkoutType type, WorkoutStatus status,
                                                   boolean owner, boolean canEdit, boolean canDelete) {
        UUID userId = UUID.randomUUID();
        var workout = Workout.builder().createdBy(owner ? userId : UUID.randomUUID()).type(type).status(status).build();
        assertThat(new WorkoutPolicy().actionsFor(workout, userId, role))
                .isEqualTo(new WorkoutActions(canEdit, canDelete));
    }
}
