package de.ct.manager.schedule.plan;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.data.util.Pair;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.itextpdf.kernel.colors.Color;
import com.itextpdf.kernel.colors.DeviceRgb;
import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;

import de.ct.manager.schedule.participant.DateAssignment;
import de.ct.manager.schedule.participant.DateParticipantAvailability;
import de.ct.manager.schedule.participant.DateParticipantAvailabilityRepository;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantAssignment;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.participant.DefaultAvailability;
import de.ct.manager.schedule.participant.MemberStatusService;
import de.ct.manager.schedule.service.Service;
import de.ct.manager.schedule.service.ServiceDate;
import de.ct.manager.schedule.service.ServiceDateRepository;
import de.ct.manager.schedule.service.ServiceRepository;
import de.ct.manager.schedule.util.SavedEntities;
import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;

@org.springframework.stereotype.Service
@Slf4j
public class PlanService {

    private final PlanRepository planRepository;
    private final ServiceRepository serviceRepository;
    private final ServiceDateRepository serviceDateRepository;
    private final DateParticipantAvailabilityRepository dateParticipantAvailabilityRepository;
    private final ParticipantRepository participantRepository;
    private final MemberStatusService memberStatusService;

    public PlanService(PlanRepository planRepository, ServiceDateRepository serviceDateRepository, DateParticipantAvailabilityRepository dateParticipantAvailabilityRepository, ServiceRepository serviceRepository, ParticipantRepository participantRepository,
            MemberStatusService memberStatusService) {
        this.planRepository = planRepository;
        this.serviceDateRepository = serviceDateRepository;
        this.dateParticipantAvailabilityRepository = dateParticipantAvailabilityRepository;
        this.serviceRepository = serviceRepository;
        this.participantRepository = participantRepository;
        this.memberStatusService = memberStatusService;
    }

    public List<Plan> listPlans() {
        return planRepository.findAllByOrderByDateFromDescDateUntilDescNameAsc();
    }

    public Plan getPlan(String id) {
        return planRepository.findById(id).orElseThrow(() -> notFound("Plan"));
    }

    public Plan createOrUpdatePlan(Plan plan) {
        SavedEntities.checkId(plan, planRepository, "Plan");
        if (plan.getEntries() != null) {
            requireParticipants(plan.getEntries());
            requireServices(plan.getEntries().stream().map(PlanEntry::getService));
        }
        if (plan.getServiceDates() != null) {
            requireServices(plan.getServiceDates().stream().map(ServiceDate::getService));
        }
        Plan stored = planRepository.findById(plan.getId()).orElse(null);
        if (stored != null) {
            requireOpen(stored);
        }
        if (plan.getEntries() != null && !plan.getEntries().isEmpty()) {
            List<PlanEntry> entries = new ArrayList<>(plan.getEntries());
            SavedEntities.checkPartIds(entries, stored == null ? null : stored.getEntries());
            plan.setEntries(new HashSet<>(entries)); // a set anew: the hash codes include the ids
        }
        if (plan.getServiceDates() != null && !plan.getServiceDates().isEmpty()) {
            List<ServiceDate> serviceDates = new ArrayList<>(plan.getServiceDates());
            SavedEntities.checkPartIds(serviceDates, stored == null ? null : stored.getServiceDates());
            plan.setServiceDates(new HashSet<>(serviceDates));
        }
        return planRepository.save(plan);
    }

    /** Closes a generated plan; {@code 409} for one without assignment, closing a closed one again changes nothing. */
    @Transactional
    public Plan closePlan(String id) {
        Plan plan = getPlan(id);
        if (!plan.isPublished()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The plan has not been generated");
        }
        plan.setClosed(true);
        return planRepository.save(plan);
    }

    /** Everything that changes a plan asks first: {@code 409} once it is closed. */
    public static void requireOpen(Plan plan) {
        if (plan.isClosed()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The plan is closed");
        }
    }

