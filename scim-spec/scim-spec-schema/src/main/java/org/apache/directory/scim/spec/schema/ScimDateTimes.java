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

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.chrono.IsoChronology;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoField;
import java.time.temporal.TemporalAccessor;
import java.util.Date;
import java.util.Optional;

/**
 * Converts Java dates to and from the SCIM {@code dateTime} type.
 * <p>
 * RFC 7643 section 2.3.5 requires an {@code xsd:dateTime} with both a date and a time. The offset is optional, so the
 * Java type decides if there is one:
 *
 * <pre>
 *   Instant, Date   2011-05-13T04:42:34Z        always UTC
 *   OffsetDateTime  2011-05-13T06:42:34+02:00   keeps its offset
 *   LocalDateTime   2011-05-13T04:42:34         no offset
 *   LocalDate       1985-04-12T00:00:00         no offset, always midnight
 * </pre>
 *
 * Reading is as strict as writing. An offset is never guessed or dropped, because both can change the date. The year
 * must have four digits, so values like {@link Instant#MAX} can't be written or read. Letters are not case-sensitive.
 */
public final class ScimDateTimes {

  // XML Schema limits offsets to 14 hours, and to whole minutes
  private static final int MAX_OFFSET_SECONDS = 14 * 60 * 60;

  // the xsd:dateTime format, not ISO_DATE_TIME, that also allows e.g. no seconds, a signed year, or a zone ID
  private static final DateTimeFormatter DATE_TIME = new DateTimeFormatterBuilder()
    .parseCaseInsensitive()
    .appendValue(ChronoField.YEAR, 4)
    .appendLiteral('-')
    .appendValue(ChronoField.MONTH_OF_YEAR, 2)
    .appendLiteral('-')
    .appendValue(ChronoField.DAY_OF_MONTH, 2)
    .appendLiteral('T')
    .appendValue(ChronoField.HOUR_OF_DAY, 2)
    .appendLiteral(':')
    .appendValue(ChronoField.MINUTE_OF_HOUR, 2)
    .appendLiteral(':')
    .appendValue(ChronoField.SECOND_OF_MINUTE, 2)
    .optionalStart()
    .appendFraction(ChronoField.NANO_OF_SECOND, 1, 9, true)
    .optionalEnd()
    .optionalStart()
    .appendOffset("+HH:MM", "Z")
    .toFormatter()
    .withChronology(IsoChronology.INSTANCE)
    .withResolverStyle(ResolverStyle.STRICT);

  private static final Instant MIN_INSTANT = Instant.parse("0000-01-01T00:00:00Z");
  private static final Instant MAX_INSTANT = Instant.parse("9999-12-31T23:59:59.999999999Z");

  private ScimDateTimes() {}

  public static String format(Instant value) {
    checkYear(!value.isBefore(MIN_INSTANT) && !value.isAfter(MAX_INSTANT), value);
    return DateTimeFormatter.ISO_INSTANT.format(value);
  }

  public static String format(Date value) {
    // not toInstant(), java.sql.Date doesn't support it
    return format(Instant.ofEpochMilli(value.getTime()));
  }

  /**
   * Keeps the offset, unless {@code xsd:dateTime} can't hold it, e.g. {@code -04:56:02}. Those are written in UTC.
   */
  public static String format(OffsetDateTime value) {
    int offsetSeconds = value.getOffset().getTotalSeconds();
    if (offsetSeconds % 60 != 0 || Math.abs(offsetSeconds) > MAX_OFFSET_SECONDS) {
      return format(value.toInstant());
    }
    checkYear(hasFourDigits(value.getYear()), value);
    return DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(value);
  }

  public static String format(LocalDateTime value) {
    checkYear(hasFourDigits(value.getYear()), value);
    return DateTimeFormatter.ISO_LOCAL_DATE_TIME.format(value);
  }

  public static String format(LocalDate value) {
    return format(value.atStartOfDay());
  }

  /**
   * Formats any of the supported types.
   *
   * @return the formatted date, or empty if the value is null or not a supported type
   */
  public static Optional<String> formatAny(Object value) {
    if (value instanceof Instant instant) {
      return Optional.of(format(instant));
    } else if (value instanceof Date date) {
      return Optional.of(format(date));
    } else if (value instanceof OffsetDateTime offsetDateTime) {
      return Optional.of(format(offsetDateTime));
    } else if (value instanceof LocalDateTime localDateTime) {
      return Optional.of(format(localDateTime));
    } else if (value instanceof LocalDate localDate) {
      return Optional.of(format(localDate));
    }
    return Optional.empty();
  }

  /**
   * Parses a {@code dateTime}, with or without an offset.
   *
   * @return an {@link OffsetDateTime} if the value has an offset, otherwise a {@link LocalDateTime}
   * @throws DateTimeException if the value is not a valid {@code dateTime}
   */
  public static TemporalAccessor parse(String value) {
    TemporalAccessor dateTime = DATE_TIME.parseBest(value, OffsetDateTime::from, LocalDateTime::from);
    if (dateTime instanceof OffsetDateTime offsetDateTime
        && Math.abs(offsetDateTime.getOffset().getTotalSeconds()) > MAX_OFFSET_SECONDS) {
      throw new DateTimeException("Date '" + value + "' has an offset over 14 hours");
    }
    return dateTime;
  }

  /**
   * @throws DateTimeException if the value is not a valid {@code dateTime}, has no offset, or is outside the years 0000
   *         to 9999 in UTC
   */
  public static Instant parseInstant(String value) {
    Instant instant = parseOffsetDateTime(value).toInstant();
    if (instant.isBefore(MIN_INSTANT) || instant.isAfter(MAX_INSTANT)) {
      throw new DateTimeException("Date '" + value + "' must be from the year 0000 to 9999 in UTC");
    }
    return instant;
  }

  /**
   * @throws DateTimeException if the value is not a valid {@code dateTime}, or has no offset
   */
  public static OffsetDateTime parseOffsetDateTime(String value) {
    if (parse(value) instanceof OffsetDateTime offsetDateTime) {
      return offsetDateTime;
    }
    throw new DateTimeException("Date '" + value + "' must have a time zone offset, e.g. 2011-05-13T04:42:34Z or 2011-05-13T04:42:34-05:00");
  }

  /**
   * @throws DateTimeException if the value is not a valid {@code dateTime}, or has an offset
   */
  public static LocalDateTime parseLocalDateTime(String value) {
    if (parse(value) instanceof LocalDateTime localDateTime) {
      return localDateTime;
    }
    throw new DateTimeException("Date '" + value + "' must not have a time zone offset, e.g. 2011-05-13T04:42:34");
  }

  /**
   * @throws DateTimeException if the value is not a valid {@code dateTime}, has an offset, or is not midnight
   */
  public static LocalDate parseLocalDate(String value) {
    LocalDateTime localDateTime = parseLocalDateTime(value);
    if (!localDateTime.toLocalTime().equals(LocalTime.MIDNIGHT)) {
      throw new DateTimeException("Date '" + value + "' must be midnight, e.g. 1985-04-12T00:00:00");
    }
    return localDateTime.toLocalDate();
  }

  private static boolean hasFourDigits(int year) {
    return year >= 0 && year <= 9999;
  }

  // Java writes other years with a sign, e.g. +10000, which xsd:dateTime doesn't allow
  private static void checkYear(boolean valid, Object value) {
    if (!valid) {
      throw new DateTimeException("Date '" + value + "' can't be written, the year must be from 0000 to 9999");
    }
  }
}
