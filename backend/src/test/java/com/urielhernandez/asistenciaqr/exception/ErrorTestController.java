package com.urielhernandez.asistenciaqr.exception;

import com.urielhernandez.asistenciaqr.config.TeacherAuthenticationFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Test-only controller that raises each exception handled by {@link GlobalExceptionHandler}. */
@RestController
class ErrorTestController {

  static final String SECRET = "db-password-leaked-in-stacktrace";

  record SampleRequest(@NotBlank String name, @Size(min = 3, max = 5) String code) {}

  @GetMapping("/api/v1/public/test/throw/{kind}")
  void raise(@PathVariable String kind) {
    throw switch (kind) {
      case "not-found" -> new ResourceNotFoundException();
      case "conflict" -> new ConflictException();
      case "device" -> new DeviceAlreadyUsedException();
      case "expired" -> new QrTokenExpiredException();
      case "csv" -> new InvalidCsvException();
      case "rate" -> new RateLimitExceededException();
      default -> new IllegalStateException(SECRET);
    };
  }

  @PostMapping("/api/v1/public/test/validate")
  void validate(@Valid @RequestBody SampleRequest body) {
    // validation only
  }

  @GetMapping("/api/v1/test/me")
  Map<String, Object> me(HttpServletRequest request) {
    return Map.of(
        "teacherId", request.getAttribute(TeacherAuthenticationFilter.TEACHER_ID_ATTRIBUTE));
  }
}
