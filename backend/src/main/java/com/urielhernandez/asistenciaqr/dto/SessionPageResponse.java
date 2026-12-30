package com.urielhernandez.asistenciaqr.dto;

import java.util.List;

/**
 * Página del historial de sesiones.
 *
 * @param items sesiones de la página, de la más reciente a la más antigua
 * @param nextCursor cursor de la página siguiente, o {@code null} si no hay más
 */
public record SessionPageResponse(List<ClassSessionResponse> items, String nextCursor) {
  /** Copia defensiva de los elementos. */
  public SessionPageResponse {
    items = List.copyOf(items);
  }
}
