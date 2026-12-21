/*
* Licensed to the Apache Software Foundation (ASF) under one
* or more contributor license agreements.  See the NOTICE file
* distributed with this work for additional information
* regarding copyright ownership.  The ASF licenses this file
* to you under the Apache License, Version 2.0 (the
* "License"); you may not use this file except in compliance
* with the License.  You may obtain a copy of the License at
 
* http://www.apache.org/licenses/LICENSE-2.0

* Unless required by applicable law or agreed to in writing,
* software distributed under the License is distributed on an
* "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
* KIND, either express or implied.  See the License for the
* specific language governing permissions and limitations
* under the License.
*/

package org.apache.directory.scim.spec.schema;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.Date;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;

public class ScimDateTimesTest {

  private static final Instant INSTANT = Instant.parse("2011-05-13T04:42:34Z");

  static Stream<Arguments> formats() {
    return Stream.of(
      arguments(INSTANT, "2011-05-13T04:42:34Z"),
      arguments(INSTANT.plusMillis(5), "2011-05-13T04:42:34.005Z"),
      arguments(INSTANT.plusNanos(123456789), "2011-05-13T04:42:34.123456789Z"),
      arguments(Date.from(INSTANT.plusMillis(5)), "2011-05-13T04:42:34.005Z"),
      // these throw from Date.toInstant(), or are not exactly a Date
      arguments(new java.sql.Date(INSTANT.toEpochMilli()), "2011-05-13T04:42:34Z"),
      arguments(new java.sql.Timestamp(INSTANT.toEpochMilli()), "2011-05-13T04:42:34Z"),
      arguments(OffsetDateTime.parse("2011-05-13T06:42:34+02:00"), "2011-05-13T06:42:34+02:00"),
      arguments(OffsetDateTime.parse("2011-05-13T04:42:34Z"), "2011-05-13T04:42:34Z"),
      arguments(OffsetDateTime.parse("2011-05-13T18:42:34+14:00"), "2011-05-13T18:42:34+14:00"),
      // xsd:dateTime can't hold these offsets
      arguments(OffsetDateTime.parse("1850-01-01T00:00:00-04:56:02"), "1850-01-01T04:56:02Z"),
      arguments(OffsetDateTime.parse("2011-05-13T22:42:34+18:00"), "2011-05-13T04:42:34Z"),
      // seconds are required
      arguments(LocalDateTime.parse("2011-05-13T04:42"), "2011-05-13T04:42:00"),
      arguments(LocalDateTime.parse("2011-05-13T04:42:34.5"), "2011-05-13T04:42:34.5"),
      arguments(LocalDate.parse("1985-04-12"), "1985-04-12T00:00:00")
    );
  }

  @ParameterizedTest
  @MethodSource("formats")
  public void formatsByType(Object value, String expected) {
    assertThat(ScimDateTimes.formatAny(value)).contains(expected);
  }

  static Stream<Object> outOfRange() {
    return Stream.of(Instant.MAX, Instant.MIN, Instant.parse("+10000-01-01T00:00:00Z"), OffsetDateTime.MAX, OffsetDateTime.MIN,
      LocalDateTime.MAX, LocalDateTime.MIN, LocalDate.MAX, LocalDate.MIN, new Date(Long.MAX_VALUE));
  }

  @ParameterizedTest
  @MethodSource("outOfRange")
  public void yearsWithoutFourDigitsAreRejected(Object value) {
    assertThatThrownBy(() -> ScimDateTimes.formatAny(value))
      .isInstanceOf(DateTimeException.class).hasMessageContaining("the year must be from 0000 to 9999");
  }

  @Test
  public void formatAnyIgnoresOtherTypes() {
    assertThat(ScimDateTimes.formatAny(null)).isEmpty();
    assertThat(ScimDateTimes.formatAny("2011-05-13T04:42:34Z")).isEmpty();
    assertThat(ScimDateTimes.formatAny(LocalTime.NOON)).isEmpty();
  }

  @ParameterizedTest
  // RFC 7643 section 2.3.5, dates are not case-sensitive
  @ValueSource(strings = {"2011-05-13T04:42:34Z", "2011-05-13t04:42:34z", "2011-05-13T06:42:34+02:00", "2011-05-13T04:42:34.000Z"})
  public void parsesInstant(String value) {
    assertThat(ScimDateTimes.parseInstant(value)).isEqualTo(INSTANT);
  }

