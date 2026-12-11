package de.ct.manager.schedule.plan;

import java.time.LocalDate;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.util.AbstractPersistentEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Comment of a schedule administrator on one day of a plan (V3.43), printed in the PDF of the plan. */
@Entity
@Table(name = "plan_day_comment", uniqueConstraints = @UniqueConstraint(name = "uk_plan_day_comment_plan_date", columnNames = { "plan_id", "comment_date" }))
@Getter
@Setter
@NoArgsConstructor
public class PlanDayComment extends AbstractPersistentEntity {

    public static final int MAX_LENGTH = 500;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plan_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Plan plan;

    @Column(name = "comment_date", nullable = false)
    private LocalDate date;

    @Column(name = "comment", length = MAX_LENGTH, nullable = false)
    private String comment;

    public PlanDayComment(Plan plan, LocalDate date, String comment) {
        this.plan = plan;
        this.date = date;
        this.comment = comment;
    }
}
