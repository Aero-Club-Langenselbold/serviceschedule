package de.ct.manager.schedule.maintenance;

import de.ct.manager.schedule.event.ClubEvent;
import de.ct.manager.schedule.event.ClubEventType;
import de.ct.manager.schedule.tenant.AbstractTenantEntity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.ToString;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.ColumnDefault;

/** Blueprint for tasks, either of aircraft (the templates that apply to its type) or of activities ({@link #scope}). */
@Entity
@Table(name = "maintenance_template")
@Data
@EqualsAndHashCode(callSuper = true)
public class MaintenanceTemplate extends AbstractTenantEntity {

    @Enumerated(EnumType.STRING)
    @ColumnDefault("'EQUIPMENT'")
    @Column(length = 10, nullable = false)
    private BoardScope scope = BoardScope.EQUIPMENT;

    @Column(length = 255, nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    /** {@code null} for events, as {@link #category}. */
    @Enumerated(EnumType.STRING)
    @Column(name = "skill_level", length = 20)
    private SkillLevel level = SkillLevel.BEGINNER;

    @Column
    private Integer durationMinutes;

    @Enumerated(EnumType.STRING)
    @ColumnDefault("'AIRCRAFT'")
    @Column(length = 20)
    private EquipmentCategory category = EquipmentCategory.AIRCRAFT;

    /** Optional category of the tasks created from the template, e.g. "Rumpf"; the tasks take it over. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "task_category_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private MaintenanceTaskCategory taskCategory;

    /** Types of the category the template applies to, empty means every aircraft/equipment of the category. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "maintenance_template_aircraft_type", joinColumns = @JoinColumn(name = "template_id"))
    @Column(name = "aircraft_type", length = 100, nullable = false)
    private Set<String> aircraftTypes = new HashSet<>();

    /** Types of activities the template is for, empty means every one; only with {@link BoardScope#EVENT}. */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "maintenance_template_event_type", joinColumns = @JoinColumn(name = "template_id"), inverseJoinColumns = @JoinColumn(name = "type_id"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Set<ClubEventType> eventTypes = new HashSet<>();

    @ElementCollection
    @CollectionTable(name = "maintenance_template_checklist_item", joinColumns = @JoinColumn(name = "template_id"))
    @OrderColumn(name = "position")
    @Column(name = "text", length = 500, nullable = false)
    private List<String> checklist = new ArrayList<>();

    /** Links to documents; the tasks created from the template show them as they are now. */
    @ElementCollection
    @CollectionTable(name = "maintenance_template_document", joinColumns = @JoinColumn(name = "template_id"))
    @OrderColumn(name = "position")
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<DocumentLink> documents = new ArrayList<>();

    public boolean appliesTo(ClubEvent event) {
        return scope == BoardScope.EVENT && (eventTypes.isEmpty() || (event.getType() != null
                && eventTypes.stream().anyMatch(type -> type.getId().equals(event.getType().getId()))));
    }

    public boolean appliesTo(MaintenanceAircraft aircraft) {
        return scope == BoardScope.EQUIPMENT && category == aircraft.getCategory()
                && (aircraftTypes.isEmpty() || aircraftTypes.stream().anyMatch(type -> type.equalsIgnoreCase(aircraft.getType())));
    }
}
