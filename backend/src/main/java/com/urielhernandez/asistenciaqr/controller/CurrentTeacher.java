package com.urielhernandez.asistenciaqr.controller;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Injects the authenticated teacher id ({@code sub}) into a {@code String} controller parameter.
 * The value comes from the {@code TeacherAuthenticationFilter.TEACHER_ID_ATTRIBUTE} request
 * attribute set by the authentication filter; it is resolved by {@code\n *
 * config.CurrentTeacherArgumentResolver}.
 *
 * <pre>{@code
 * @GetMapping
 * List<GroupResponse> list(@CurrentTeacher String teacherId) { ... }
 * }</pre>
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface CurrentTeacher {}
