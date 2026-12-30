package com.urielhernandez.asistenciaqr.util;

import com.urielhernandez.asistenciaqr.exception.InvalidCsvException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PushbackInputStream;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

/** Parser del CSV de alumnos con encabezado {@code matricula,nombre,correo}. */
public final class CsvStudentParser {

  /** Número máximo de filas de datos admitidas. */
  public static final int MAX_ROWS = 500;

  private static final List<String> HEADER = List.of("matricula", "nombre", "correo");
  private static final CSVFormat FORMAT = CSVFormat.RFC4180.builder().build();

  /**
   * Parsea y clasifica las filas del CSV.
   *
   * @param csv contenido UTF-8, con o sin BOM
   * @param alreadyEnrolled matrículas ya inscritas en el grupo
   * @return filas aceptadas y rechazadas
   * @throws InvalidCsvException si el encabezado difiere o hay más de {@link #MAX_ROWS} filas
   */
  public CsvParseResult parse(InputStream csv, Set<String> alreadyEnrolled) {
    Set<String> enrolled = new HashSet<>();
    for (String m : alreadyEnrolled) {
      enrolled.add(m.toUpperCase(Locale.ROOT));
    }
    try (Reader reader = new InputStreamReader(skipBom(csv), StandardCharsets.UTF_8);
        CSVParser parser = CSVParser.parse(reader, FORMAT)) {
      Iterator<CSVRecord> it = parser.iterator();
      if (!it.hasNext() || !isHeader(it.next())) {
        throw new InvalidCsvException("El encabezado debe ser matricula,nombre,correo");
      }
      long lastLine = parser.getCurrentLineNumber();
      List<CsvStudentRow> accepted = new ArrayList<>();
      List<CsvRejectedRow> rejected = new ArrayList<>();
      Set<String> seen = new HashSet<>();
      int count = 0;
      while (it.hasNext()) {
        CSVRecord rec = it.next();
        int line = (int) lastLine + 1;
        lastLine = parser.getCurrentLineNumber();
        if (++count > MAX_ROWS) {
          throw new InvalidCsvException("El archivo excede " + MAX_ROWS + " filas");
        }
        classify(rec, line, enrolled, seen, accepted, rejected);
      }
      return new CsvParseResult(List.copyOf(accepted), List.copyOf(rejected));
    } catch (IOException | UncheckedIOException e) {
      throw new InvalidCsvException("No se pudo leer el archivo CSV");
    }
  }

  private static void classify(
      CSVRecord rec,
      int line,
      Set<String> enrolled,
      Set<String> seen,
      List<CsvStudentRow> accepted,
      List<CsvRejectedRow> rejected) {
    if (rec.size() != HEADER.size()) {
      rejected.add(new CsvRejectedRow(line, "La fila debe tener 3 columnas"));
      return;
    }
    String matricula = rec.get(0).trim();
    String name = rec.get(1).trim();
    String email = rec.get(2).trim();
    String reason = null;
    if (!InputValidators.isValidMatricula(matricula)) {
      reason = "Matrícula inválida";
    } else if (!InputValidators.isValidStudentName(name)) {
      reason = "Nombre inválido";
    } else if (!InputValidators.isValidEmail(email)) {
      reason = "Correo inválido";
    }
    if (reason != null) {
      rejected.add(new CsvRejectedRow(line, reason));
      return;
    }
    String normalized = InputValidators.normalizeMatricula(matricula);
    if (enrolled.contains(normalized)) {
      rejected.add(new CsvRejectedRow(line, "El alumno ya está inscrito en el grupo"));
    } else if (!seen.add(normalized)) {
      rejected.add(new CsvRejectedRow(line, "Matrícula repetida en el archivo"));
    } else {
      accepted.add(new CsvStudentRow(line, normalized, name, email));
    }
  }

  private static boolean isHeader(CSVRecord rec) {
    if (rec.size() != HEADER.size()) {
      return false;
    }
    for (int i = 0; i < HEADER.size(); i++) {
      if (!HEADER.get(i).equals(rec.get(i).trim())) {
        return false;
      }
    }
    return true;
  }

  private static InputStream skipBom(InputStream in) throws IOException {
    PushbackInputStream pb = new PushbackInputStream(in, 3);
    byte[] bom = new byte[3];
    int n = pb.readNBytes(bom, 0, 3);
    boolean isBom =
        n == 3 && (bom[0] & 0xFF) == 0xEF && (bom[1] & 0xFF) == 0xBB && (bom[2] & 0xFF) == 0xBF;
    if (!isBom && n > 0) {
      pb.unread(bom, 0, n);
    }
    return pb;
  }

  /**
   * Fila aceptada.
   *
   * @param line número de línea real en el archivo
   * @param matricula matrícula normalizada a mayúsculas
   * @param name nombre tras trim
   * @param email correo tras trim
   */
  public record CsvStudentRow(int line, String matricula, String name, String email) {}

  /**
   * Fila rechazada.
   *
   * @param line número de línea real en el archivo
   * @param reason motivo en español
   */
  public record CsvRejectedRow(int line, String reason) {}

  /**
   * Resultado del parseo.
   *
   * @param accepted filas aceptadas en orden
   * @param rejected filas rechazadas en orden
   */
  public record CsvParseResult(List<CsvStudentRow> accepted, List<CsvRejectedRow> rejected) {}
}