    private static ResponseStatusException notFound(String what) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, what + " not found");
    }

    private static ResponseStatusException unknown(String what) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown " + what);
    }

    /** The people of entries as they are sent: the foreign keys alone would also accept members of another club. */
    private void requireParticipants(Collection<PlanEntry> entries) {
        Set<String> ids = entries.stream().map(PlanEntry::getParticipant).filter(Objects::nonNull).map(Participant::getId).collect(Collectors.toSet());
        if (!ids.isEmpty() && participantRepository.findAllById(ids).size() != ids.size()) {
            throw unknown("participant");
        }
    }

    private void requireServices(Stream<Service> services) {
        Set<String> ids = services.map(service -> service == null ? "" : service.getId()).collect(Collectors.toSet());
        if (!ids.isEmpty() && serviceRepository.findAllById(ids).size() != ids.size()) {
            throw unknown("service");
        }
    }

    @Transactional
    public void deletePlan(String id) {
        Plan plan = getPlan(id);
        requireOpen(plan);
        dateParticipantAvailabilityRepository.deleteByPlan(plan);
        planRepository.delete(plan);
    }

    public List<ServiceDate> addServiceDates(String planId, List<ServiceDate> serviceDates) {
        Plan plan = planRepository.findById(planId).orElse(null);

        if (plan == null) {
            throw notFound("Plan");
        }

        requireOpen(plan);

        // Fetch existing service dates for the plan
        List<ServiceDate> existingServiceDates = serviceDateRepository.findByPlan(plan).orElse(new ArrayList<>());

        // Create sets for easy comparison
        Set<String> newServiceDateIds = serviceDates.stream().map(ServiceDate::getId).collect(Collectors.toSet());
        Set<String> existingServiceDateIds = existingServiceDates.stream().map(ServiceDate::getId).collect(Collectors.toSet());

        // before anything is deleted
        requireServices(serviceDates.stream().filter(sd -> !existingServiceDateIds.contains(sd.getId())).map(ServiceDate::getService));

        // Identify service dates to delete
        List<ServiceDate> serviceDatesToDelete = existingServiceDates.stream()
            .filter(sd -> !newServiceDateIds.contains(sd.getId()))
            .toList();

        // Delete missing service dates
        serviceDatesToDelete.forEach(sd -> serviceDateRepository.deleteById(sd.getId()));

        // Update existing service dates and add new ones
        for (ServiceDate sd : serviceDates) {
            if (existingServiceDateIds.contains(sd.getId())) {
                // Update existing service date
                ServiceDate existingServiceDate = existingServiceDates.stream()
                    .filter(esd -> esd.getId().equals(sd.getId()))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Service date not found"));
                existingServiceDate.setStartTime(sd.getStartTime());
                existingServiceDate.setEndTime(sd.getEndTime());
                existingServiceDate.setMandatoryAssignees(sd.getMandatoryAssignees());

                serviceDateRepository.save(existingServiceDate);
            } else {
                // Add new service date
                sd.setId(UUID.randomUUID().toString());
                sd.setService(serviceRepository.findById(sd.getService().getId())
                    .orElseThrow(() -> unknown("service")));
                sd.setPlan(plan);
                serviceDateRepository.save(sd);
            }
        }
        return serviceDateRepository.findByPlan(plan).orElse(new ArrayList<>());
    }

    public void deleteServiceDate(String id) {
        ServiceDate serviceDate = serviceDateRepository.findById(id).orElseThrow(() -> notFound("Service date"));
        if (serviceDate.getPlan() != null) {
            requireOpen(serviceDate.getPlan());
        }
        serviceDateRepository.delete(serviceDate);
    }

    /** Whether the answers are all those of this member (linked by e-mail, ignoring case). */
    public boolean areOwnAvailabilities(String username, List<DateParticipantAvailability> dpa) {
        Set<String> ids = dpa.stream().map(da -> da.getParticipant() == null ? "" : da.getParticipant().getId()).collect(Collectors.toSet());
        return participantRepository.findAllById(ids).stream().filter(participant -> username.equalsIgnoreCase(participant.getEmail())).count() == ids.size();
    }

    @Transactional
    public void addDateParticipantAvailability(String planId, List<DateParticipantAvailability> dpa) {
        Plan plan = planRepository.findById(planId).orElse(null);

        if (plan == null) {
            throw notFound("Plan");
        }

        requireOpen(plan);

        // Get all participants from the provided DateParticipantAvailability list
        Set<String> participantIds = dpa.stream()
            .map(da -> da.getParticipant().getId())
            .collect(Collectors.toSet());

        // Delete all DateParticipantAvailability entries for those participants for the given plan
        if (!participantIds.isEmpty()) {
            dateParticipantAvailabilityRepository.deleteByPlanAndParticipantIds(plan, participantIds);
        }

        // one query for all participants instead of one per entry
        Map<String, Participant> participants = participantRepository.findAllById(participantIds).stream()
            .collect(Collectors.toMap(Participant::getId, participant -> participant));
        // requested services by id: the request may carry only the id
        Set<String> serviceIds = dpa.stream()
            .map(DateParticipantAvailability::getRequestedService)
            .filter(service -> service != null && service.getId() != null)
            .map(Service::getId)
            .collect(Collectors.toSet());
        Map<String, Service> services = serviceRepository.findAllById(serviceIds).stream()
            .collect(Collectors.toMap(Service::getId, service -> service));
        dpa.forEach(da -> {
            // always a new row, whatever is sent: the former ones are deleted above
            da.setId(UUID.randomUUID().toString());
            da.setVersion(null);
            da.setPlan(plan);
            Participant participant = participants.get(da.getParticipant().getId());
            if (participant == null) {
                throw unknown("participant");
            }
            da.setParticipant(participant);
            if (da.getRequestedService() != null) {
                Service service = services.get(da.getRequestedService().getId());
                if (service == null) {
                    throw unknown("service");
                }
                da.setRequestedService(service);
            }
        });

        dateParticipantAvailabilityRepository.saveAll(dpa);
    }

    public void deleteDateParticipantAvailability(String id) {
        dateParticipantAvailabilityRepository.deleteById(id);
    }

    public List<DateParticipantAvailability> getDateParticipantAvailability(String planId) {
        Plan plan = getPlan(planId);

        return dateParticipantAvailabilityRepository.findByPlan(plan).orElse(new ArrayList<>());
    }

    public List<DateParticipantAvailability> getDateParticipantAvailability(String planId, String userId) {
        Plan plan = getPlan(planId);

        return dateParticipantAvailabilityRepository.findByPlanAndParticipantId(plan, userId);
    }

    /**
     * Everything the availability matrix of a plan needs, compact: the dates of the plan, the members on the plans (at
     * least one service) with their default answer and the saved answers as ids. Members without services are left
     * out, also when they answered earlier.
     */
    public AvailabilityMatrix getAvailabilityMatrix(String planId) {
        Plan plan = planRepository.findById(planId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Plan not found"));
        List<LocalDate> dates = serviceDateRepository.findByPlan(plan).orElse(new ArrayList<>()).stream()
            .map(ServiceDate::getDate)
            .distinct()
            .sorted()
            .toList();
        MemberStatusService.Rules rules = memberStatusService.rules();
        List<AvailabilityMatrix.Member> members = participantRepository.findAllOnSchedule().stream()
            .map(participant -> new AvailabilityMatrix.Member(participant.getId(), participant.getFirstname(), participant.getLastname(),
                participant.getParticipantServices().stream().map(ps -> ps.getService().getId()).toList(),
                rules.defaultAvailability(participant)))
            .toList();
        Set<String> memberIds = members.stream().map(AvailabilityMatrix.Member::id).collect(Collectors.toSet());
        List<AvailabilityMatrix.Answer> answers = dateParticipantAvailabilityRepository.findAnswersByPlan(plan).stream()
            .filter(answer -> memberIds.contains(answer.participantId()))
            .toList();
        return new AvailabilityMatrix(plan.isClosed(), dates, members, answers);
    }

    public List<DateParticipantAvailability> getDateParticipantAvailability(String planId, String date, String serviceId) {
        Plan plan = getPlan(planId);

        return dateParticipantAvailabilityRepository.findByPlan(plan).orElse(new ArrayList<>()).stream()
            .filter(dpa -> dpa.getDate().toString().equals(date) &&
                dpa.getParticipant().getServices().stream().anyMatch(service -> service.getId().equals(serviceId)))
            .toList();
    }

    public List<ServiceDate> listServiceDatesByPlan(String planId) {
        Plan plan = planRepository.findById(planId).orElse(null);

        if (plan == null) {
            throw notFound("Plan");
        }

        return serviceDateRepository.findByPlan(plan).orElse(new ArrayList<>());
    }

    /** Light yellow background of the rows of days with a comment. */
    private static final Color COMMENTED_DAY_BACKGROUND = new DeviceRgb(255, 241, 194);

    /**
     * The plan as PDF table, a row per day. Days with a comment ({@code dayComments}, see {@link PlanDayCommentService})
     * show it below the date and the whole row is highlighted. {@code header} (club and plan) comes first.
     */
    public byte[] generatePlanPDF(String id, Map<LocalDate, String> dayComments, PlanPdfHeader header) {
        Plan plan = planRepository.findById(id).orElse(null);

        if (plan == null) {
            throw notFound("Plan");
        }

        // create PDF from plan
        try (ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PdfWriter writer = new PdfWriter(outputStream);
            PdfDocument pdf = new PdfDocument(writer);
            PageSize pageSize = new PageSize(PageSize.A4.rotate());
            Document document = new Document(pdf, pageSize);
            header.addTo(document, pdf, plan);
            List<Service> services = plan.getAllServices();

            Table table = new Table(services.size() + 1);
            table.setWidth(pageSize.getWidth() - document.getLeftMargin() - document.getRightMargin());
            // add service headers
            Cell dateHeaderCell = new Cell().add(new Paragraph("Datum"));
            dateHeaderCell.setWidth(100);
            dateHeaderCell.setBackgroundColor(com.itextpdf.kernel.colors.ColorConstants.LIGHT_GRAY);
            table.addHeaderCell(dateHeaderCell);
            for (Service service : services) {
                Cell headerCell = new Cell().add(new Paragraph(service.getServicename()));
                headerCell.setWidth((pageSize.getWidth() - document.getLeftMargin() - document.getRightMargin() - 100) / services.size());
                headerCell.setBackgroundColor(com.itextpdf.kernel.colors.ColorConstants.LIGHT_GRAY);
                table.addHeaderCell(headerCell);
            }

            // add date rows and contents
            DateTimeFormatter df = DateTimeFormatter.ofPattern("EE,\r\n dd.MM.yyyy", Locale.GERMAN);
            PdfFont commentFont = PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD);
            for (LocalDate date : plan.getAllDates()) {
                String dayComment = dayComments.get(date);
                Color rowBackground = dayComment != null ? COMMENTED_DAY_BACKGROUND : null;
                Cell cell = new Cell();
                cell.setKeepTogether(true);
                cell.add(new Paragraph(df.format(date)));
                if (dayComment != null) {
                    cell.add(new Paragraph(dayComment).setFont(commentFont).setFontSize(9).setMarginTop(4));
                }
                table.addCell(withBackground(cell, rowBackground));
                for (Service service : services) {
                    // Find the PlanEntry with the matching service and start date
                    List<PlanEntry> matchingEntries = plan.getEntries().stream()
                        .filter(entry -> {
                            boolean serviceMatches = entry.getService().getId().equals(service.getId());
                            boolean dateMatches = entry.getStartTime().toLocalDate().equals(date);
                            return serviceMatches && dateMatches;
                        })
                        .toList();

                    // Add service data cell
                    if (matchingEntries != null) {
                        StringBuilder participantNames = new StringBuilder();
                        for (PlanEntry e : matchingEntries) {
                            participantNames.append(exportName(e) + "\r\n");
                        }
                        Cell c = new Cell();
                        c.setKeepTogether(true);
                        table.addCell(withBackground(c.add(new Paragraph(participantNames.toString())), rowBackground));
                    } else {
                        Cell c = new Cell();
                        c.setKeepTogether(true);
                        table.addCell(withBackground(c.add(new Paragraph("-")), rowBackground));
                    }
                }
            }

            document.add(table);
            document.close();

            return outputStream.toByteArray();
        } catch (Exception e) {
            log.error("Error creating PDF: {}", e.getMessage());
            throw new RuntimeException("Error generating PDF", e);
        }
    }

    private static Cell withBackground(Cell cell, Color background) {
        return background != null ? cell.setBackgroundColor(background) : cell;
    }

    public byte[] generatePlanCSV(String planId, String serviceId) {
        String csvSeparator = ";";
        Plan plan = getPlan(planId);
        Service service = serviceRepository.findById(serviceId).orElseThrow(() -> notFound("Service"));

        StringBuilder csvBuilder = new StringBuilder();
        csvBuilder.append("Dienstbezeichnung" + csvSeparator + "Dienstbeginn" + csvSeparator + "Dienstende" + csvSeparator + "Max. Personen" + csvSeparator + "Person" + csvSeparator + "Person2" + csvSeparator + csvSeparator + "\r\n");

        // Group plan entries by startTime, endTime, and service
        Map<LocalDateTime, List<PlanEntry>> groupedEntries = plan.getEntries().stream()
            .filter(planEntry -> planEntry.getService().getId().equals(serviceId))
            .collect(Collectors.groupingBy(PlanEntry::getStartTime));

        groupedEntries = groupedEntries.entrySet().stream()
            .sorted(Map.Entry.comparingByKey())
            .collect(Collectors.toMap(
                Map.Entry::getKey,
                Map.Entry::getValue,
                (oldValue, newValue) -> oldValue,
                LinkedHashMap::new
            ));
        groupedEntries.forEach((key, entries) -> {
            PlanEntry firstEntry = entries.get(0);
            String startTime = firstEntry.getStartTime().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"));
            String endTime = firstEntry.getEndTime().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"));

            // Add the service name, start time, end time, and number of participants
            csvBuilder
                .append(service.getServicename()).append(csvSeparator)
                .append(startTime).append(csvSeparator)
                .append(endTime).append(csvSeparator)
                .append(entries.size()).append(csvSeparator); // Number of participants

            // Add participants' names
            for (int i = 0; i < entries.size(); i++) {
                csvBuilder.append(exportName(entries.get(i)));
                csvBuilder.append(csvSeparator);
            }

            csvBuilder.append("\r\n");
        });

        return csvBuilder.toString().getBytes();
    }

    @Transactional
    public Plan generatePlan(String planId) {
        Plan plan = planRepository.findById(planId).orElse(null);

        if (plan == null) {
            throw notFound("Plan");
        }

        requireOpen(plan);

        List<ServiceDate> serviceDates = serviceDateRepository.findByPlan(plan).orElse(new ArrayList<>());

        if (serviceDates == null || serviceDates.isEmpty()) {
            throw new IllegalArgumentException("No services and dates provided");
        }

        // delete existing planEntries for this plan
        plan.getEntries().clear();

        // if a participant has no availability set (they did not report any), all serviceDates are available by default
        generateAvailabilitiesForPlan(plan, serviceDates);

        List<ParticipantAssignment> availability = getAvailabilityForPlan(plan);
        // members who did fewer services per plan before come first among otherwise equal candidates
        PlanHistory history = history(plan);
        availability.forEach(pa -> pa.setHistoryAverage(history.average(pa.getParticipant().getId())));

        Set<PlanEntry> planEntries = new HashSet<>();
        List<DateAssignment> dateAssignments = generateDateAssignments(serviceDates, availability);
        List<Service> services = serviceRepository.findAll();

        // to avoid wanting to assign services that are not even in the plan, remove those from the participants
        services.forEach(service -> {
            if (!doesServiceHaveAvailableDates(service, dateAssignments)) {
                removeFromAvailableServices(availability, service);
            }
        });

        while (dateAssignments.stream().anyMatch(da -> da.getPossibleAssignees() > 0 || (!da.isExhausted() && da.getAssignedParticipants().size() < da.getServiceDate().getMandatoryAssignees()))) {
            try {
                // assign the next date given the smallest number of possible assignees
                Optional<List<PlanEntry>> entries = assignDate(availability, dateAssignments);
                if (entries.isEmpty()) {
                    // nobody may take the date (it is exhausted now): leave it unfilled and go on with the others
                    log.warn("No assignment possible for a date, it stays unfilled");
                    continue;
                }
                planEntries.addAll(entries.get());
                log.trace("Assignment made");
                dateAssignments.forEach(da -> log.trace(da.toString()));
            } catch (IllegalArgumentException e) {
                log.error("No assignment possible for date: {}", e.getMessage());
                break;
            }
        }

        // even out the number of services afterwards; the greedy assignment above stays as it is (see PlanBalancer)
        List<PlanEntry> entries = new ArrayList<>(planEntries);
        int moves = PlanBalancer.balance(entries, serviceDates, dateParticipantAvailabilityRepository.findByPlan(plan).orElse(new ArrayList<>()), history);
        log.debug("Balancing moved {} plan entries", moves);

        plan.getEntries().addAll(entries);
        entries.forEach(pe -> pe.setPlan(plan));
        plan.setPublished(true);

        return planRepository.save(plan);
    }

    /** Services per plan of every member in the published plans that started before this one (see {@link PlanHistory}). */
    private PlanHistory history(Plan plan) {
        LocalDate before = plan.getDateFrom() != null ? plan.getDateFrom() : HISTORY_WITHOUT_START;
        return PlanHistory.of(planRepository.findHistoryEntries(plan, before), planRepository.findHistoryAnswers(plan, before));
    }

    /** A plan without start compares with every earlier plan. */
    private static final LocalDate HISTORY_WITHOUT_START = LocalDate.of(9999, 12, 31);

    /**
     * The services of the plan with fewer assigned people than required, ordered by day and service name.
     */
    @Transactional
    public List<UnfilledServiceDate> getUnfilledServiceDates(String planId) {
        Plan plan = planRepository.findById(planId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Plan not found"));

        Map<String, Long> assigned = plan.getEntries().stream()
            .collect(Collectors.groupingBy(entry -> entry.getDate() + "|" + entry.getService().getId(), Collectors.counting()));

        return serviceDateRepository.findByPlan(plan).orElse(List.of()).stream()
            .map(serviceDate -> {
                LocalDate date = serviceDate.getDate();
                int count = assigned.getOrDefault(date + "|" + serviceDate.getService().getId(), 0L).intValue();
                return new UnfilledServiceDate(date, serviceDate.getService().getId(), serviceDate.getService().getServicename(),
                    serviceDate.getStartTime(), serviceDate.getEndTime(), serviceDate.getMandatoryAssignees(), count);
            })
            .filter(unfilled -> unfilled.assigned() < unfilled.required())
            .sorted(Comparator.comparing(UnfilledServiceDate::date).thenComparing(UnfilledServiceDate::servicename, String.CASE_INSENSITIVE_ORDER))
            .toList();
    }

    /** Exports are German only; an entry of a removed participant keeps their name, else it is unknown. */
    private static String exportName(PlanEntry entry) {
        String name = entry.getDisplayName();
        return name != null ? name : UNKNOWN_PARTICIPANT;
    }

    static final String UNKNOWN_PARTICIPANT = "Unbekannter Benutzer";

    @Transactional
    public List<PlanEntry> updatePlanEntry(String planId, List<PlanEntry> planEntries) {
        Plan plan = getPlan(planId);
        requireOpen(plan);
        List<PlanEntry> newEntries = new ArrayList<>();
        requireParticipants(planEntries);

        planEntries.forEach(planEntry -> {
            serviceRepository.findById(planEntry.getService().getId())
                    .ifPresentOrElse(planEntry::setService, () -> {
                        throw unknown("service");
                    });
            // delete plan entries for given date and service
            List<PlanEntry> existingEntries = plan.getEntries().stream()
                .filter(pe -> pe.getService().getId().equals(planEntry.getService().getId()) && pe.getDate().equals(planEntry.getDate()))
                .toList();

            plan.getEntries().removeAll(existingEntries);
        });

        planEntries.forEach(planEntry -> {
            planEntry.setId(UUID.randomUUID().toString());
            planEntry.setPlan(plan);
            // an entry keeps the name only while it has no participant (it belonged to one that was removed)
            if (planEntry.getParticipant() != null) {
                planEntry.setParticipantName(null);
            }

            plan.getEntries().add(planEntry);
            newEntries.add(planEntry);
        });

        planRepository.save(plan);

        return newEntries;
    }

    public List<Service> getAvailableServices(String planId, String date) {
        Plan plan = getPlan(planId);
        List<ServiceDate> serviceDates = serviceDateRepository.findByPlan(plan).orElseThrow().stream()
            .filter(sd -> sd.getDate().toString().equals(date))
            .toList();
        List<Service> availableServices = new ArrayList<>();

        for (ServiceDate serviceDate : serviceDates) {
            availableServices.add(serviceDate.getService());
        }

        return availableServices.stream()
            .distinct()
            .sorted(Comparator.comparing(Service::getServicename))
            .toList();
    }

    private Optional<List<PlanEntry>> assignDate(List<ParticipantAssignment> availability, List<DateAssignment> dateAssignments) {
        List<PlanEntry> pe = new ArrayList<>();

        // get the smallest number > 0 of possible assignees
        Optional<DateAssignment> daMin = dateAssignments.stream()
            .filter(da -> da.getPossibleAssignees() > 0)
            .min(Comparator.comparingInt(DateAssignment::getPossibleAssignees));

        DateAssignment da;
        List<ParticipantAssignment> availableParticipants;
        boolean didViolateThreshold = false;

        if (!daMin.isEmpty()) {
            da = daMin.get();
            availableParticipants = getAvailableParticipantsForServiceAndDate(da, availability, false);
        } else {
            // if any unassigned date has no more assignable candidates, ignore threshold
            daMin = dateAssignments.stream()
                .filter(d -> d.getPossibleAssignees() == 0 && !d.isExhausted() && d.getAssignedParticipants().size() < d.getServiceDate().getMandatoryAssignees())
                .findFirst();
            da = daMin.get();
            availableParticipants = getAvailableParticipantsForServiceAndDate(da, availability, true);
            didViolateThreshold = true;
        }

        // only the places still open: a date that is processed again must not get more people than it needs
        int openPlaces = da.getServiceDate().getMandatoryAssignees() - da.getAssignedParticipants().size();
        for (int i = 0;i < openPlaces;i++) {
            if (availableParticipants.isEmpty() && !didViolateThreshold) {
                // violate threshold if no participant is available
                availableParticipants = getAvailableParticipantsForServiceAndDate(da, availability, true);
            }
            if (availableParticipants.isEmpty()) {
                // if even after a threshold violation no participant is available, don't assign anybody
                log.warn("No more participants available for date: {}", da.getServiceDate().getDate());
                break;
            }
            pe.add(generatePlanEntry(da.getServiceDate(), availableParticipants, da));
        }

        if (pe.isEmpty()) {
            da.setExhausted(true);
        }

        // reset counters for all date assignments and recalculate
        dateAssignments.forEach(d -> {
            d.setPossibleAssignees(0);
            calculateAvailability(availability, d);
        });

        if (pe.isEmpty()) {
            return Optional.empty();
        }

        if (!doesServiceHaveAvailableDates(da.getServiceDate().getService(), dateAssignments)) {
            removeFromAvailableServices(availability, da.getServiceDate().getService());
        }

        return Optional.of(pe);
    }

    private boolean doesServiceHaveAvailableDates(Service service, List<DateAssignment> dateAssignments) {
        return dateAssignments.stream()
            .anyMatch(da -> da.getServiceDate().getService().getId().equals(service.getId()) && da.getPossibleAssignees() > 0);
    }

    private void removeFromAvailableServices(List<ParticipantAssignment> availability, Service service) {
        for (ParticipantAssignment pa : availability) {
            pa.removeFromAvailableServices(service);
        }
    }

    private List<DateAssignment> generateDateAssignments(List<ServiceDate> serviceDates, List<ParticipantAssignment> availability) {
        List<DateAssignment> dateAssignments = new ArrayList<>();

        for (ServiceDate serviceDate : serviceDates) {
            DateAssignment da = new DateAssignment(serviceDate);

            calculateAvailability(availability, da);

            dateAssignments.add(da);
        }

        // sort list by smallest possible number of assignees
        return dateAssignments.stream()
            .sorted(Comparator.comparingInt(da -> da.getPossibleAssignees()))
            .toList();
    }

    private void calculateAvailability(List<ParticipantAssignment> availability, DateAssignment da) {
        // count all participants available at that date for that service
        for (ParticipantAssignment pa : availability) {
            LocalDate serviceDate = da.getServiceDate().getDate();
            boolean isAvailable = pa.getDatesAvailable().stream()
                .anyMatch(date -> date.equals(serviceDate));
            boolean isRequested = pa.getDatesRequested().stream()
                .map(pair -> Map.entry(
                    pair.getFirst(),
                    pair.getSecond()))
                .anyMatch(pair -> pair.getKey().equals(serviceDate) && pair.getValue().getId().equals(da.getServiceDate().getService().getId()));
            // if somebody has requested this date, this service will be given to that participant (unless the maximum
            // of this kind of service is reached: requests never exceed it)
            if (isRequested && pa.getParticipant().getServices().contains(da.getServiceDate().getService()) && pa.mayTake(da.getServiceDate())) {
                // this is not correct if more than one participant can be assigned to this service and date
                // however this is used to prioritize this date so that requests are fulfilled first
                // TODO: handle requests first, then handle rest
                da.setPossibleAssignees(1);
                break;
            }
            else if (isAvailable && pa.getParticipant().getServices().contains(da.getServiceDate().getService()) && pa.mayTake(da.getServiceDate())) {
                da.setPossibleAssignees(da.getPossibleAssignees() + 1);
            }
        }

        // set available participants to zero if assignment has already been made or nobody may take the date
        if (da.isExhausted() || da.getAssignedParticipants().size() >= da.getServiceDate().getMandatoryAssignees()) {
            da.setPossibleAssignees(0);
        }
    }

    private List<ParticipantAssignment> getAvailableParticipantsForServiceAndDate(DateAssignment dateAssignment, List<ParticipantAssignment> availability, boolean includeThreshold) {
        List<ParticipantAssignment> availableParticipants = new CopyOnWriteArrayList<>();

        for (ParticipantAssignment pa : availability) {
            if (isParticipantAvailableForServiceAndDate(pa, dateAssignment) ||
                (includeThreshold && isParticipantAvailableForServiceAndDateOutsideThreshold(pa, dateAssignment))) {
                availableParticipants.add(pa);
            }
        }

        return availableParticipants;
    }

    private boolean isParticipantAvailableForServiceAndDate(ParticipantAssignment pa, DateAssignment dateAssignment) {
        if (!mayAssignMinor(pa, dateAssignment)) {
            return false;
        }

        LocalDate serviceDate = dateAssignment.getServiceDate().getDate();
        boolean isAvailable = pa.getDatesAvailable().stream()
            .anyMatch(date -> date.equals(serviceDate));
        boolean isRequested = pa.getDatesRequested().stream()
            .map(pair -> Map.entry(
                pair.getFirst(),
                pair.getSecond()))
            .anyMatch(pair -> pair.getKey().equals(serviceDate) && pair.getValue().getId().equals(dateAssignment.getServiceDate().getService().getId()));

        // participant is available if: service is available, date is available, and next service to assign is the same as the service of the date
        return pa.getParticipant().getServices().contains(dateAssignment.getServiceDate().getService()) &&
            (isAvailable || isRequested) &&
            pa.canAssignService(dateAssignment.getServiceDate());
    }

    private boolean isParticipantAvailableForServiceAndDateOutsideThreshold(ParticipantAssignment pa, DateAssignment dateAssignment) {
        if (!mayAssignMinor(pa, dateAssignment)) {
            return false;
        }

        LocalDate serviceDate = dateAssignment.getServiceDate().getDate();
        boolean isAvailable = pa.getDatesAvailable().stream()
            .anyMatch(date -> date.equals(serviceDate));
        boolean isRequested = pa.getDatesRequested().stream()
            .map(pair -> Map.entry(
                pair.getFirst(),
                pair.getSecond()))
            .anyMatch(pair -> pair.getKey().equals(serviceDate) && pair.getValue().getId().equals(dateAssignment.getServiceDate().getService().getId()));
        boolean isInThreshold = pa.getDatesWithinAssignmentThreshold().stream()
            .anyMatch(date -> date.equals(serviceDate));

        return pa.getParticipant().getServices().contains(dateAssignment.getServiceDate().getService()) && (isAvailable || isRequested || isInThreshold)
            && pa.mayTake(dateAssignment.getServiceDate());
    }

    /**
     * Whether the participant is old enough to do the service of the date alone, i.e. has reached the minimum age of
     * the service on that day. Only such participants accompany younger ones (formerly the fixed age of 18).
     */
    private static boolean mayServeAlone(Participant participant, ServiceDate serviceDate) {
        Integer minimumAge = serviceDate.getService().getMinimumAge();
        return participant.getAgeAtDate(serviceDate.getDate())
            >= (minimumAge != null ? minimumAge : Service.DEFAULT_MINIMUM_AGE);
    }

    private boolean mayAssignMinor(ParticipantAssignment pa, DateAssignment dateAssignment) {
        boolean adultAssignedOrMoreThanOneSlotsAvailable = dateAssignment.getAssignedParticipants().stream()
            .anyMatch(p -> mayServeAlone(p, dateAssignment.getServiceDate())) ||
            dateAssignment.getAssignedParticipants().isEmpty();

        if (dateAssignment.getServiceDate().getMandatoryAssignees() == 1 && !mayServeAlone(pa.getParticipant(), dateAssignment.getServiceDate())) {
            return false;
        }
        // if either the other slot is still open or taken by an adult, the participant is available
        if (dateAssignment.getServiceDate().getMandatoryAssignees() >= 2 && !adultAssignedOrMoreThanOneSlotsAvailable) {
            return false;
        }

        log.trace("Participant {} may be assigned to date {}, age at date: {}", pa.getParticipant().getEmail(), dateAssignment.getServiceDate().getDate(), pa.getParticipant().getAgeAtDate(dateAssignment.getServiceDate().getDate()));

        return true;
    }

    private PlanEntry generatePlanEntry(ServiceDate serviceDate, List<ParticipantAssignment> availableParticipants, DateAssignment dateAssignment) {
        PlanEntry planEntry = new PlanEntry();
        planEntry.setService(serviceDate.getService());

        LocalDate localDate = serviceDate.getDate();

        planEntry.setStartTime(localDate.atTime(serviceDate.getStartTime()));
        planEntry.setEndTime(localDate.atTime(serviceDate.getEndTime()));

        // pick candidates with special requests for this date first
        ParticipantAssignment selectedParticipant = availableParticipants.stream()
            .filter(pa -> !pa.getDatesRequested().isEmpty() && pa.getDatesRequested().stream()
                .anyMatch(pair -> pair.getFirst().equals(serviceDate.getDate()) && pair.getSecond().getId().equals(serviceDate.getService().getId())))
            .min(Comparator.comparingInt(pa -> pa.getDatesAssigned().size()))
            .orElse(null);

        log.trace("Selected participant as requested {}", selectedParticipant == null ? "null" : selectedParticipant.getParticipant().getEmail());
        // pick the participant with the least possible assignment dates
        // and fewest assignments so far
        if (selectedParticipant == null) {
            selectedParticipant = getLeastOffensiveParticipant(availableParticipants, dateAssignment);
        }

        if (selectedParticipant.assignDate(serviceDate.getDate(), serviceDate.getService())) {
            planEntry.setParticipant(selectedParticipant.getParticipant());
            dateAssignment.getAssignedParticipants().add(selectedParticipant.getParticipant());
            log.trace("Selected participant: {}, assignments available: {}, assignments made: {}", selectedParticipant.getParticipant().getEmail(), selectedParticipant.getDatesAvailable().size(), selectedParticipant.getDatesAssigned().size());

            // remove all other minors (below the minimum age of the service) from availability list if one minor is assigned
            if (!mayServeAlone(selectedParticipant.getParticipant(), serviceDate)) {
                availableParticipants.removeIf(pa -> !mayServeAlone(pa.getParticipant(), serviceDate));
            }
            availableParticipants.remove(selectedParticipant);
        }

        return planEntry;
    }

    private ParticipantAssignment getLeastOffensiveParticipant(List<ParticipantAssignment> availableParticipants, DateAssignment dateAssignment) {
        // fewest services of this kind, then most missing to the minimum of this kind, then fewest services per plan
        // before (history); if more than one participants match these criteria pick the one whose closest assignment
        // is farthest from the chosen date
        LocalDate chosenDate = dateAssignment.getServiceDate().getDate();
        Service service = dateAssignment.getServiceDate().getService();

        return availableParticipants.stream()
            .min(Comparator.comparingInt((ParticipantAssignment pa) -> pa.assigned(service))
                .thenComparingInt(pa -> pa.assigned(service) - pa.minimum(service))
                .thenComparingDouble(ParticipantAssignment::getHistoryAverage)
                .thenComparing(Comparator.comparingLong((ParticipantAssignment pa) -> pa.getDatesAssigned().stream()
                    .mapToLong(assignedDate -> Math.abs(assignedDate.toEpochDay() - chosenDate.toEpochDay()))
                    .min()
                    .orElse(Long.MAX_VALUE)).reversed()))
            .orElseThrow(() -> new IllegalArgumentException("No available participants"));
    }

    private List<ParticipantAssignment> getAvailabilityForPlan(Plan plan) {
        List<DateParticipantAvailability> availabilities = this.dateParticipantAvailabilityRepository.findByPlan(plan).orElse(new ArrayList<>());
        List<ParticipantAssignment> availability = new ArrayList<>();

        for (DateParticipantAvailability dpa : availabilities) {
            Optional<ParticipantAssignment> existingAssignment = availability.stream()
                .filter(pa -> pa.getParticipant().equals(dpa.getParticipant()))
                .findFirst();

            if (existingAssignment.isPresent()) {
                if (dpa.getRequestedService() != null) {
                    existingAssignment.get().getDatesRequested().add(Pair.of(dpa.getDate(), dpa.getRequestedService()));
                } else {
                    existingAssignment.get().getDatesAvailable().add(dpa.getDate());
                }
            } else {
                ParticipantAssignment pa = new ParticipantAssignment(dpa.getParticipant(), new ArrayList<>(), new ArrayList<>());
                if (dpa.getRequestedService() != null) {
                    pa.getDatesRequested().add(Pair.of(dpa.getDate(), dpa.getRequestedService()));
                } else {
                    pa.getDatesAvailable().add(dpa.getDate());
                }
                availability.add(pa);
            }
        }

        return availability;
    }

    /**
     * Members on the plans (at least one service) who did not answer and whose default answer is "I can" are available
     * on every date of the plan; everybody else who did not answer is not.
     */
    private void generateAvailabilitiesForPlan(Plan plan, List<ServiceDate> serviceDates) {
        List<Participant> participants = participantRepository.findAll();
        Set<String> answered = dateParticipantAvailabilityRepository.findByPlan(plan).orElse(new ArrayList<>()).stream()
            .map(dpa -> dpa.getParticipant().getId())
            .collect(Collectors.toSet());
        MemberStatusService.Rules rules = memberStatusService.rules();

        participants.forEach(p -> {
            if (!p.isOnSchedule() || rules.defaultAvailability(p) != DefaultAvailability.AVAILABLE || answered.contains(p.getId())) {
                return;
            }

            List<DateParticipantAvailability> availabilities = new ArrayList<>();
            for (ServiceDate sd : serviceDates) {
                DateParticipantAvailability dpa = new DateParticipantAvailability();
                dpa.setParticipant(p);
                dpa.setPlan(plan);
                dpa.setDate(sd.getDate());
                availabilities.add(dpa);
            }
            dateParticipantAvailabilityRepository.saveAll(availabilities);
        });
    }
}
