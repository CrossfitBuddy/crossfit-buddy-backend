package ru.nsu.crossfitbuddy.core.entity;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Entity
@Setter
@Table(name = "equipment_value")
public class EquipmentValue {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @ManyToOne
  @JoinColumn
  private ExerciseEquipment equipment;

  @OneToMany(mappedBy = "equipmentValue", orphanRemoval = true, cascade = CascadeType.PERSIST)
  private List<PropertyValue> propertyValues;

  @ManyToOne
  @JoinColumn
  private RoundExercise roundExercises;

}
