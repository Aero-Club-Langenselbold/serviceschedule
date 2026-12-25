package de.ct.manager.schedule.operations;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** A contact or an emergency number for the flight directors (V4.45). */
@Entity
@Table(name = "operations_contact")
@Data
@EqualsAndHashCode(callSuper = true)
public class OperationsContact extends AbstractTenantEntity {

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private ContactKind kind;

    @Column(length = 100, nullable = false)
    private String name;

    /** Digits, spaces and +()/.- only. */
    @Column(length = 50)
    private String phone;

    @Column(length = 300)
    private String note;

    public enum ContactKind {
        CONTACT, EMERGENCY
    }

    /** Order in the settings and in the flight operations, from 0. */
    @Column(nullable = false)
    private int position;
}
