package com.urielhernandez.asistenciaqr.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.urielhernandez.asistenciaqr.exception.InvalidCsvException;
import com.urielhernandez.asistenciaqr.util.CsvStudentParser.CsvParseResult;
import com.urielhernandez.asistenciaqr.util.CsvStudentParser.CsvRejectedRow;
import com.urielhernandez.asistenciaqr.util.CsvStudentParser.CsvStudentRow;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.junit.jupiter.api.Test;

class CsvStudentParserPropertyTest {

  private final CsvStudentParser parser = new CsvStudentParser();

  @Property(tries = 100)
  @Label("Feature: asistencia-qr, Property 6: Round trip del CSV")
  void roundTrip(@ForAll("uniqueValidRows") List<List<String>> rows) {
    CsvParseResult result = parser.parse(toCsv(rows, true), Set.of());

    assertThat(result.rejected()).isEmpty();
    assertThat(result.accepted())
        .extracting(r -> List.of(r.matricula(), r.name(), r.email()))
        .containsExactlyElementsOf(
            rows.stream()
                .map(r -> List.of(r.get(0).toUpperCase(Locale.ROOT), r.get(1), r.get(2)))
                .toList());
  }

  @Property(tries = 100)
  @Label("Feature: asistencia-qr, Property 7: Clasificación de filas del CSV")
  void classification(
      @ForAll("mixedRows") List<List<String>> rows, @ForAll("matriculas") Set<String> enrolledRaw) {
    Set<String> enrolled = new HashSet<>();
    enrolledRaw.forEach(m -> enrolled.add(m.toUpperCase(Locale.ROOT)));
    CsvParseResult result = parser.parse(toCsv(rows, false), enrolled);

    assertThat(result.accepted().size() + result.rejected().size()).isEqualTo(rows.size());
    List<Integer> expectedLines = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (int i = 0; i < rows.size(); i++) {
      List<String> r = rows.get(i);
      boolean valid =
          InputValidators.isValidMatricula(r.get(0))
              && InputValidators.isValidStudentName(r.get(1))
              && InputValidators.isValidEmail(r.get(2));
      if (valid) {
        String m = r.get(0).toUpperCase(Locale.ROOT);
        if (!enrolled.contains(m) && seen.add(m)) {
          expectedLines.add(i + 2);
        }
      }
    }
    assertThat(result.accepted())
        .extracting(CsvStudentRow::line)
        .containsExactlyElementsOf(expectedLines);
    Set<Integer> rejectedLines = new HashSet<>();
    for (int i = 0; i < rows.size(); i++) {
      if (!expectedLines.contains(i + 2)) {
        rejectedLines.add(i + 2);
      }
    }
    assertThat(result.rejected())
        .extracting(CsvRejectedRow::line)
        .containsExactlyInAnyOrderElementsOf(rejectedLines);
    assertThat(result.rejected()).allSatisfy(r -> assertThat(r.reason()).isNotBlank());
  }

  @Property(tries = 100)
  @Label("Feature: asistencia-qr, Property 8: Rechazo completo del CSV")
  void rejectsWholeFile(
      @ForAll("badHeaders") String header, @ForAll @IntRange(min = 0, max = 5) int rows) {
    StringBuilder sb = new StringBuilder(header).append("\r\n");
    for (int i = 0; i < rows; i++) {
      sb.append("A").append(1000 + i).append(",Ana Pérez,a").append(i).append("@x.mx\r\n");
    }
    assertThatThrownBy(() -> parser.parse(stream(sb.toString()), Set.of()))
        .isInstanceOf(InvalidCsvException.class);
  }

  @Property(tries = 100)
  @Label("Feature: asistencia-qr, Property 8: Rechazo completo del CSV (más de 500 filas)")
  void rejectsTooManyRows(@ForAll @IntRange(min = 501, max = 700) int rows) {
    StringBuilder sb = new StringBuilder("matricula,nombre,correo\n");
    for (int i = 0; i < rows; i++) {
      sb.append("ab,x,y\n");
    }
    assertThatThrownBy(() -> parser.parse(stream(sb.toString()), Set.of()))
        .isInstanceOf(InvalidCsvException.class);
  }

  @Test
  void exactly500RowsAccepted() {
    StringBuilder sb = new StringBuilder("matricula,nombre,correo\n");
    for (int i = 0; i < 500; i++) {
      sb.append("A").append(10000 + i).append(",Ana,a@x.mx\n");
    }
    assertThat(parser.parse(stream(sb.toString()), Set.of()).accepted()).hasSize(500);
  }

  @Test
  void reportsRealLineWithMultilineField() {
    String csv = "matricula,nombre,correo\nA1234,\"Ana\nPérez\",a@x.mx\nab,Luis,l@x.mx\n";
    CsvParseResult result = parser.parse(stream(csv), Set.of());
    assertThat(result.accepted()).extracting(CsvStudentRow::line).containsExactly(2);
    assertThat(result.rejected()).extracting(CsvRejectedRow::line).containsExactly(4);
  }

  @Provide
  Arbitrary<List<List<String>>> uniqueValidRows() {
    return validRow().list().ofMaxSize(30).uniqueElements(r -> r.get(0).toUpperCase(Locale.ROOT));
  }

  @Provide
  Arbitrary<List<List<String>>> mixedRows() {
    Arbitrary<List<String>> invalid =
        Combinators.combine(
                Arbitraries.of("ab", "A-12", "", "A1234"),
                Arbitraries.of("x", "Ana López", " "),
                Arbitraries.of("bad", "a@x.mx", ""))
            .as(List::of);
    Arbitrary<List<String>> row =
        Arbitraries.frequencyOf(
            net.jqwik.api.Tuple.of(3, validRow()), net.jqwik.api.Tuple.of(1, invalid));
    return row.list().ofMaxSize(40);
  }

  @Provide
  Arbitrary<Set<String>> matriculas() {
    return Arbitraries.of("A1234", "a1234", "B5678", "C0001", "D0002").set().ofMaxSize(3);
  }

  @Provide
  Arbitrary<String> badHeaders() {
    return Arbitraries.of(
        "matricula,nombre",
        "nombre,matricula,correo",
        "matricula,nombre,correo,extra",
        "Matricula,Nombre,Correo",
        "id,name,email",
        "");
  }

  private Arbitrary<List<String>> validRow() {
    Arbitrary<String> matricula =
        Arbitraries.oneOf(
            Arbitraries.strings()
                .withCharRange('a', 'd')
                .withCharRange('0', '3')
                .ofMinLength(4)
                .ofMaxLength(6),
            Arbitraries.of("A1234", "a1234", "B5678"));
    Arbitrary<String> name =
        Arbitraries.strings()
            .withChars("abcñÑáéíóúü ,\"'Z")
            .ofMinLength(2)
            .ofMaxLength(40)
            .filter(s -> s.equals(s.trim()) && s.length() >= 2);
    Arbitrary<String> email =
        Arbitraries.strings()
            .withCharRange('a', 'z')
            .ofMinLength(1)
            .ofMaxLength(10)
            .map(s -> s + "@escuela.mx");
    return Combinators.combine(matricula, name, email).as(List::of);
  }

  private static ByteArrayInputStream toCsv(List<List<String>> rows, boolean bom) {
    StringWriter out = new StringWriter();
    try (CSVPrinter printer = new CSVPrinter(out, CSVFormat.RFC4180)) {
      printer.printRecord("matricula", "nombre", "correo");
      for (List<String> r : rows) {
        printer.printRecord(r);
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return stream((bom ? "\uFEFF" : "") + out);
  }

  private static ByteArrayInputStream stream(String s) {
    return new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8));
  }
}
