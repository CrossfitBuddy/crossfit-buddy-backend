package ru.nsu.crossfitbuddy.core.service;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.transaction.TestTransaction;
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

import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MinIOContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.utility.DockerImageName;
import ru.nsu.crossfitbuddy.core.repository.UserProfileRepository;
import ru.nsu.crossfitbuddy.integration.AbstractIntegrationTest;

import javax.imageio.ImageIO;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

class ProfileIntegrationTest extends AbstractIntegrationTest {
    @Container
    static MinIOContainer minio = new MinIOContainer(
            DockerImageName.parse("pgsty/minio:latest").asCompatibleSubstituteFor("minio/minio"));

    @DynamicPropertySource
    static void configureMinioProperties(DynamicPropertyRegistry registry) {
        registry.add("app.minio.url", minio::getS3URL);
        registry.add("app.minio.access-key", minio::getUserName);
        registry.add("app.minio.secret-key", minio::getPassword);
        registry.add("app.minio.bucket-name", () -> "test-bucket");
    }

    @Autowired
    JdbcTemplate database;

    @Autowired
    UserAccountRepository userAccountRepository;

    @Autowired
    AthleteProfileRepository athleteProfileRepository;

    @Autowired
    UserProfileRepository userProfileRepository;

    @Autowired
    TrainerProfileRepository trainerProfileRepository;

    @Autowired
    JwtService jwt;

    @Autowired
    ObjectMapper json;

    @Autowired
    private MinioClient minioClient;

    @BeforeEach
    void setUpMinioBucket() throws Exception {
        if (!minioClient.bucketExists(BucketExistsArgs.builder().bucket("test-bucket").build())) {
            minioClient.makeBucket(MakeBucketArgs.builder().bucket("test-bucket").build());
        }
    }

