package com.urielhernandez.asistenciaqr.service;

import com.urielhernandez.asistenciaqr.domain.AttendanceSummary;
import com.urielhernandez.asistenciaqr.domain.DateRange;
import com.urielhernandez.asistenciaqr.domain.Group;
import com.urielhernandez.asistenciaqr.domain.ReportData;
import com.urielhernandez.asistenciaqr.exception.ResourceNotFoundException;
import com.urielhernandez.asistenciaqr.repository.AttendanceRepository;
import com.urielhernandez.asistenciaqr.repository.ClassSessionRepository;
import com.urielhernandez.asistenciaqr.repository.EnrollmentRepository;
import com.urielhernandez.asistenciaqr.repository.GroupRepository;
import com.urielhernandez.asistenciaqr.util.AttendanceCalculator;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Service;

/** Implementación de {@link DashboardService} sobre los repositorios de DynamoDB. */
@Service
public class DashboardServiceImpl implements DashboardService {

  /** Límite inferior usado cuando el rango no tiene {@code from}. */
  static final Instant MIN = Instant.EPOCH;

  /** Límite superior usado cuando el rango no tiene {@code to}. */
  static final Instant MAX = Instant.parse("9999-12-31T23:59:59Z");

  private static final String GROUP_NOT_FOUND = "El grupo no existe";

  private final GroupRepository groups;
  private final EnrollmentRepository enrollments;
  private final ClassSessionRepository sessions;
  private final AttendanceRepository attendance;
  private final Clock clock;

  /**
   * Crea el servicio.
   *
   * @param groups repositorio de grupos
   * @param enrollments repositorio de inscripciones
   * @param sessions repositorio de sesiones
   * @param attendance repositorio de asistencia
   * @param clock reloj para la fecha de generación
   */
  public DashboardServiceImpl(
      GroupRepository groups,
      EnrollmentRepository enrollments,
      ClassSessionRepository sessions,
      AttendanceRepository attendance,
      Clock clock) {
    this.groups = groups;
    this.enrollments = enrollments;
    this.sessions = sessions;
    this.attendance = attendance;
    this.clock = clock;
  }

  @Override
  public AttendanceSummary summary(String teacherId, String groupId, DateRange range) {
    requireGroup(teacherId, groupId);
    return compute(groupId, range);
  }

  @Override
  public ReportData loadReportData(String teacherId, String groupId, DateRange range) {
    Group group = requireGroup(teacherId, groupId);
    DateRange effective = range == null ? DateRange.unbounded() : range;
    return new ReportData(
        group.name(),
        group.subject(),
        group.period(),
        effective,
        clock.instant(),
        compute(groupId, effective));
  }

  @Override
  public Map<String, Double> groupPercentages(String teacherId) {
    Map<String, Double> result = new HashMap<>();
    for (Group g : groups.findByTeacher(teacherId)) {
      result.put(g.id(), compute(g.id(), DateRange.unbounded()).groupPercentage());
    }
    return result;
  }

  private AttendanceSummary compute(String groupId, DateRange range) {
    DateRange effective = range == null ? DateRange.unbounded() : range;
    Instant from = effective.from() == null ? MIN : effective.from();
    Instant to = effective.to() == null ? MAX : effective.to();
    return AttendanceCalculator.summarize(
        enrollments.findByGroup(groupId),
        sessions.findClosedInRange(groupId, from, to),
        attendance.findByGroupInRange(groupId, from, to),
        effective);
  }

  private Group requireGroup(String teacherId, String groupId) {
    return groups
        .findById(teacherId, groupId)
        .orElseThrow(() -> new ResourceNotFoundException(GROUP_NOT_FOUND));
  }
}
