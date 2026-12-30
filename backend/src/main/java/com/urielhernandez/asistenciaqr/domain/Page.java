package com.urielhernandez.asistenciaqr.domain;

import java.util.List;

/**
 * Página de resultados con cursor opaco.
 *
 * @param items elementos de la página
 * @param nextCursor cursor de la página siguiente, o {@code null} si no hay más
 * @param <T> tipo de elemento
 */
public record Page<T>(List<T> items, String nextCursor) {

  /** Copia defensiva de los elementos. */
  public Page {
    items = List.copyOf(items);
  }
}
