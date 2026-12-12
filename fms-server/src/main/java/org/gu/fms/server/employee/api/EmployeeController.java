package org.gu.fms.server.employee.api;

import org.gu.fms.server.employee.EmployeeService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

/**
 * Employees other than drivers (ADR SaaS-009): read and changed by the payroll roles (owner, accountant). No DELETE:
 * an employee leaves with an end date and the status INACTIVE, his payslips stay.
 */
@RestController
@RequestMapping("/api/employees")
public class EmployeeController {

    private final EmployeeService employees;

    public EmployeeController(EmployeeService employees) {
        this.employees = employees;
    }

    @GetMapping
    public List<EmployeeView> list() {
        return employees.list();
    }

    /** Members a record can be linked to, with the record already linked to each. */
    @GetMapping("/members")
    public List<EmployeeMember> members() {
        return employees.members();
    }

    @GetMapping("/{id}")
    public EmployeeView get(@PathVariable long id) {
        return employees.get(id);
    }

    @PostMapping
    public ResponseEntity<EmployeeView> create(@RequestBody EmployeeRequest request) {
        EmployeeView created = employees.create(request);
        return ResponseEntity
                .created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id()).toUri())
                .body(created);
    }

    @PutMapping("/{id}")
    public EmployeeView update(@PathVariable long id, @RequestBody EmployeeRequest request) {
        return employees.update(id, request);
    }
}
