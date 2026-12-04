package ru.nsu.crossfitbuddy.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import ru.nsu.crossfitbuddy.core.controller.Paths;
import ru.nsu.crossfitbuddy.core.entity.AthleteProfile;
import ru.nsu.crossfitbuddy.core.entity.TrainerProfile;
import ru.nsu.crossfitbuddy.core.entity.UserAccount;
import ru.nsu.crossfitbuddy.core.entity.UserProfile;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.repository.AthleteProfileRepository;
import ru.nsu.crossfitbuddy.core.repository.TrainerProfileRepository;
import ru.nsu.crossfitbuddy.core.repository.UserAccountRepository;
import ru.nsu.crossfitbuddy.core.repository.UserProfileRepository;
import ru.nsu.crossfitbuddy.core.service.JwtService;

import java.util.Arrays;
import java.util.HashSet;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TrainerSubscriptionIntegrationTest extends AbstractIntegrationTest {
    @Autowired
    UserAccountRepository accountRepository;

    @Autowired
    UserProfileRepository profileRepository;

    @Autowired
    AthleteProfileRepository athleteProfileRepository;

    @Autowired
    TrainerProfileRepository trainerProfileRepository;

    @Autowired
    JwtService jwt;

    @Autowired
    ObjectMapper json;

    @Autowired
    JdbcTemplate database;

    @Test
    @DisplayName(
        "Поиск находит активных тренеров "
            + "по имени и описанию"
    )
    void searchesTrainersByNameAndDescription() throws Exception {
        var athlete = account("Алексей", "Атлетов", null, true, UserRole.ATHLETE);
        var byName = account(
            "Мария",
            "Сильная",
            "Тяжёлая атлетика",
            true,
            UserRole.TRAINER
        );
        var byDescription = account(
            "Ирина",
            "Петрова",
            "Функциональный тренинг",
            true,
            UserRole.TRAINER
        );
        account(
            "Мария",
            "Скрытая",
            "Функциональный тренинг",
            false,
            UserRole.TRAINER
        );
        account(
            "Мария",
            "Не тренер",
            "Функциональный тренинг",
            true,
            UserRole.ATHLETE
        );

        search(athlete, "мАрИя")
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
            .andExpect(jsonPath("totalElements").value(1))
            .andExpect(jsonPath("items[0].id").value(byName.id().toString()))
            .andExpect(jsonPath("items[0].displayName").value("Мария Сильная"))
            .andExpect(jsonPath("items[0].description").value("Тяжёлая атлетика"))
            .andExpect(jsonPath("items[0].subscriptionId").doesNotExist())
            .andExpect(jsonPath("items[0].subscriptionStatus").doesNotExist());

        search(athlete, "функциональный")
            .andExpect(status().isOk())
            .andExpect(jsonPath("totalElements").value(1))
            .andExpect(jsonPath("items[0].id").value(byDescription.id().toString()));
    }

    @Test
    @DisplayName(
        "Запрос проходит полный жизненный цикл "
            + "и соблюдает правила повторной отправки"
    )
    void handlesSubscriptionLifecycleAndRepeatRules() throws Exception {
        var athlete = account(
            "Анна",
            "Атлетова",
            "Описание атлета",
            true,
            UserRole.ATHLETE
        );
        var trainer = account(
            "Тимур",
            "Тренеров",
            "Описание тренера",
            true,
            UserRole.TRAINER
        );

        var created = request(athlete, trainer.id())
            .andExpect(status().isCreated())
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
            .andExpect(jsonPath("status").value("PENDING"))
            .andExpect(jsonPath("athlete.id").value(athlete.id().toString()))
            .andExpect(jsonPath("trainer.id").value(trainer.id().toString()))
            .andExpect(jsonPath("createdAt").isNotEmpty())
            .andExpect(jsonPath("updatedAt").isNotEmpty())
            .andReturn();
        UUID subscriptionId = UUID.fromString(
            json.readTree(created.getResponse().getContentAsString()).get("id").asText());

        request(athlete, trainer.id())
            .andExpect(status().isConflict())
            .andExpect(jsonPath("code").value("SUBSCRIPTION_ALREADY_PENDING"));

        mvc.perform(get(Paths.TRAINER_SUBSCRIPTIONS + Paths.TRAINER_SUBSCRIPTIONS_INCOMING)
                .header(HttpHeaders.AUTHORIZATION, token(trainer, UserRole.TRAINER)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("totalElements").value(1))
            .andExpect(jsonPath("items[0].id").value(subscriptionId.toString()))
            .andExpect(jsonPath("items[0].athlete.displayName").value("Анна Атлетова"));

        action(trainer, subscriptionId, Paths.TRAINER_SUBSCRIPTIONS_ACCEPT)
            .andExpect(status().isOk())
            .andExpect(jsonPath("status").value("ACTIVE"));
        action(trainer, subscriptionId, Paths.TRAINER_SUBSCRIPTIONS_ACCEPT)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("code").value("SUBSCRIPTION_NOT_PENDING"));

        mvc.perform(get(Paths.TRAINER_SUBSCRIPTIONS + Paths.TRAINER_SUBSCRIPTIONS_ACTIVE)
                .header(HttpHeaders.AUTHORIZATION, token(trainer, UserRole.TRAINER)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("totalElements").value(1))
            .andExpect(jsonPath("items[0].status").value("ACTIVE"));
        request(athlete, trainer.id())
            .andExpect(status().isConflict())
            .andExpect(jsonPath("code").value("SUBSCRIPTION_ALREADY_ACTIVE"));

        var searchResult = search(athlete, "Тимур")
            .andExpect(status().isOk())
            .andExpect(jsonPath("items[0].subscriptionId").value(subscriptionId.toString()))
            .andExpect(jsonPath("items[0].subscriptionStatus").value("ACTIVE"))
            .andReturn();
        UUID restoredSubscriptionId = UUID.fromString(
            json.readTree(searchResult.getResponse().getContentAsString())
                .path("items")
                .get(0)
                .path("subscriptionId")
                .asText()
        );

        terminate(athlete, UserRole.ATHLETE, restoredSubscriptionId)
            .andExpect(status().isNoContent());
        terminate(athlete, UserRole.ATHLETE, subscriptionId)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("code").value("SUBSCRIPTION_NOT_ACTIVE"));

        request(athlete, trainer.id())
            .andExpect(status().isCreated())
            .andExpect(jsonPath("id").value(subscriptionId.toString()))
            .andExpect(jsonPath("status").value("PENDING"));
        action(trainer, subscriptionId, Paths.TRAINER_SUBSCRIPTIONS_REJECT)
            .andExpect(status().isOk())
            .andExpect(jsonPath("status").value("REJECTED"));
        request(athlete, trainer.id())
            .andExpect(status().isCreated())
            .andExpect(jsonPath("id").value(subscriptionId.toString()))
            .andExpect(jsonPath("status").value("PENDING"));

        search(athlete, "Тимур")
            .andExpect(jsonPath("items[0].subscriptionId").value(subscriptionId.toString()))
            .andExpect(jsonPath("items[0].subscriptionStatus").value("PENDING"));
    }

    @Test
    @DisplayName(
        "Аккаунт с двумя ролями подписывается "
            + "на собственный профиль после смены роли"
    )
    void supportsSelfSubscriptionForDualRoleAccount() throws Exception {
        var user = account(
            "Саша",
            "Две роли",
            "Тренерский профиль",
            true,
            UserRole.ATHLETE,
            UserRole.TRAINER
        );

        search(user, "Саша")
            .andExpect(status().isOk())
            .andExpect(jsonPath("items[0].id").value(user.id().toString()));
        var result = request(user, user.id())
            .andExpect(status().isCreated())
            .andExpect(jsonPath("athlete.id").value(user.id().toString()))
            .andExpect(jsonPath("trainer.id").value(user.id().toString()))
            .andReturn();
        UUID subscriptionId = UUID.fromString(
            json.readTree(result.getResponse().getContentAsString()).get("id").asText());

        mvc.perform(patch(Paths.TRAINER_SUBSCRIPTIONS + Paths.TRAINER_SUBSCRIPTIONS_ACCEPT,
                subscriptionId)
                .header(HttpHeaders.AUTHORIZATION, token(user, UserRole.ATHLETE)))
            .andExpect(status().isForbidden());
        action(user, subscriptionId, Paths.TRAINER_SUBSCRIPTIONS_ACCEPT)
            .andExpect(status().isOk())
            .andExpect(jsonPath("status").value("ACTIVE"));
        terminate(user, UserRole.TRAINER, subscriptionId)
            .andExpect(status().isNoContent());
        request(user, user.id())
            .andExpect(status().isCreated())
            .andExpect(jsonPath("status").value("PENDING"));

        assertThat(database.queryForObject(
            """
                select count(*)
                from trainer_subscription
                where athlete_id = ? and trainer_id = ?
                """,
            Long.class,
            user.id(),
            user.id()
        )).isEqualTo(1);
    }

    @Test
    @DisplayName(
        "Операции защищены активной ролью "
            + "и участниками подписки"
    )
    void enforcesActiveRoleAndOwnership() throws Exception {
        var athlete = account("Атлет", "Первый", null, true, UserRole.ATHLETE);
        var anotherAthlete = account("Атлет", "Второй", null, true, UserRole.ATHLETE);
        var trainer = account("Тренер", "Первый", null, true, UserRole.TRAINER);
        var anotherTrainer = account("Тренер", "Второй", null, true, UserRole.TRAINER);
        var request = request(athlete, trainer.id())
            .andExpect(status().isCreated())
            .andReturn();
        UUID subscriptionId = UUID.fromString(
            json.readTree(request.getResponse().getContentAsString()).get("id").asText());

        mvc.perform(get(Paths.TRAINERS)
                .header(HttpHeaders.AUTHORIZATION, token(trainer, UserRole.TRAINER)))
            .andExpect(status().isForbidden());
        mvc.perform(get(Paths.TRAINER_SUBSCRIPTIONS + Paths.TRAINER_SUBSCRIPTIONS_INCOMING)
                .header(HttpHeaders.AUTHORIZATION, token(athlete, UserRole.ATHLETE)))
            .andExpect(status().isForbidden());
        mvc.perform(post(Paths.TRAINERS + Paths.TRAINERS_BY_ID_SUBSCRIPTIONS, trainer.id())
                .header(HttpHeaders.AUTHORIZATION, token(trainer, UserRole.TRAINER)))
            .andExpect(status().isForbidden());
        action(anotherTrainer, subscriptionId, Paths.TRAINER_SUBSCRIPTIONS_ACCEPT)
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("code").value("SUBSCRIPTION_NOT_FOUND"));

        action(trainer, subscriptionId, Paths.TRAINER_SUBSCRIPTIONS_ACCEPT)
            .andExpect(status().isOk());
        terminate(anotherAthlete, UserRole.ATHLETE, subscriptionId)
            .andExpect(status().isNotFound());
        terminate(anotherTrainer, UserRole.TRAINER, subscriptionId)
            .andExpect(status().isNotFound());

        mvc.perform(get(Paths.TRAINERS).param("size", "0")
                .header(HttpHeaders.AUTHORIZATION, token(athlete, UserRole.ATHLETE)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("code").value("VALIDATION_ERROR"));
    }

    private ResultActions search(AccountFixture athlete, String query) throws Exception {
        return mvc.perform(get(Paths.TRAINERS)
            .param("q", query)
            .header(HttpHeaders.AUTHORIZATION, token(athlete, UserRole.ATHLETE)));
    }

    private ResultActions request(AccountFixture athlete, UUID trainerId) throws Exception {
        return mvc.perform(post(Paths.TRAINERS + Paths.TRAINERS_BY_ID_SUBSCRIPTIONS, trainerId)
            .header(HttpHeaders.AUTHORIZATION, token(athlete, UserRole.ATHLETE)));
    }

    private ResultActions action(
        AccountFixture trainer,
        UUID subscriptionId,
        String path
    ) throws Exception {
        return mvc.perform(patch(Paths.TRAINER_SUBSCRIPTIONS + path, subscriptionId)
            .header(HttpHeaders.AUTHORIZATION, token(trainer, UserRole.TRAINER)));
    }

    private ResultActions terminate(AccountFixture account, UserRole role, UUID subscriptionId)
        throws Exception {
        return mvc.perform(delete(Paths.TRAINER_SUBSCRIPTIONS + Paths.TRAINER_SUBSCRIPTIONS_BY_ID,
                subscriptionId)
            .header(HttpHeaders.AUTHORIZATION, token(account, role)));
    }

    private String token(AccountFixture account, UserRole role) {
        return "Bearer " + jwt.issue(account.account(), role).value();
    }

    private AccountFixture account(
        String firstName,
        String lastName,
        String description,
        boolean enabled,
        UserRole... roles
    ) {
        var account = UserAccount.builder()
            .email(UUID.randomUUID() + "@example.com")
            .passwordHash("test-only")
            .enabled(enabled)
            .activeRole(roles[0])
            .roles(new HashSet<>(Arrays.asList(roles)))
            .build();
        accountRepository.saveAndFlush(account);

        var profile = UserProfile.create(account, firstName, lastName);
        profile.updateDetails(firstName, lastName, null, null, null, description, null);
        profileRepository.save(profile);
        for (var role : roles) {
            if (role == UserRole.ATHLETE) {
                athleteProfileRepository.save(AthleteProfile.create(account));
            } else if (role == UserRole.TRAINER) {
                trainerProfileRepository.save(TrainerProfile.create(account));
            }
        }
        accountRepository.flush();
        return new AccountFixture(account.getId(), account);
    }

    private record AccountFixture(UUID id, UserAccount account) {
    }
}
