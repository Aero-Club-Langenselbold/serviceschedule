package de.ct.manager.schedule.settings;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "common_settings", uniqueConstraints = {
        @UniqueConstraint(name = "common_settings_tenant_key_unique", columnNames = { "tenant_id", "setting_key" })
})
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class CommonSettings extends AbstractTenantEntity {
    @Column(length = 100)
    private String settingKey;

    @Column(length = 255)
    private String settingValue;

    public CommonSettings(String settingKey, String settingValue) {
        this.settingKey = settingKey;
        this.settingValue = settingValue;
    }
}