  @Test
  public void parseKeepsTheOffset() {
    OffsetDateTime parsed = ScimDateTimes.parseOffsetDateTime("2011-05-13T06:42:34+02:00");
    // isEqualTo() on an OffsetDateTime ignores the offset
    assertThat(parsed.equals(OffsetDateTime.parse("2011-05-13T06:42:34+02:00"))).isTrue();
  }

  @Test
  public void parsesLocalTypes() {
    assertThat(ScimDateTimes.parseLocalDateTime("2011-05-13T04:42:34")).isEqualTo(LocalDateTime.parse("2011-05-13T04:42:34"));
    assertThat(ScimDateTimes.parseLocalDate("1985-04-12T00:00:00")).isEqualTo(LocalDate.parse("1985-04-12"));
    assertThat(ScimDateTimes.parseLocalDate("1985-04-12T00:00:00.000")).isEqualTo(LocalDate.parse("1985-04-12"));
  }

  @Test
  public void missingOffsetIsRejected() {
    assertThatThrownBy(() -> ScimDateTimes.parseInstant("2011-05-13T04:42:34"))
      .isInstanceOf(DateTimeException.class).hasMessageContaining("must have a time zone offset");
    assertThatThrownBy(() -> ScimDateTimes.parseOffsetDateTime("2011-05-13T04:42:34"))
      .isInstanceOf(DateTimeException.class).hasMessageContaining("must have a time zone offset");
  }

  @Test
  public void unexpectedOffsetIsRejected() {
    assertThatThrownBy(() -> ScimDateTimes.parseLocalDateTime("2011-05-13T04:42:34Z"))
      .isInstanceOf(DateTimeException.class).hasMessageContaining("must not have a time zone offset");
    assertThatThrownBy(() -> ScimDateTimes.parseLocalDate("1985-04-12T00:00:00+02:00"))
      .isInstanceOf(DateTimeException.class).hasMessageContaining("must not have a time zone offset");
  }

  @Test
  public void localDateMustBeMidnight() {
    assertThatThrownBy(() -> ScimDateTimes.parseLocalDate("1985-04-12T00:00:01"))
      .isInstanceOf(DateTimeException.class).hasMessageContaining("must be midnight");
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "tomorrow", "1985-04-12", "04:42:34", "2011-02-30T00:00:00Z", "2011-05-13 04:42:34Z",
    "2011-05-13T06:42:34+02:00[Europe/Paris]", "2011-5-13T04:42:34",
    // seconds are required, and a fraction must have a digit
    "2011-05-13T04:42Z", "2011-05-13T04:42:34.Z",
    // xsd:dateTime offsets are +HH:MM or Z
    "2011-05-13T04:42:34+0200", "2011-05-13T04:42:34+02", "2011-05-13T04:42:34+02:00:30",
    // years that can't be written
    "+10000-01-01T00:00:00Z", "10000-01-01T00:00:00Z", "-0001-01-01T00:00:00Z"})
  public void invalidDateTimesAreRejected(String value) {
    assertThatThrownBy(() -> ScimDateTimes.parse(value)).isInstanceOf(DateTimeException.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"2011-05-13T04:42:34+15:00", "2011-05-13T04:42:34-14:01"})
  public void offsetsOver14HoursAreRejected(String value) {
    assertThatThrownBy(() -> ScimDateTimes.parse(value))
      .isInstanceOf(DateTimeException.class).hasMessageContaining("offset over 14 hours");
  }

  @ParameterizedTest
  @ValueSource(strings = {"0000-01-01T00:00:00+14:00", "9999-12-31T23:59:59-00:01"})
  public void instantsOutsideTheYearRangeInUtcAreRejected(String value) {
    // valid, but the instant is in year -1 or 10000, which can't be written
    assertThat(ScimDateTimes.parse(value)).isNotNull();
    assertThatThrownBy(() -> ScimDateTimes.parseInstant(value))
      .isInstanceOf(DateTimeException.class).hasMessageContaining("from the year 0000 to 9999 in UTC");
  }

  @ParameterizedTest
  @ValueSource(strings = {"0000-01-01T00:00:00Z", "9999-12-31T23:59:59.999999999Z", "2011-05-13T04:42:34+14:00", "2011-05-13T04:42:34-14:00"})
  public void boundaryValuesRoundTrip(String value) {
    assertThat(ScimDateTimes.format(ScimDateTimes.parseOffsetDateTime(value))).isEqualTo(value);
  }
}
