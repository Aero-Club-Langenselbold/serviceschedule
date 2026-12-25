package de.ct.manager.schedule.operations;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.OperationsAccess;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.RoleSettings;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.RolesRequest;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.ServiceRef;
import de.ct.manager.schedule.service.ServiceRepository;
import de.ct.manager.schedule.user.UserDetailsImpl;
import lombok.extern.slf4j.Slf4j;

/**
 * The operations settings ("Betriebseinstellungen"), kept by operations administrators: which services give the roles
 * of the operations ({@link OperationsRoles}).
 */
@Service
@Slf4j
public class OperationsSettingsService {

    private final OperationsRoleServiceRepository roleServiceRepository;
    private final ServiceRepository serviceRepository;
    private final OperationsRoles roles;
    private final MaintenanceAccess access;

    public OperationsSettingsService(OperationsRoleServiceRepository roleServiceRepository, ServiceRepository serviceRepository, OperationsRoles roles,
            MaintenanceAccess access) {
        this.roleServiceRepository = roleServiceRepository;
        this.serviceRepository = serviceRepository;
        this.roles = roles;
        this.access = access;
    }

    /** Operations administrators (administrators through the role hierarchy). */
    public void requireSettings(UserDetailsImpl currentUser) {
        if (!access.canManageOperations(currentUser)) {
            throw new AccessDeniedException("Operations administrators only");
        }
    }

    @Transactional(readOnly = true)
    public OperationsAccess access(UserDetailsImpl currentUser) {
        return new OperationsAccess(roles.canRunFlightOperations(currentUser), roles.canApproveChecklists(currentUser), access.canManageOperations(currentUser));
    }

    @Transactional(readOnly = true)
    public RoleSettings getRoles(UserDetailsImpl currentUser) {
        requireSettings(currentUser);
        return roleSettings();
    }

    @Transactional
    public RoleSettings saveRoles(RolesRequest request, UserDetailsImpl currentUser) {
        requireSettings(currentUser);
        replace(OperationsRole.FLIGHT_DIRECTOR, request.flightDirectorServiceIds());
        replace(OperationsRole.FLIGHT_INSTRUCTOR, request.flightInstructorServiceIds());
        log.info("User {} set the services of the operations roles", currentUser.getUsername());
        return roleSettings();
    }

    private void replace(OperationsRole role, Set<String> serviceIds) {
        List<de.ct.manager.schedule.service.Service> services = serviceRepository.findAllById(serviceIds);
        if (services.size() != serviceIds.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown service");
        }
        List<OperationsRoleService> existing = roleServiceRepository.findAllByRole(role);
        roleServiceRepository.deleteAll(existing.stream().filter(assignment -> !serviceIds.contains(assignment.getService().getId())).toList());
        roleServiceRepository.flush();
        Set<String> kept = existing.stream().map(assignment -> assignment.getService().getId()).collect(java.util.stream.Collectors.toSet());
        services.stream().filter(service -> !kept.contains(service.getId())).forEach(service -> {
            OperationsRoleService assignment = new OperationsRoleService();
            assignment.setRole(role);
            assignment.setService(service);
            roleServiceRepository.save(assignment);
        });
        roleServiceRepository.flush();
    }

    private RoleSettings roleSettings() {
        List<ServiceRef> services = serviceRepository.findAll().stream().map(OperationsSettingsService::ref)
                .sorted(Comparator.comparing(ServiceRef::name, String.CASE_INSENSITIVE_ORDER)).toList();
        return new RoleSettings(refs(OperationsRole.FLIGHT_DIRECTOR), refs(OperationsRole.FLIGHT_INSTRUCTOR), services);
    }

    private List<ServiceRef> refs(OperationsRole role) {
        return roleServiceRepository.findAllByRole(role).stream().map(assignment -> ref(assignment.getService()))
                .sorted(Comparator.comparing(ServiceRef::name, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    private static ServiceRef ref(de.ct.manager.schedule.service.Service service) {
        return new ServiceRef(service.getId(), service.getServicename());
    }
}
