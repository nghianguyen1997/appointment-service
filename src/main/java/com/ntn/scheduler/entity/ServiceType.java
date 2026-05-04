package com.ntn.scheduler.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "service_types")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ServiceType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Column(nullable = false, unique = true)
    private String name;

    @Column(length = 500)
    private String description;

    @NotNull
    @Min(1)
    @Column(nullable = false)
    private Integer durationMinutes;

    /**
     * Extra time (minutes) reserved after the service completes for bay cleanup,
     * technician prep, or overrun buffer. Defaults to 0.
     * The bay and technician are blocked for (durationMinutes + bufferMinutes) total.
     */
    @Min(0)
    @Column(nullable = false)
    @Builder.Default
    private Integer bufferMinutes = 0;

    @ManyToMany(mappedBy = "qualifiedServiceTypes")
    @Builder.Default
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<Technician> technicians = new ArrayList<>();
}


