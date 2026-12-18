package ru.nsu.crossfitbuddy.core.controller;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class Paths {
    // workouts
    public static final String WORKOUTS = "/v1/workouts";
    public static final String WORKOUTS_BY_ID = "/{id}";
    public static final String WORKOUTS_BY_ID_EDIT = "/{id}/edit";
    public static final String WORKOUTS_COPY = "/copy";
    public static final String WORKOUTS_EXECUTION = "/execution";

    // trainers and subscriptions
    public static final String TRAINERS = "/v1/trainers";
    public static final String TRAINERS_BY_ID_SUBSCRIPTIONS = "/{trainerId}/subscriptions";
    public static final String TRAINER_SUBSCRIPTIONS = "/v1/trainer-subscriptions";
    public static final String TRAINER_SUBSCRIPTIONS_INCOMING = "/incoming";
    public static final String TRAINER_SUBSCRIPTIONS_ACTIVE = "/active";
    public static final String TRAINER_SUBSCRIPTIONS_BY_ID = "/{subscriptionId}";
    public static final String TRAINER_SUBSCRIPTIONS_ACCEPT =
        TRAINER_SUBSCRIPTIONS_BY_ID + "/accept";
    public static final String TRAINER_SUBSCRIPTIONS_REJECT =
        TRAINER_SUBSCRIPTIONS_BY_ID + "/reject";

    public static final String WORKOUT_RESULT = "/result/{resultId}";
    public static final String WORKOUT_RESULT_STAGE_COMPLETE = WORKOUT_RESULT + "/stages/complete";
    public static final String WORKOUT_RESULT_COMPLETE = WORKOUT_RESULT + "/complete";

    // complex
    public static final String COMPLEX = "/v1/complex";
    public static final String COMPLEX_FORMATS = "/formats";
    public static final String COMPLEX_FORMATS_BY_TYPE = "/{type}";

    // auth
    public static final String AUTH = "/v1/auth";
    public static final String AUTH_LOGIN = "/login";
    public static final String AUTH_REGISTER = "/register";
    public static final String AUTH_ME = "/me";
    public static final String AUTH_ME_ROLES = AUTH_ME + "/roles";
    public static final String AUTH_ACTIVE_ROLE = "/active-role";
    public static final String AUTH_EMAIL_CONFIRM = "/email/confirm";
    public static final String AUTH_EMAIL_RESEND = "/email/resend";
    public static final String AUTH_PASSWORD_RECOVERY_REQUEST = "/password/request";
    public static final String AUTH_PASSWORD_RECOVERY_CONFIRM = "/password/confirm";

  // files
    public static final String FILES = "/v1/files";
    public static final String FILES_UPPLOAD = "/upload-url";
    public static final String FILES_DOWNLOAD = "/{fileId}/download-url";

    // profile
    public static final String PROFILE = "/v1/users/me";

    // avatar
    public static final String AVATAR = "/v1/users/me/avatar";

    // email (тестовый)
    public static final String EMAIL = "/send-email";

   
    public static final String GENERAL_EXERCISES = "v1/general-exercises";
    public static final String GENERAL_EXERCISES_SET = "/set";
    public static final String GENERAL_EXERCISES_UPDATE = "/update";
    public static final String GENERAL_EXERCISES_GET_EQUIPMENTS = "/get/equipments";
    public static final String GENERAL_EXERCISES_GET_METRICS = "/get/metrics";
    public static final String GENERAL_EXERCISES_GET_EXERCISES = "/get/all-exercises";
    public static final String GENERAL_EXERCISES_CATALOG = "/catalog";
    public static final String GENERAL_EXERCISES_DETAILS = "/{id}";
    public static final String GENERAL_EXERCISES_EQUIPMENT_BY_ID = "get/equipment/{id}";
    public static final String GENERAL_EXERCISES_CREATE_EQUIPMENT_VALUE = "set/exercise-values";

}
