package ru.nsu.crossfitbuddy.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import ru.nsu.crossfitbuddy.core.controller.Paths;
import ru.nsu.crossfitbuddy.core.entity.AthleteProfile;
import ru.nsu.crossfitbuddy.core.entity.TrainerProfile;
import ru.nsu.crossfitbuddy.core.entity.UserAccount;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.repository.AthleteProfileRepository;
import ru.nsu.crossfitbuddy.core.repository.TrainerProfileRepository;
import ru.nsu.crossfitbuddy.core.repository.UserAccountRepository;
import ru.nsu.crossfitbuddy.core.service.JwtService;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

class SecondRoleIntegrationTest extends AbstractIntegrationTest {
    private static final String ENDPOINT = "/api" + Paths.AUTH + Paths.AUTH_ME_ROLES;

    @Autowired private UserAccountRepository accounts;
    @Autowired private AthleteProfileRepository athletes;
    @Autowired private TrainerProfileRepository trainers;
    @Autowired private JwtService jwt;
    @Autowired private EntityManager entityManager;
    @Autowired private PlatformTransactionManager transactionManager;

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"ATHLETE", "TRAINER"})
    @DisplayName("Добавляет вторую роль и сохраняет активную")
    void addsMissingRoleAndPreservesProfileOnRetry(UserRole activeRole) throws Exception {
        var account = account(activeRole);
        var id = account.getId();
        if (activeRole == UserRole.ATHLETE) {
            athletes.save(AthleteProfile.create(account));
        } else {
            trainers.save(TrainerProfile.create(account));
        }
        var token = jwt.issue(account, activeRole).value();
        flushAndClear();

        addSecondRole(token, activeRole);
        flushAndClear();

        assertThat(athletes.existsById(id)).isTrue();
        assertThat(trainers.existsById(id)).isTrue();
        var athlete = athletes.findById(id).orElseThrow();
        var trainer = trainers.findById(id).orElseThrow();
        athlete.updateMeasurements(175, null);
        trainer.updateDetails("Силовая подготовка", 3, null);
        flushAndClear();

        addSecondRole(token, activeRole);
        flushAndClear();

        var updated = accounts.findById(id).orElseThrow();
        assertThat(updated.getRoles()).containsExactlyInAnyOrder(UserRole.ATHLETE, UserRole.TRAINER);
        assertThat(updated.getActiveRole()).isEqualTo(activeRole);
        assertThat(athletes.findById(id).orElseThrow().getHeightCm()).isEqualTo(175);
        assertThat(trainers.findById(id).orElseThrow().getExperienceYears()).isEqualTo(3);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("Одновременные запросы добавляют один профиль")
    void addsSecondRoleFromConcurrentRequests() throws Exception {
        var transaction = new TransactionTemplate(transactionManager);
        var account = transaction.execute(status -> {
            var athlete = account(UserRole.ATHLETE);
            athletes.save(AthleteProfile.create(athlete));
            return athlete;
        });

        try (var executor = Executors.newFixedThreadPool(2)) {
            var token = jwt.issue(account, UserRole.ATHLETE).value();
            var start = new CyclicBarrier(2);
            var first = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                addSecondRole(token, UserRole.ATHLETE);
                return null;
            });
            var second = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                addSecondRole(token, UserRole.ATHLETE);
                return null;
            });

            first.get(15, TimeUnit.SECONDS);
            second.get(15, TimeUnit.SECONDS);

            var updated = accounts.findById(account.getId()).orElseThrow();
            assertThat(updated.getRoles()).containsExactlyInAnyOrder(UserRole.ATHLETE, UserRole.TRAINER);
            assertThat(updated.getActiveRole()).isEqualTo(UserRole.ATHLETE);
            assertThat(trainers.existsById(account.getId())).isTrue();
        } finally {
            transaction.executeWithoutResult(status -> {
                trainers.deleteById(account.getId());
                athletes.deleteById(account.getId());
                accounts.deleteById(account.getId());
            });
        }
    }

    @Test
    @DisplayName("Запрещает добавление роли администратору")
    void rejectsAdmin() throws Exception {
        var admin = account(UserRole.ADMIN);
        var token = jwt.issue(admin, UserRole.ADMIN).value();
        flushAndClear();

        mvc.perform(post(ENDPOINT).contextPath("/api")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());

        assertThat(accounts.findById(admin.getId()).orElseThrow().getRoles()).containsExactly(UserRole.ADMIN);
        assertThat(athletes.existsById(admin.getId())).isFalse();
        assertThat(trainers.existsById(admin.getId())).isFalse();
    }

    @Test
    @DisplayName("Требует авторизацию")
    void rejectsAnonymousUser() throws Exception {
        mvc.perform(post(ENDPOINT).contextPath("/api")).andExpect(status().isUnauthorized());
    }

    private void addSecondRole(String token, UserRole activeRole) throws Exception {
        mvc.perform(post(ENDPOINT).contextPath("/api")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("roles", containsInAnyOrder("ATHLETE", "TRAINER")))
                .andExpect(jsonPath("activeRole").value(activeRole.name()));
    }

    private UserAccount account(UserRole role) {
        return accounts.save(UserAccount.builder()
                .email(UUID.randomUUID() + "@example.com")
                .passwordHash("test-only")
                .enabled(true)
                .roles(Set.of(role))
                .activeRole(role)
                .build());
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
