package de.ct.manager.schedule.winch;

import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.BatchSize;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** A kind of incident that can be recorded for a rope, e.g. "Seilriss", with the questions the winch driver answers. */
@Entity
@Table(name = "winch_incident_type")
@Data
@EqualsAndHashCode(callSuper = true)
public class WinchIncidentType extends WinchOption {

    @OneToMany(mappedBy = "type", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    @BatchSize(size = 50)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<WinchIncidentQuestion> questions = new ArrayList<>();
}
