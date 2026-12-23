package de.ct.manager.schedule.service;

import java.time.MonthDay;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.plan.PlanService;
import de.ct.manager.schedule.util.SavedEntities;

@org.springframework.stereotype.Service
public class ServiceService {

    private final ServiceRepository serviceRepository;
    private final ServiceDateRepository serviceDateRepository;

    public ServiceService(ServiceRepository serviceRepository, ServiceDateRepository serviceDateRepository) {
        this.serviceRepository = serviceRepository;
        this.serviceDateRepository = serviceDateRepository;
    }

    public List<Service> listServices() {
        return serviceRepository.findAll(Sort.by("servicename").ascending());
    }

    public Service getService(String id) {
        return serviceRepository.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Service not found"));
    }

    public Service createOrUpdateService(Service service) {
        if (service.getMinimumAge() == null) {
            service.setMinimumAge(Service.DEFAULT_MINIMUM_AGE);
        }
        if (service.getMinimumAge() < 0 || service.getMinimumAge() > Service.MAX_MINIMUM_AGE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Minimum age must be between 0 and " + Service.MAX_MINIMUM_AGE);
        }
        if (service.getSettings() != null) {
            service.getSettings().forEach(ServiceService::validate);
        }
        SavedEntities.checkId(service, serviceRepository, "Service");
        Optional<Service> existing = serviceRepository.findById(service.getId());
        // never part of the JSON: without them the merge would empty the collection and orphan removal would delete
        // the services of every member (which happened whenever a service was saved)
        service.setParticipantServices(existing.map(Service::getParticipantServices).map(HashSet::new).orElse(null));
        if (service.getSettings() != null && !service.getSettings().isEmpty()) {
            List<ServiceSettings> settingsSent = new ArrayList<>(service.getSettings());
            SavedEntities.checkPartIds(settingsSent, existing.map(Service::getSettings).orElse(null));
            service.setSettings(new HashSet<>(settingsSent)); // a set anew: the hash codes include the ids
            service.getSettings().forEach(settings -> settings.setService(service));
        }

        Optional<List<ServiceDate>> existingServiceDates = serviceDateRepository.findByServiceId(service.getId());
        service.setServiceDates(existingServiceDates.orElse(null));

        return serviceRepository.save(service);
    }

    /** Its service dates go along, so not while a closed plan has some ({@code 409}). */
    public void deleteService(String id) {
        Service service = getService(id);
        serviceDateRepository.findByServiceId(id).orElse(List.of()).stream().map(ServiceDate::getPlan).filter(Objects::nonNull).forEach(PlanService::requireOpen);
        serviceRepository.delete(service);
    }

    private static void validate(ServiceSettings settings) {
        if (!isDayOfYear(settings.getRangeFrom()) || !isDayOfYear(settings.getRangeTo())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Range must be given as MM-DD");
        }
        if (settings.getMandatoryAssignees() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mandatory assignees must not be negative");
        }
        if (settings.getStartTime() == null || settings.getEndTime() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Start and end time are required");
        }
    }

    /** A day of the year as MM-DD; 02-29 is allowed (end of February). */
    static boolean isDayOfYear(String value) {
        if (value == null || !value.matches("\\d{2}-\\d{2}")) {
            return false;
        }
        try {
            MonthDay.parse("--" + value);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }
}
