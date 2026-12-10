package de.ct.manager.schedule.winch;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

/** The incidents of one type a retired rope had; the name of the type is kept (type null when it was deleted). */
@Embeddable
@Data
@NoArgsConstructor
@AllArgsConstructor
public class WinchRetiredIncidents {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "type_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    private WinchIncidentType type;

    @Column(name = "type_name", length = 100, nullable = false)
    private String typeName;

    @Column(nullable = false)
    private int incidents;
}
