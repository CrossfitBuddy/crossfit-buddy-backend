package ru.nsu.crossfitbuddy.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Testcontainers;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.extern.slf4j.Slf4j;
import ru.nsu.crossfitbuddy.core.dto.request.EquipmentValueDTO;
import ru.nsu.crossfitbuddy.core.dto.request.PropertyValueDTO;
import ru.nsu.crossfitbuddy.core.dto.workout.MetricValueDTO;
import ru.nsu.crossfitbuddy.core.entity.EquipmentValue;
import ru.nsu.crossfitbuddy.core.entity.Exercise;
import ru.nsu.crossfitbuddy.core.entity.ExerciseEquipment;
import ru.nsu.crossfitbuddy.core.entity.ExerciseEquipmentProperties;
import ru.nsu.crossfitbuddy.core.entity.ExercisesMetrics;
import ru.nsu.crossfitbuddy.core.entity.MetricValue;
import ru.nsu.crossfitbuddy.core.entity.MetricsValueType;
import ru.nsu.crossfitbuddy.core.entity.UserAccount;
import ru.nsu.crossfitbuddy.core.entity.UserProfile;
import ru.nsu.crossfitbuddy.core.entity.UserRole;
import ru.nsu.crossfitbuddy.core.mapper.EquipmentValueMapper;
import ru.nsu.crossfitbuddy.core.mapper.GeneralExerciseMapper;
import ru.nsu.crossfitbuddy.core.mapper.WorkoutCreationMapper;
import ru.nsu.crossfitbuddy.core.repository.AbstractRepositoryTest;
import ru.nsu.crossfitbuddy.core.mapper.MetricValueMapper;
import ru.nsu.crossfitbuddy.core.repository.EquipmentValueRepository;
import ru.nsu.crossfitbuddy.core.repository.ExerciseEquipmentPropertiesRepository;
import ru.nsu.crossfitbuddy.core.repository.ExerciseEquipmentRepository;
import ru.nsu.crossfitbuddy.core.repository.ExerciseMetricRepository;
import ru.nsu.crossfitbuddy.core.repository.GeneralExercisesRepository;
import ru.nsu.crossfitbuddy.core.repository.MetricValueRepository;
import ru.nsu.crossfitbuddy.core.repository.UserAccountRepository;
import ru.nsu.crossfitbuddy.core.repository.UserProfileRepository;
import ru.nsu.crossfitbuddy.core.service.JwtService;

@Slf4j
@SpringBootTest(properties = {
    "app.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
})
@Testcontainers
class EquipmentValueTest extends AbstractRepositoryTest {
  @PersistenceContext
  private EntityManager entityManager;

  private static final String OLD_PASSWORD = "OldStrongPassword123";

  @Autowired
  UserAccountRepository accounts;

  @Autowired
  JdbcTemplate database;

  @Autowired
  PasswordEncoder encoder;

  // @MockitoBean
  @Autowired
  private ExerciseEquipmentPropertiesRepository propertiesRepository;

  // @MockitoBean
  @Autowired
  private ExerciseEquipmentRepository equipmentRepository;

  @Autowired
  GeneralExerciseMapper generalExerciseMapper;

  @Autowired
  EquipmentValueMapper equipmentValueMapper;

  @Autowired
  MetricValueMapper metricValueMapper;

  @Autowired
  GeneralExercisesRepository generalExercisesRepository;

  @Autowired
  EquipmentValueRepository equipmentValueRepository;
  @Autowired
  ExerciseMetricRepository metricRepository;

  @Autowired
  MetricValueRepository metricValueRepository;

  @Autowired
  UserProfileRepository userProfileRepository;
  @Autowired
  JwtService jwt;
  @Autowired
  private WorkoutCreationMapper workoutCreationMapper;

  private UUID fileId1 = UUID.randomUUID();
  private UUID fileId2 = UUID.randomUUID();

  private UUID property1Id = UUID.fromString("00000000-0000-0000-0000-000000000001");
  private UUID property2Id = UUID.fromString("00000000-0000-0000-0000-000000000002");
  private UUID property3Id = UUID.fromString("00000000-0000-0000-0000-000000000003");

