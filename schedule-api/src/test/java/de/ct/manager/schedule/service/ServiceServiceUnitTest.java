package de.ct.manager.schedule.service;

import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.data.domain.Sort;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT) // stubs shared between tests, as before under SpringExtension
class ServiceServiceUnitTest {

    @Mock
    ServiceRepository serviceRepository;

    @Mock
    ServiceDateRepository serviceDateRepository;

    @InjectMocks
    ServiceService serviceService;

    @Test
    void testLoadServicesList() {
        when(serviceRepository.findAll(Sort.by("servicename").ascending())).thenReturn(generateListResponse());

        List<Service> result = serviceService.listServices();

        Assertions.assertThat(result).isNotNull().hasSize(10);
    }

    @Test
    void testGetService() {
        Service service = new Service();
        service.setServicename("Fancy Service");

        when(serviceRepository.findById("1")).thenReturn(Optional.of(service));
        when(serviceRepository.findById("0")).thenReturn(Optional.empty());

        Assertions.assertThat(serviceService.getService("1")).isNotNull();
        Assertions.assertThatThrownBy(() -> serviceService.getService("0"))
            .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
            .hasMessageContaining("404");
    }

    @Test
    void testCreateOrUpdateService() {
        Service service = new Service();
        service.setServicename("Fancy Service");

        when(serviceRepository.save(service)).thenReturn(service);

        Assertions.assertThat(serviceService.createOrUpdateService(service)).isNotNull();
    }

    @Test
    void testDayOfYear() {
        Assertions.assertThat(ServiceService.isDayOfYear("04-01")).isTrue();
        Assertions.assertThat(ServiceService.isDayOfYear("10-15")).isTrue();
        Assertions.assertThat(ServiceService.isDayOfYear("02-29")).isTrue();
        Assertions.assertThat(ServiceService.isDayOfYear("12-31")).isTrue();
        Assertions.assertThat(ServiceService.isDayOfYear("02-30")).isFalse();
        Assertions.assertThat(ServiceService.isDayOfYear("04-31")).isFalse();
        Assertions.assertThat(ServiceService.isDayOfYear("13-01")).isFalse();
        Assertions.assertThat(ServiceService.isDayOfYear("4-1")).isFalse();
        Assertions.assertThat(ServiceService.isDayOfYear("")).isFalse();
        Assertions.assertThat(ServiceService.isDayOfYear(null)).isFalse();
    }

    @Test
    void testCreateOrUpdateServiceRejectsInvalidRange() {
        Service service = new Service();
        service.setServicename("Fancy Service");
        ServiceSettings settings = new ServiceSettings();
        settings.setRangeFrom("04-01");
        settings.setRangeTo("02-30");
        settings.setStartTime(java.time.LocalTime.of(9, 0));
        settings.setEndTime(java.time.LocalTime.of(17, 0));
        service.setSettings(java.util.Set.of(settings));

        Assertions.assertThatThrownBy(() -> serviceService.createOrUpdateService(service))
            .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
            .hasMessageContaining("400");
    }

    @Test
    void testMinimumAgeDefaultsTo18AndMustBeBetween0And99() {
        Service service = new Service();
        service.setServicename("Fancy Service");
        when(serviceRepository.save(service)).thenReturn(service);

        service.setMinimumAge(null);
        Assertions.assertThat(serviceService.createOrUpdateService(service).getMinimumAge()).isEqualTo(18);
        service.setMinimumAge(0);
        Assertions.assertThat(serviceService.createOrUpdateService(service).getMinimumAge()).isZero();
        service.setMinimumAge(99);
        Assertions.assertThat(serviceService.createOrUpdateService(service).getMinimumAge()).isEqualTo(99);

        for (int invalid : new int[] { -1, 100 }) {
            service.setMinimumAge(invalid);
            Assertions.assertThatThrownBy(() -> serviceService.createOrUpdateService(service))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                .hasMessageContaining("400");
        }
    }

    @Test
    void testDeleteService() {
        Service service = new Service();
        service.setServicename("Fancy Service");

        when(serviceRepository.findById("1")).thenReturn(Optional.of(service));
        when(serviceRepository.findById("0")).thenReturn(Optional.empty());

        serviceService.deleteService("1");
        Assertions.assertThatThrownBy(() -> serviceService.deleteService("0"))
            .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
            .hasMessageContaining("404");

        Mockito.verify(serviceRepository).delete(service);
    }

    private List<Service> generateListResponse() {
        List<Service> services = new ArrayList<>();

        for (int i = 0; i < 10; i++) {
            Service service = new Service();

            services.add(service);
        }

        return services;
    }
}
