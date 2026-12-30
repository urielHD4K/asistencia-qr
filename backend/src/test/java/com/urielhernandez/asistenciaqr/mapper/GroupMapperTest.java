package com.urielhernandez.asistenciaqr.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.urielhernandez.asistenciaqr.domain.Group;
import com.urielhernandez.asistenciaqr.dto.CreateGroupRequest;
import com.urielhernandez.asistenciaqr.dto.GroupResponse;
import com.urielhernandez.asistenciaqr.dto.UpdateGroupRequest;
import com.urielhernandez.asistenciaqr.service.GroupCommand;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class GroupMapperTest {

  private final GroupMapper mapper = new GroupMapperImpl();
  private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

  @Test
  void mapsRequestsToCommands() {
    assertThat(mapper.toCommand(new CreateGroupRequest(" Grupo A ", "Redes", "2026-1")))
        .isEqualTo(new GroupCommand("Grupo A", "Redes", "2026-1"));
    assertThat(mapper.toCommand(new UpdateGroupRequest("Grupo B", "Bases", "2026-2")))
        .isEqualTo(new GroupCommand("Grupo B", "Bases", "2026-2"));
  }

  @Test
  void mapsGroupToResponseWithNullPercentage() {
    Instant at = Instant.parse("2026-01-01T00:00:00Z");
    GroupResponse r = mapper.toResponse(new Group("G1", "t1", "Grupo A", "Redes", "2026-1", at));
    assertThat(r).isEqualTo(new GroupResponse("G1", "Grupo A", "Redes", "2026-1", at, null));
  }

  @Test
  void validatesTrimmedLengthsAndPeriod() {
    assertThat(validator.validate(new CreateGroupRequest("Grupo A", "Redes", "2026-1"))).isEmpty();
    assertThat(validator.validate(new CreateGroupRequest("  ab  ", "Redes", "2026-1"))).hasSize(1);
    assertThat(validator.validate(new UpdateGroupRequest("x".repeat(81), "   ", "2026-4")))
        .hasSizeGreaterThanOrEqualTo(3);
  }
}