  private UUID equipmentId = UUID.fromString("00000000-0000-0000-0000-000000000010");
  UUID exercise;
  UUID owner;
  String token;

  Exercise exec;

  @BeforeEach
  @Transactional
  void setUp() throws Exception {
    owner = account(UserRole.ATHLETE);
    token = token(owner, UserRole.ATHLETE);

    exercise = database.queryForObject(
        """
            insert into exercise(name, description, created_by)
            values ('Own squat', '', ?)
            returning id
            """,
        UUID.class, owner);
  }

  private UserAccount createTestAccount() {
    UserAccount account = UserAccount.builder()
        .email("testmail@test.com")
        .passwordHash(encoder.encode(OLD_PASSWORD))
        .roles(new HashSet<>(Set.of(UserRole.ATHLETE)))
        .activeRole(UserRole.ATHLETE)
        .enabled(true)
        .deleted(false)
        .build();
    var userProfile = UserProfile.create(account, "name", "name");
    userProfileRepository.saveAndFlush(userProfile);
    return account;
  }

  @Test
  @Transactional
  public void Should_SaveCorrectEquipmentValue_WhenCallServiceMethod() throws Exception {
    var equipmentReq = getExerciseEquipmentWithTwoProperties();
    exec = generalExercisesRepository.findById(exercise).get();

    equipmentReq.setGeneralExercises(List.of(exec));
    var equipment = equipmentRepository.save(equipmentReq);

    exec.setExerciseEquipments(Set.of(equipment));
    var req = getReqest1(equipment.getId(), equipment.getEquipmentProperties().getFirst().getId(),
        equipment.getEquipmentProperties().get(1).getId());
    List<EquipmentValue> saved = workoutCreationMapper.setEquipmentValues(List.of(req), exec);

    var dbEqValue = equipmentValueRepository.findById(saved.getFirst().getId()).get();
    var dbEqValueResp = equipmentValueMapper.toResponse(dbEqValue);

    var d = req.propertyValues().stream().map((property) -> {
      return new PropertyValueDTO(property.propertyId(), property.value());
    }).collect(Collectors.toList());

    EquipmentValueDTO expected = new EquipmentValueDTO(req.equipmentId(), d);

    assertEquals(expected, dbEqValueResp);
  }

  @Test
  @Transactional
  public void Should_SaveCorrectEquipmentValue_WhenCallServiceMethod1() throws Exception {

    exec = generalExercisesRepository.findById(exercise).get();
    var equipmentReq = getExerciseEquipmentWithOneProperty();
    equipmentReq.setGeneralExercises(List.of(exec));
    var equipment = equipmentRepository.save(equipmentReq);
    exec.setExerciseEquipments(Set.of(equipment));

    var req = getReqest2(equipment.getId(), equipment.getEquipmentProperties().getFirst().getId());

    List<EquipmentValue> saved = workoutCreationMapper.setEquipmentValues(List.of(req), exec);

    var dbEqValue = equipmentValueRepository.findById(saved.getFirst().getId()).get();
    var dbEqValueResp = equipmentValueMapper.toResponse(dbEqValue);

    var d = req.propertyValues().stream().map((property) -> {
      return new PropertyValueDTO(property.propertyId(), property.value());
    }).collect(Collectors.toList());

    EquipmentValueDTO expected = new EquipmentValueDTO(req.equipmentId(), d);

    assertEquals(expected, dbEqValueResp);
  }

  @Test
  @Transactional
  public void Should_SaveCorrectMetricValue_WhenCallServiceMethod() throws Exception {
    exec = generalExercisesRepository.findById(exercise).get();

    var metric = getMetric();
    var dbMetric = metricRepository.save(metric);

    var req = getMetricValueReq(metric.getId());

    exec.setExercisesMetrics(Set.of(metric));

    List<MetricValue> saved = workoutCreationMapper.createValidMetricValues(List.of(req), exec);

    var dbEqValue = metricValueRepository.findById(saved.getFirst().getId()).get();
    var dbEqValueResp = metricValueMapper.toResponse(dbEqValue);

    MetricValueDTO expected = new MetricValueDTO(dbEqValue.getId(), req.metricId(), req.value());

    assertEquals(expected, dbEqValueResp);
  }

