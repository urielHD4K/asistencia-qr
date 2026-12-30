package com.urielhernandez.asistenciaqr.exception;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.urielhernandez.asistenciaqr.config.ClockConfig;
import com.urielhernandez.asistenciaqr.config.SecurityConfig;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Web layer tests for {@link GlobalExceptionHandler} and the teacher authentication filter. */
class GlobalExceptionHandlerWebMvcTest {

  @Nested
  @WebMvcTest(controllers = ErrorTestController.class)
  @Import({ErrorTestController.class, SecurityConfig.class, ClockConfig.class})
  class DefaultProfile {

    @Autowired MockMvc mvc;

    @ParameterizedTest
    @CsvSource({
      "not-found,404,NOT_FOUND",
      "conflict,409,CONFLICT",
      "device,409,DEVICE_ALREADY_USED",
      "expired,410,QR_EXPIRED",
      "csv,400,INVALID_CSV",
      "rate,429,RATE_LIMITED"
    })
    void mapsDomainExceptions(String kind, int httpStatus, String code) throws Exception {
      mvc.perform(get("/api/v1/public/test/throw/" + kind))
          .andExpect(status().is(httpStatus))
          .andExpect(jsonPath("$.status").value(httpStatus))
          .andExpect(jsonPath("$.code").value(code))
          .andExpect(jsonPath("$.message").isNotEmpty())
          .andExpect(jsonPath("$.path").value("/api/v1/public/test/throw/" + kind))
          .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void unexpectedErrorHasNoTraceOrDetail() throws Exception {
      mvc.perform(get("/api/v1/public/test/throw/boom"))
          .andExpect(status().isInternalServerError())
          .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
          .andExpect(jsonPath("$.trace").doesNotExist())
          .andExpect(jsonPath("$.exception").doesNotExist())
          .andExpect(content().string(not(containsString(ErrorTestController.SECRET))))
          .andExpect(content().string(not(containsString("IllegalStateException"))))
          .andExpect(content().string(not(containsString("at com."))));
    }

    @Test
    void invalidBodyReturnsFieldErrors() throws Exception {
      mvc.perform(
              post("/api/v1/public/test/validate")
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"name\":\" \",\"code\":\"toolong\"}"))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
          .andExpect(jsonPath("$.fieldErrors[*].field").value(containsInAnyOrder("name", "code")))
          .andExpect(jsonPath("$.fieldErrors[0].message").isNotEmpty());
    }

    @Test
    void malformedJsonIsValidationError() throws Exception {
      mvc.perform(
              post("/api/v1/public/test/validate")
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{not json"))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void protectedRouteWithoutUserIsUnauthorized() throws Exception {
      mvc.perform(get("/api/v1/test/me"))
          .andExpect(status().isUnauthorized())
          .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
          .andExpect(jsonPath("$.path").value("/api/v1/test/me"));
    }

    @Test
    void debugHeaderIgnoredOutsideLocalProfile() throws Exception {
      mvc.perform(get("/api/v1/test/me").header("X-Debug-User", "teacher-1"))
          .andExpect(status().isUnauthorized())
          .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }
  }

  @Nested
  @WebMvcTest(controllers = ErrorTestController.class)
  @Import({ErrorTestController.class, SecurityConfig.class, ClockConfig.class})
  @ActiveProfiles("local")
  class LocalProfile {

    @Autowired MockMvc mvc;

    @Test
    void debugHeaderAuthenticatesInLocalProfile() throws Exception {
      mvc.perform(get("/api/v1/test/me").header("X-Debug-User", "teacher-1"))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.teacherId").value("teacher-1"));
    }

    @Test
    void localProfileStillRequiresUser() throws Exception {
      mvc.perform(get("/api/v1/test/me")).andExpect(status().isUnauthorized());
    }
  }
}
