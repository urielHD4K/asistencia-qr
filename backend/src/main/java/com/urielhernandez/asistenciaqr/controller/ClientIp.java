package com.urielhernandez.asistenciaqr.controller;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Inyecta la IP del cliente en un parámetro {@code String}. La resuelve {@code
 * config.ClientIpResolver}: {@code requestContext.http.sourceIp} de API Gateway, o {@code
 * getRemoteAddr()} fuera de Lambda. Nunca usa {@code X-Forwarded-For}.
 */
@Documented
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface ClientIp {}