  private ExercisesMetrics getMetric() {
    return ExercisesMetrics.builder().name("name").unit("kh")
        .metricsValueType(MetricsValueType.FLOAT).metricCode("sdf").build();
  }

  private EquipmentValueDTO getReqest1(UUID equipmentId, UUID property1Id, UUID property2Id) {
    // Тестовые данные для EquipmentValueRequest
    return new EquipmentValueDTO(
        equipmentId, // equipmentId
        List.of(
            new PropertyValueDTO(

                property1Id,

                75.5 // кг
            ),
            new PropertyValueDTO(
                property2Id,
                1.82 // м
            )));
  }

  private MetricValueDTO getMetricValueReq(UUID metricId) {
    return new MetricValueDTO(null, metricId, 20);
  }

  private EquipmentValueDTO getReqest2(UUID equipmentId, UUID property1Id) {
    // Дополнительный тестовый пример с одним свойством
    return new EquipmentValueDTO(
        equipmentId,
        List.of(
            new PropertyValueDTO(
                property1Id,
                150.0 // кг
            )));
  }

  private EquipmentValueDTO getReqest3() {
    // Пример с валидными дубликатами (для проверки уникальности)
    return new EquipmentValueDTO(
        UUID.fromString("00000000-0000-0000-0000-000000000006"),
        List.of(
            new PropertyValueDTO(

                UUID.fromString("00000000-0000-0000-0000-000000000002"),
                75.5)));
  }

  public ExerciseEquipment getExerciseEquipmentWithTwoProperties() {
    ExerciseEquipment equipment = new ExerciseEquipment();
    equipment.setName("Test Equipment 1");

    // Свойство 1: Вес
    ExerciseEquipmentProperties property1 = new ExerciseEquipmentProperties();
    property1.setName("weight");
    property1.setMetricsValueType(MetricsValueType.FLOAT);
    property1.setUnit("kg");
    property1.setExerciseEquipment(equipment);

    // Свойство 2: Высота
    ExerciseEquipmentProperties property2 = new ExerciseEquipmentProperties();
    property2.setName("height");
    property2.setMetricsValueType(MetricsValueType.FLOAT);
    property2.setUnit("m");
    property2.setExerciseEquipment(equipment);

    equipment.setEquipmentProperties(List.of(property1, property2));

    return equipment;
  }

  public ExerciseEquipment getExerciseEquipmentWithOneProperty() {
    ExerciseEquipment equipment = new ExerciseEquipment();

    equipment.setName("Test Equipment 2");

    ExerciseEquipmentProperties property = new ExerciseEquipmentProperties();
    property.setName("weight");
    property.setMetricsValueType(MetricsValueType.FLOAT);
    property.setUnit("kg");
    property.setExerciseEquipment(equipment);

    equipment.setEquipmentProperties(List.of(property));

    return equipment;
  }

  // Возвращает объект с дублированным свойством (как в getReqest3)
  public ExerciseEquipment getExerciseEquipmentWithDuplicateProperty() {
    ExerciseEquipment equipment = new ExerciseEquipment();

    equipment.setName("Test Equipment 3");

    ExerciseEquipmentProperties property = new ExerciseEquipmentProperties();
    property.setName("weight");
    property.setMetricsValueType(MetricsValueType.FLOAT);
    property.setUnit("kg");

    equipment.setEquipmentProperties(List.of(property));

    return equipment;
  }

  protected UUID account(UserRole... roles) throws Exception {
    UUID id = UUID.randomUUID();
    database.update(
        """
            insert into user_account(id, email, password_hash, enabled)
            values (?, ?, 'test-only', true)
            """,
        id, id + "@example.com");
    for (UserRole role : roles) {
      database.update(
          """
              insert into user_roles(user_id, role)
              values (?, cast(? as user_role))
              """,
          id, role.name());
    }
    return id;
  }

  protected String token(UUID id, UserRole role) {
    return jwt.issue(accounts.findById(id).orElseThrow(), role).value();
  }

}
