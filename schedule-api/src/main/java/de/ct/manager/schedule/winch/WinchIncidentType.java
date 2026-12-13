package de.ct.manager.schedule.winch;

import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.BatchSize;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** A kind of incident that can be recorded for a rope, e.g. "Seilriss", with the questions the winch driver answers
 * and the material that fixes it. */
@Entity
@Table(name = "winch_incident_type",
        uniqueConstraints = @UniqueConstraint(name = "winch_incident_type_name_unique", columnNames = { "tenant_id", "name" }))
@Data
@EqualsAndHashCode(callSuper = true)
public class WinchIncidentType extends WinchOption {

    @OneToMany(mappedBy = "type", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    @BatchSize(size = 50)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<WinchIncidentQuestion> questions = new ArrayList<>();

    /** The material that may be used to fix the incident; empty = every item of the inventory. */
    @OneToMany(mappedBy = "type", cascade = CascadeType.ALL, orphanRemoval = true)
    @BatchSize(size = 50)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<WinchIncidentTypeMaterial> materials = new ArrayList<>();
}
