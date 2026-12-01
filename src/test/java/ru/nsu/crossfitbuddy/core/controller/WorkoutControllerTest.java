package ru.nsu.crossfitbuddy.core.controller;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ru.nsu.crossfitbuddy.core.entity.CurrentUser;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.exception.ApiException;
import ru.nsu.crossfitbuddy.core.exception.SecurityErrorHandler;
import ru.nsu.crossfitbuddy.core.repository.UserAccountRepository;
import ru.nsu.crossfitbuddy.core.service.JwtService;
import ru.nsu.crossfitbuddy.core.service.WorkoutCopyService;
import ru.nsu.crossfitbuddy.core.service.WorkoutCreationService;
import ru.nsu.crossfitbuddy.core.service.WorkoutService;

import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(WorkoutController.class)
@AutoConfigureMockMvc(addFilters = false)
class WorkoutControllerTest {

    private static final String URL = Paths.WORKOUTS + Paths.WORKOUTS_BY_ID;
    
    private static final UUID WORKOUT_ID = UUID.randomUUID();

    private static final UUID USER_ID = UUID.randomUUID();

    @Autowired
    MockMvc mvc;

    @MockitoBean
    WorkoutService workoutService;

    @MockitoBean
    WorkoutCreationService workoutCreationService;

    @MockitoBean
    JwtService jwtService;

    @MockitoBean
    UserAccountRepository userAccountRepository;

    @MockitoBean
    SecurityErrorHandler securityErrorHandler;

    @MockitoBean
    WorkoutCopyService workoutCopyService;

    CurrentUser principal;

    @BeforeEach
    void setUp() {
        principal = new CurrentUser(USER_ID, "u@x.io", UserRole.ATHLETE.name());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ATHLETE"))));
    }

    @AfterEach
    void tearDown() {
        verifyNoMoreInteractions(
                workoutService,
                workoutCreationService,
                jwtService,
                userAccountRepository,
                securityErrorHandler,
                workoutCopyService
        );
        SecurityContextHolder.clearContext();
    }

    @Test
    void deleteReturns204AndDelegatesWithDefaultFlag() throws Exception {
        mvc.perform(delete(URL, WORKOUT_ID)).andExpect(status().isNoContent());

        verify(workoutService).delete(WORKOUT_ID, principal,false);
    }

    @Test
    void deleteBindsConfirmTrue() throws Exception {
        boolean confirmSharedDeletion = true;

        mvc.perform(delete(URL, WORKOUT_ID).param("confirmSharedDeletion", String.valueOf(confirmSharedDeletion)))
                .andExpect(status().isNoContent());

        verify(workoutService).delete(WORKOUT_ID, principal, confirmSharedDeletion);
    }

    @Test
    void deleteBindsExplicitFalse() throws Exception {
        boolean confirmSharedDeletion = false;

        mvc.perform(delete(URL, WORKOUT_ID).param("confirmSharedDeletion", String.valueOf(confirmSharedDeletion)))
                .andExpect(status().isNoContent());

        verify(workoutService).delete(WORKOUT_ID, principal, confirmSharedDeletion);
    }

    @Test
    void notFoundMapsTo404() throws Exception {
        boolean confirmSharedDeletion = false;

        doThrow(new ApiException(HttpStatus.NOT_FOUND, "WORKOUT_NOT_FOUND", "Workout not found"))
                .when(workoutService).delete(WORKOUT_ID, principal, confirmSharedDeletion);

        mvc.perform(delete(URL, WORKOUT_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("WORKOUT_NOT_FOUND"));

        verify(workoutService).delete(WORKOUT_ID, principal, confirmSharedDeletion);
    }

    @Test
    void forbiddenMapsTo403() throws Exception {
        boolean confirmSharedDeletion = false;

        doThrow(new ApiException(HttpStatus.FORBIDDEN, "WORKOUT_DELETE_FORBIDDEN", "No rights"))
                .when(workoutService).delete(WORKOUT_ID, principal, confirmSharedDeletion);

        mvc.perform(delete(URL, WORKOUT_ID))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("WORKOUT_DELETE_FORBIDDEN"));

        verify(workoutService).delete(WORKOUT_ID, principal, confirmSharedDeletion);
    }

    @Test
    void notDeletableMapsTo409() throws Exception {
        boolean confirmSharedDeletion = false;

        doThrow(new ApiException(HttpStatus.CONFLICT, "WORKOUT_NOT_DELETABLE", "Started"))
                .when(workoutService).delete(WORKOUT_ID, principal, confirmSharedDeletion);
        mvc.perform(delete(URL, WORKOUT_ID))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("WORKOUT_NOT_DELETABLE"));

        verify(workoutService).delete(WORKOUT_ID, principal, confirmSharedDeletion);
    }

    @Test
    void sharedConfirmRequiredMapsTo409() throws Exception {
        boolean confirmSharedDeletion = false;

        doThrow(new ApiException(HttpStatus.CONFLICT, "SHARED_DELETE_CONFIRM_REQUIRED", "Confirm"))
                .when(workoutService).delete(WORKOUT_ID, principal, confirmSharedDeletion);
        mvc.perform(delete(URL, WORKOUT_ID))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SHARED_DELETE_CONFIRM_REQUIRED"));

        verify(workoutService).delete(WORKOUT_ID, principal, confirmSharedDeletion);
    }

    @Test
    void invalidUuidMapsTo400() throws Exception {
        mvc.perform(delete(URL, "not-a-uuid")).andExpect(status().isBadRequest());
    }
}