    @Test
    @DisplayName("Получение профиля со всеми ролями")
    void returnsAssignedProfilesWithoutPrivateAccountData() throws Exception {
        var owner = owner(UserRole.ATHLETE, UserRole.TRAINER);
        mvc.perform(get(Paths.PROFILE).header(HttpHeaders.AUTHORIZATION, owner.token()))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("id").value(owner.id().toString()))
                .andExpect(jsonPath("firstName").value("Иван"))
                .andExpect(jsonPath("initials").value("ИИ"))
                .andExpect(jsonPath("athlete").isMap())
                .andExpect(jsonPath("trainer").isMap())
                .andExpect(jsonPath("passwordHash").doesNotExist())
                .andExpect(jsonPath("tokenVersion").doesNotExist());
    }

    @Test
    @DisplayName("Обновление и очистка полей профиля")
    void replacesAndClearsProfileFields() throws Exception {
        var owner = owner(UserRole.ATHLETE, UserRole.TRAINER);
        replace(owner,
                """
                        {"city":" Новосибирск ","about":"Описание","birthDate":"1998-04-12","gender":"MALE",
                         "athlete":{"heightCm":182,"weightKg":81.25,"fitnessLevel":"INTERMEDIATE","rxPreference":"RX"},
                         "trainer":{"experienceYears":5,"specializations":"Сила","methodology":"Практика"}}
                        """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("city").value("Новосибирск"));
        replace(owner,
                "{\"about\":null,\"athlete\":{\"heightCm\":190},\"trainer\":{\"methodology\":null}}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("about").doesNotExist())
                .andExpect(jsonPath("city").doesNotExist())
                .andExpect(jsonPath("birthDate").doesNotExist())
                .andExpect(jsonPath("athlete.heightCm").value(190))
                .andExpect(jsonPath("athlete.weightKg").doesNotExist())
                .andExpect(jsonPath("athlete.rxPreference").doesNotExist())
                .andExpect(jsonPath("trainer.experienceYears").doesNotExist())
                .andExpect(jsonPath("trainer.methodology").doesNotExist());
        mvc.perform(get(Paths.PROFILE).header(HttpHeaders.AUTHORIZATION, owner.token()))
                .andExpect(jsonPath("athlete.heightCm").value(190));
        replace(owner, "{}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("athlete.heightCm").doesNotExist());
    }

    @Test
    @DisplayName("Допустимые границы и очистка полей")
    void acceptsBoundaryValuesAndNulls() throws Exception {
        var owner = owner(UserRole.ATHLETE, UserRole.TRAINER);
        replace(owner,
                "{\"athlete\":{\"heightCm\":50,\"weightKg\":20},\"trainer\":{\"experienceYears\":0}}")
                .andExpect(status().isOk());
        replace(owner,
                "{\"athlete\":{\"heightCm\":250,\"weightKg\":500},\"trainer\":{\"experienceYears\":80}}")
                .andExpect(status().isOk());
        replace(owner, "{\"birthDate\":null,\"gender\":null,\"athlete\":{\"weightKg\":null}}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("athlete.weightKg").doesNotExist());
    }

    @Test
    @DisplayName("Доступ только к своему профилю после входа")
    void isolatesOwnersAndRequiresAuthentication() throws Exception {
        var first = owner(UserRole.ATHLETE);
        var second = owner(UserRole.ATHLETE);

        var account = userAccountRepository.findById(first.id()).orElseThrow();

        replace(first, "{\"city\":\"Москва\"}")
                .andExpect(status().isOk());
        mvc.perform(get(Paths.PROFILE).header(HttpHeaders.AUTHORIZATION, second.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("city").doesNotExist());
        mvc.perform(get(Paths.PROFILE))
                .andExpect(status().isUnauthorized());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .put(Paths.PROFILE).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get(Paths.PROFILE).header(HttpHeaders.AUTHORIZATION, "Bearer invalid"))
                .andExpect(status().isUnauthorized());

        account.setEnabled(false);
        userAccountRepository.save(account);

        replace(first, "{}")
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Ошибка при отсутствии профиля")
    void reportsMissingProfilesAndRollsBack() throws Exception {
        var owner = owner(UserRole.ATHLETE);

        athleteProfileRepository.deleteById(owner.id());

        replace(owner, "{\"city\":\"Не сохранять\",\"athlete\":{\"heightCm\":180}}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("code").value("ROLE_PROFILE_NOT_FOUND"));
        assertThat(database.queryForObject("select city from user_profile where user_id=?",
                String.class,
                owner.id())).isNull();

        userProfileRepository.deleteById(owner.id());

        mvc.perform(get(Paths.PROFILE).header(HttpHeaders.AUTHORIZATION, owner.token()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("code").value("PROFILE_NOT_FOUND"));
    }

    @Test
    @DisplayName("Одновременные PUT сохраняют один целый профиль")
    void serializesCompleteReplacements() {
        var owner = owner(UserRole.ATHLETE);

        TestTransaction.flagForCommit();
        TestTransaction.end();
        TestTransaction.start();

        var first = CompletableFuture.supplyAsync(() -> replaceStatus(owner,
                "{\"city\":\"Москва\",\"about\":\"Первый\"}"));
        var second = CompletableFuture.supplyAsync(() -> replaceStatus(owner,
                "{\"city\":\"Омск\",\"about\":\"Второй\"}"));

        assertThat(first.join()).isEqualTo(200);
        assertThat(second.join()).isEqualTo(200);

        var row = database.queryForMap("select city, about from user_profile where user_id=?",
                owner.id());
        assertThat(row).isIn(java.util.Map.of("city", "Москва", "about", "Первый"),
                java.util.Map.of("city", "Омск", "about", "Второй"));

        database.update("delete from athlete_profile where user_id = ?", owner.id());
        database.update("delete from user_profile where user_id = ?", owner.id());
        database.update("delete from user_roles where user_id = ?", owner.id());
        database.update("delete from user_account where id = ?", owner.id());
    }

    @Test
    @DisplayName("Загрузка, замена и удаление своего аватара")
    void avatarLifecycle() throws Exception {
        var owner = owner(UserRole.ATHLETE);
        var another = owner(UserRole.ATHLETE);
        byte[] png = image("png");
        upload(owner, png, "image/png", "test.png")
                .andExpect(status().isNoContent());
        mvc.perform(get(Paths.AVATAR).header(HttpHeaders.AUTHORIZATION, owner.token()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG_VALUE))
                .andExpect(content().bytes(png))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"));
        mvc.perform(get(Paths.PROFILE).header(HttpHeaders.AUTHORIZATION, owner.token()))
                .andExpect(jsonPath("avatarUrl").value(Paths.AVATAR));
        mvc.perform(get(Paths.AVATAR).header(HttpHeaders.AUTHORIZATION, another.token()))
                .andExpect(status().isNotFound());
        byte[] jpeg = image("jpeg");
        upload(owner, jpeg, "image/jpeg", "test.jpg")
                .andExpect(status().isNoContent());
        mvc.perform(get(Paths.AVATAR).header(HttpHeaders.AUTHORIZATION, owner.token()))
                .andExpect(content().contentType(MediaType.IMAGE_JPEG_VALUE))
                .andExpect(content().bytes(jpeg));
        upload(owner, "invalid".getBytes(), "text/plain", "invalid.txt")
                .andExpect(status().isBadRequest());
        mvc.perform(get(Paths.AVATAR).header(HttpHeaders.AUTHORIZATION, owner.token()))
                .andExpect(content().bytes(jpeg));
        mvc.perform(delete(Paths.AVATAR).header(HttpHeaders.AUTHORIZATION, owner.token()))
                .andExpect(status().isNoContent());
        mvc.perform(delete(Paths.AVATAR).header(HttpHeaders.AUTHORIZATION, owner.token()))
                .andExpect(status().isNoContent());
        mvc.perform(get(Paths.PROFILE).header(HttpHeaders.AUTHORIZATION, owner.token()))
                .andExpect(jsonPath("avatarUrl").doesNotExist())
                .andExpect(jsonPath("initials").value("ИИ"));
    }

    @Test
    @DisplayName("Проверка загрузки аватара")
    void rejectsInvalidUploads() throws Exception {
        var owner = owner(UserRole.ATHLETE);
        upload(owner, new byte[5 * 1024 * 1024 + 1], "image/png", "large.png")
                .andExpect(status().isPayloadTooLarge());
        upload(owner, new byte[0], "image/png", "empty.png")
                .andExpect(status().isBadRequest());
        mvc.perform(multipart(org.springframework.http.HttpMethod.PUT, Paths.AVATAR)
                .header(HttpHeaders.AUTHORIZATION, owner.token()))
                .andExpect(status().isBadRequest());
        mvc.perform(multipart(org.springframework.http.HttpMethod.PUT, Paths.AVATAR)
                .file(new MockMultipartFile("file", "image.png", MediaType.IMAGE_PNG_VALUE,
                        image("png"))))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete(Paths.AVATAR))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"firstName\":\"Иван\",\"lastName\":\"Иванов\"}",
            "{\"firstName\":\"Иван\",\"lastName\":\"Иванов\",\"athlete\":{}}",
            "{\"firstName\":\"Иван\",\"lastName\":\"Иванов\",\"trainer\":{}}",
            "{\"firstName\":\"Иван\",\"lastName\":\"Иванов\",\"athlete\":{},\"trainer\":{},\"city\":\"one\",\"city\":\"two\"}"
    })
    @DisplayName("PUT отклоняет неполный профиль и дубли JSON без изменения данных")
    void rejectsIncompleteReplacement(String body) throws Exception {
        var owner = owner(UserRole.ATHLETE, UserRole.TRAINER);
        mvc.perform(put(Paths.PROFILE).header(HttpHeaders.AUTHORIZATION, owner.token())
                .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        assertThat(database.queryForObject("select city from user_profile where user_id=?",
                String.class,
                owner.id())).isNull();
    }

    @Test
    @DisplayName("Профиль обновляется через PUT, PATCH больше не поддерживается")
    void rejectsPatch() throws Exception {
        var owner = owner(UserRole.ATHLETE);
        mvc.perform(patch(Paths.PROFILE).header(HttpHeaders.AUTHORIZATION, owner.token())
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isMethodNotAllowed());
    }

    private ResultActions upload(Owner owner, byte[] bytes, String contentType, String filename)
            throws Exception {
        return mvc.perform(multipart(org.springframework.http.HttpMethod.PUT, Paths.AVATAR)
                .file(new MockMultipartFile("file", filename, contentType, bytes))
                .header(HttpHeaders.AUTHORIZATION, owner.token()));
    }

    private byte[] image(String format) throws Exception {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), format, bytes);
        return bytes.toByteArray();
    }

    private ResultActions replace(Owner owner, String body) throws Exception {
        var fields = json.readTree(body);
        var defaults = json.createObjectNode();
        defaults.put("firstName", "Иван");
        defaults.put("lastName", "Иванов");
        var roles = userAccountRepository.findById(owner.id()).orElseThrow().getRoles();
        if (roles.contains(UserRole.ATHLETE))
            defaults.putObject("athlete");
        if (roles.contains(UserRole.TRAINER))
            defaults.putObject("trainer");
        fields.fieldNames().forEachRemaining(defaults::remove);
        String prefix = json.writeValueAsString(defaults);
        String complete = prefix.substring(0, prefix.length() - 1)
                + (defaults.isEmpty() || fields.isEmpty() ? "" : ",") + body.substring(1);
        return mvc.perform(put(Paths.PROFILE).header(HttpHeaders.AUTHORIZATION, owner.token())
                .contentType(MediaType.APPLICATION_JSON).content(complete));
    }

    private int replaceStatus(Owner owner, String body) {
        try {
            return replace(owner, body).andReturn().getResponse().getStatus();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private Owner owner(UserRole... roles) {
        UserAccount account = new UserAccount();
        account.setEmail(UUID.randomUUID() + "@example.com");
        account.setPasswordHash("not-a-login-hash");
        account.setEnabled(true);
        UserAccount saved = userAccountRepository.save(account);

        UserProfile profile = new UserProfile();
        profile.setUser(account);
        profile.setFirstName("Иван");
        profile.setLastName("Иванов");
        userProfileRepository.save(profile);

        Set<UserRole> roleSet = new HashSet<>();
        for (var role : roles) {
            roleSet.add(role);

            if (role == UserRole.ATHLETE) {
                AthleteProfile athleteProfile = new AthleteProfile();
                athleteProfile.setUser(account);
                athleteProfileRepository.save(athleteProfile);
            } else if (role == UserRole.TRAINER) {
                TrainerProfile trainerProfile = new TrainerProfile();
                trainerProfile.setUser(account);
                trainerProfileRepository.save(trainerProfile);
            }
        }

        account.setRoles(roleSet);
        userAccountRepository.save(account);

        return new Owner(saved.getId(),
                "Bearer " + jwt.issue(userAccountRepository.findById(saved.getId()).orElseThrow(), roles[0]).value());
    }

    private record Owner(
            UUID id,
            String token) {
    }
}
