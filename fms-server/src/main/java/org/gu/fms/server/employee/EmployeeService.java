package org.gu.fms.server.employee;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.employee.Employee;
import org.gu.fms.domain.employee.EmployeeRules;
import org.gu.fms.domain.employee.EmployeeStatus;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.server.account.MembershipEntity;
import org.gu.fms.server.account.MembershipRepository;
import org.gu.fms.server.account.UserAccountEntity;
import org.gu.fms.server.account.UserAccountRepository;
import org.gu.fms.server.employee.api.EmployeeMember;
import org.gu.fms.server.employee.api.EmployeeRequest;
import org.gu.fms.server.employee.api.EmployeeView;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.audit.AuditLog;
import org.gu.fms.server.platform.crud.Inputs;
import org.gu.fms.server.platform.error.NotFoundException;
import org.gu.fms.server.platform.error.StaleDataException;
import org.gu.fms.server.platform.security.AuthenticatedUser;
import org.gu.fms.server.settings.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Employees other than drivers (ADR SaaS-009, Basic): a fixed monthly salary, the same contributions and ITS as a
 * driver. A member of the organisation (the owner included: he may pay himself a salary) can be linked to his record;
 * staff without access (mechanic, guard) have none. Salaries are personal data: read and changed by the payroll roles
 * only ({@link ModuleArea#PAYROLL}: owner and accountant). Never deleted: an employee leaves with an end date.
 */
@Service
@Transactional(readOnly = true)
public class EmployeeService {

    static final String AUDIT_TYPE = "employee";

    private final EmployeeRepository employees;
    private final MembershipRepository memberships;
    private final UserAccountRepository users;
    private final OrganizationService organisations;
    private final SettingsAccess access;
    private final AuditLog audit;
    private final Clock clock;

    public EmployeeService(EmployeeRepository employees, MembershipRepository memberships, UserAccountRepository users,
                           OrganizationService organisations, SettingsAccess access, AuditLog audit, Clock clock) {
        this.employees = employees;
        this.memberships = memberships;
        this.users = users;
        this.organisations = organisations;
        this.access = access;
        this.audit = audit;
        this.clock = clock;
    }

    public List<EmployeeView> list() {
        requireRead();
        OrganizationEntity org = organisations.current();
        Members members = members(org);
        return employees.findByOrganisationIdOrderByLastNameAscFirstNameAsc(org.getId()).stream()
                .map(e -> view(e, org, members)).toList();
    }

    /**
     * Members that a record can be linked to (the team list is the owner's only, the accountant also keeps
     * employees): each with the employee record already linked to him, if any.
     */
    public List<EmployeeMember> members() {
        requireRead();
        OrganizationEntity org = organisations.current();
        Members members = members(org);
        Long self = currentUserId();
        Map<Long, Long> linked = new java.util.HashMap<>();
        employees.findByOrganisationIdOrderByLastNameAscFirstNameAsc(org.getId()).stream()
                .filter(e -> e.getUserId() != null).forEach(e -> linked.put(e.getUserId(), e.getId()));
        return members.roles().keySet().stream()
                .map(id -> new EmployeeMember(id, members.names().get(id), members.roles().get(id), id.equals(self),
                        linked.get(id)))
                .sorted(java.util.Comparator.comparing(EmployeeMember::fullName,
                        java.util.Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();
    }

    public EmployeeView get(long id) {
        requireRead();
        OrganizationEntity org = organisations.current();
        return view(load(org, id), org, members(org));
    }

    /** Employees paid for a month (payroll). */
    public List<Employee> payable(OrganizationEntity org, java.time.YearMonth period) {
        return employees.findByOrganisationIdOrderByLastNameAscFirstNameAsc(org.getId()).stream()
                .map(e -> e.toDomain(org.currencyUnit()))
                .filter(e -> e.payableIn(period))
                .toList();
    }

    /** Sum of the monthly salaries of the active employees (share-out of the salaries fund). */
    public long activeMonthlySalaries(OrganizationEntity org, LocalDate day) {
        return employees.findByOrganisationIdOrderByLastNameAscFirstNameAsc(org.getId()).stream()
                .map(e -> e.toDomain(org.currencyUnit()))
                .filter(e -> e.status() == EmployeeStatus.ACTIVE && !e.hireDate().isAfter(day)
                        && (e.endDate() == null || !e.endDate().isBefore(day)))
                .mapToLong(e -> e.monthlySalary().minor())
                .sum();
    }

    /** Employees employed on a day (envelopes: their share of the day). */
    public List<Employee> employedOn(OrganizationEntity org, LocalDate day) {
        return employees.findByOrganisationIdOrderByLastNameAscFirstNameAsc(org.getId()).stream()
                .map(e -> e.toDomain(org.currencyUnit()))
                .filter(e -> e.status() == EmployeeStatus.ACTIVE && !e.hireDate().isAfter(day)
                        && (e.endDate() == null || !e.endDate().isBefore(day)))
                .toList();
    }

    public Employee domain(OrganizationEntity org, long id) {
        return load(org, id).toDomain(org.currencyUnit());
    }

    @Transactional
    public EmployeeView create(EmployeeRequest r) {
        access.requireEdit(ModuleArea.PAYROLL);
        OrganizationEntity org = organisations.current();
        Employee e = EmployeeRules.normalize(toDomain(r, null, 0, org.currencyUnit()));
        List<FieldError> errors = new ArrayList<>(EmployeeRules.validate(e, organisations.today(org)));
        checkUser(org, e.userId(), null, errors);
        ValidationException.throwIfAny(errors);
        Instant now = clock.instant();
        EmployeeEntity entity = new EmployeeEntity(org.getId(), now);
        entity.apply(e, now);
        entity = employees.saveAndFlush(entity);
        EmployeeView view = view(entity, org, members(org));
        audit.created(AUDIT_TYPE, entity.getId(), snapshot(view));
        return view;
    }

    @Transactional
    public EmployeeView update(long id, EmployeeRequest r) {
        access.requireEdit(ModuleArea.PAYROLL);
        OrganizationEntity org = organisations.current();
        EmployeeEntity entity = load(org, id);
        if (r.version() == null || r.version() != entity.getVersion()) {
            throw new StaleDataException(AUDIT_TYPE, id, r.version() == null ? -1 : r.version());
        }
        Members members = members(org);
        EmployeeView before = view(entity, org, members);
        Employee e = EmployeeRules.normalize(toDomain(r, id, entity.getVersion(), org.currencyUnit()));
        List<FieldError> errors = new ArrayList<>(EmployeeRules.validate(e, organisations.today(org)));
        checkUser(org, e.userId(), id, errors);
        ValidationException.throwIfAny(errors);
        entity.apply(e, clock.instant());
        entity = employees.saveAndFlush(entity);
        EmployeeView after = view(entity, org, members);
        audit.updated(AUDIT_TYPE, id, snapshot(before), snapshot(after), null);
        return after;
    }

    // ------------------------------------------------------------------ internals

    /** The linked user must be a member of this organisation, linked to one record only. */
    private void checkUser(OrganizationEntity org, Long userId, Long id, List<FieldError> errors) {
        if (userId == null) {
            return;
        }
        boolean member = memberships.findByUserId(userId).map(m -> m.getOrganisationId() == org.getId()).orElse(false);
        if (!member) {
            errors.add(FieldError.of("userId", "employee.user.unknown"));
        } else if (id == null ? employees.existsByOrganisationIdAndUserId(org.getId(), userId)
                : employees.existsByOrganisationIdAndUserIdAndIdNot(org.getId(), userId, id)) {
            errors.add(FieldError.of("userId", "employee.user.taken"));
        }
    }

    private void requireRead() {
        if (!access.roleCanEdit(ModuleArea.PAYROLL)) {
            throw new AccessDeniedException("Employees are read by the owner and the accountant");
        }
    }

    private EmployeeEntity load(OrganizationEntity org, long id) {
        return employees.findByIdAndOrganisationId(id, org.getId())
                .orElseThrow(() -> new NotFoundException(AUDIT_TYPE, id));
    }

    static Employee toDomain(EmployeeRequest r, Long id, long version, CurrencyUnit currency) {
        return new Employee(id, version, r.lastName(), r.firstName(), r.jobTitle(), r.phone(), r.userId(), r.hireDate(),
                r.endDate(), r.status() == null ? EmployeeStatus.ACTIVE : r.status(),
                Inputs.money(r.monthlySalary(), currency), Boolean.TRUE.equals(r.cnssSubject()), r.cnssNumber(),
                !Boolean.FALSE.equals(r.itsSubject()), r.maritalStatus(), r.dependentChildren(), r.notes());
    }

    /** Members of the organisation: name and role by user id. */
    record Members(Map<Long, String> names, Map<Long, String> roles) {
    }

    private Members members(OrganizationEntity org) {
        List<MembershipEntity> list = memberships.findByOrganisationIdOrderByIdAsc(org.getId());
        Map<Long, String> roles = list.stream().collect(Collectors.toMap(MembershipEntity::getUserId,
                m -> m.getRole().name(), (a, b) -> a));
        Map<Long, String> names = users.findAllById(roles.keySet()).stream()
                .collect(Collectors.toMap(UserAccountEntity::getId, UserAccountEntity::getFullName));
        return new Members(names, roles);
    }

    private static EmployeeView view(EmployeeEntity entity, OrganizationEntity org, Members members) {
        Employee e = entity.toDomain(org.currencyUnit());
        Long self = currentUserId();
        return new EmployeeView(entity.getId(), entity.getVersion(), e.lastName(), e.firstName(), e.displayName(),
                e.jobTitle(), e.phone(), e.userId(), e.userId() == null ? null : members.names().get(e.userId()),
                e.userId() == null ? null : members.roles().get(e.userId()),
                e.userId() != null && e.userId().equals(self), e.hireDate(), e.endDate(), e.status(),
                e.monthlySalary().minor(), e.cnssSubject(), e.cnssNumber(), e.itsSubject(), e.maritalStatus(),
                e.dependentChildren(), e.notes(), org.getCurrency(), entity.getCreatedAt(), entity.getUpdatedAt());
    }

    private static Long currentUserId() {
        try {
            return AuthenticatedUser.current().userId();
        } catch (IllegalStateException e) {
            return null;
        }
    }

    private static Map<String, Object> snapshot(EmployeeView v) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("name", v.displayName());
        m.put("jobTitle", v.jobTitle());
        m.put("userId", v.userId());
        m.put("hireDate", v.hireDate() == null ? null : v.hireDate().toString());
        m.put("endDate", v.endDate() == null ? null : v.endDate().toString());
        m.put("status", v.status().name());
        m.put("monthlySalary", v.monthlySalary());
        m.put("cnss", v.cnssSubject());
        m.put("its", v.itsSubject());
        return m;
    }
}
