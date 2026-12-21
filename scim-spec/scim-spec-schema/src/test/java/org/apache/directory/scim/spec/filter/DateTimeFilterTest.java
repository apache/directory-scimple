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

package org.apache.directory.scim.spec.filter;

import org.apache.directory.scim.spec.annotation.ScimAttribute;
import org.apache.directory.scim.spec.annotation.ScimExtensionType;
import org.apache.directory.scim.spec.resources.ScimExtension;
import org.apache.directory.scim.spec.schema.Schema;
import org.apache.directory.scim.spec.schema.Schemas;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.Date;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/**
 * Checks how dates are written in filters, and how they are matched in memory.
 */
public class DateTimeFilterTest {

  private static final Schema SCHEMA = Schemas.schemaForExtension(DatesExtension.class);

  private static final DatesExtension DATES = new DatesExtension(
    Instant.parse("2011-05-13T04:42:34Z"),
    Date.from(Instant.parse("2011-05-13T04:42:34Z")),
    OffsetDateTime.parse("2011-05-13T06:42:34+02:00"),
    LocalDateTime.parse("2011-05-13T04:42:34"),
    LocalDate.parse("1985-04-12"),
    LocalTime.parse("12:30"));

  static Stream<Arguments> builderFilters() {
    Instant instant = Instant.parse("2011-05-13T04:42:34.005Z");
    OffsetDateTime offset = OffsetDateTime.parse("2011-05-13T06:42:34+02:00");
    LocalDateTime localDateTime = LocalDateTime.parse("2011-05-13T04:42:34");
    LocalDate localDate = LocalDate.parse("1985-04-12");
    return Stream.of(
      arguments(FilterBuilder.create().equalTo("when", instant), "when EQ \"2011-05-13T04:42:34.005Z\""),
      arguments(FilterBuilder.create().notEqual("when", instant), "when NE \"2011-05-13T04:42:34.005Z\""),
      arguments(FilterBuilder.create().greaterThan("when", instant), "when GT \"2011-05-13T04:42:34.005Z\""),
      arguments(FilterBuilder.create().greaterThanOrEquals("when", instant), "when GE \"2011-05-13T04:42:34.005Z\""),
      arguments(FilterBuilder.create().lessThan("when", instant), "when LT \"2011-05-13T04:42:34.005Z\""),
      arguments(FilterBuilder.create().lessThanOrEquals("when", instant), "when LE \"2011-05-13T04:42:34.005Z\""),
      arguments(FilterBuilder.create().equalTo("when", offset), "when EQ \"2011-05-13T06:42:34+02:00\""),
      arguments(FilterBuilder.create().notEqual("when", offset), "when NE \"2011-05-13T06:42:34+02:00\""),
      arguments(FilterBuilder.create().greaterThan("when", offset), "when GT \"2011-05-13T06:42:34+02:00\""),
      arguments(FilterBuilder.create().greaterThanOrEquals("when", offset), "when GE \"2011-05-13T06:42:34+02:00\""),
      arguments(FilterBuilder.create().lessThan("when", offset), "when LT \"2011-05-13T06:42:34+02:00\""),
      arguments(FilterBuilder.create().lessThanOrEquals("when", offset), "when LE \"2011-05-13T06:42:34+02:00\""),
      arguments(FilterBuilder.create().equalTo("when", Date.from(instant)), "when EQ \"2011-05-13T04:42:34.005Z\""),
      arguments(FilterBuilder.create().greaterThan("when", localDateTime), "when GT \"2011-05-13T04:42:34\""),
      arguments(FilterBuilder.create().lessThan("when", localDate), "when LT \"1985-04-12T00:00:00\"")
    );
  }

  @ParameterizedTest
  @MethodSource("builderFilters")
  public void datesAreWrittenByType(FilterBuilder builder, String expected) {
    assertThat(builder.build().getFilter()).isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
    // the same moment, whatever the offset
    "instant eq \"2011-05-13T04:42:34Z\"              | true",
    "instant eq \"2011-05-13T06:42:34+02:00\"         | true",
    "instant eq \"2011-05-13T04:42:34.000Z\"          | true",
    "instant ne \"2011-05-13T06:42:34+02:00\"         | false",
    "instant gt \"2011-05-13T04:42:34Z\"              | false",
    "instant ge \"2011-05-13T04:42:34Z\"              | true",
    "instant lt \"2011-05-13T04:42:34Z\"              | false",
    "instant le \"2011-05-13T04:42:34Z\"              | true",
    "instant gt \"2011-05-13T04:42:33Z\"              | true",
    // text order would get this wrong
    "instant lt \"2011-05-13T04:00:00-02:00\"         | true",
    "date eq \"2011-05-13T04:42:34Z\"                 | true",
    "date gt \"2010-01-01T00:00:00Z\"                 | true",
    "offsetDateTime eq \"2011-05-13T04:42:34Z\"       | true",
    "offsetDateTime lt \"2011-05-13T04:42:35Z\"       | true",
    "localDateTime eq \"2011-05-13T04:42:34\"         | true",
    "localDateTime gt \"2011-05-13T04:42:33\"         | true",
    "localDate eq \"1985-04-12T00:00:00\"             | true",
    "localDate lt \"1985-04-12T00:00:01\"             | true",
    "localDate gt \"1985-04-11T00:00:00\"             | true",
    // only one has an offset, so the order is unknown within 14 hours
    "instant eq \"2011-05-13T04:42:34\"               | false",
    "instant ne \"2011-05-13T04:42:34\"               | true",
    "instant gt \"2011-05-13T04:42:33\"               | false",
    "instant lt \"2011-05-13T04:42:35\"               | false",
    "instant gt \"2011-05-12T14:42:33\"               | true",
    "instant gt \"2011-05-12T14:42:34\"               | false",
    "instant lt \"2011-05-13T18:42:35\"               | true",
    "instant lt \"2011-05-13T18:42:34\"               | false",
    "localDate lt \"1985-04-13T00:00:00Z\"            | true",
    "localDate gt \"1985-04-11T00:00:00Z\"            | true",
    "localDate eq \"1985-04-12T00:00:00Z\"            | false",
    // not dates, or not for dates
    "instant eq \"yesterday\"                         | false",
    "instant ne \"yesterday\"                         | false",
    "instant eq 5                                     | false",
    "instant sw \"2011\"                              | false",
    "instant pr                                       | true"
  })
  public void datesAreMatchedChronologically(String filter, boolean expected) throws FilterParseException {
    FilterExpression expression = new Filter(filter).getExpression();

    assertThat(FilterExpressions.<Object>inMemory(expression, SCHEMA).test(DATES)).isEqualTo(expected);
  }

  @Test
  public void builtFiltersMatchTheirOwnType() {
    assertMatches(FilterBuilder.create().equalTo("instant", DATES.instant));
    assertMatches(FilterBuilder.create().equalTo("date", DATES.date));
    assertMatches(FilterBuilder.create().equalTo("offsetDateTime", DATES.offsetDateTime));
    assertMatches(FilterBuilder.create().equalTo("localDateTime", DATES.localDateTime));
    assertMatches(FilterBuilder.create().equalTo("localDate", DATES.localDate));
  }

  @Test
  public void jsonValuesAreMatched() throws FilterParseException {
    // patches are applied to a Map of JSON values
    FilterExpression expression = new Filter("instant eq \"2011-05-13T06:42:34+02:00\"").getExpression();

    assertThat(FilterExpressions.<Object>inMemoryMap(expression, SCHEMA).test(Map.of("instant", "2011-05-13T04:42:34Z"))).isTrue();
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
    "localDate eq \"1985-04-12\" | true",
    "localDate eq \"1985-04-13\" | false",
    "localDate ne \"1985-04-13\" | true",
    "localDate lt \"1985-04-13\" | true"
  })
  public void customJsonFormatsAreMatchedAsText(String filter, boolean expected) throws FilterParseException {
    // an attribute can have its own adapter
    FilterExpression expression = new Filter(filter).getExpression();

    assertThat(FilterExpressions.<Object>inMemoryMap(expression, SCHEMA).test(Map.of("localDate", "1985-04-12"))).isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
    "localTime eq \"12:30:00\" | true",
    "localTime eq \"12:30\"    | false",
    "localTime ne \"12:30:00\" | false",
    "localTime sw \"12:30:\"   | true",
    "localTime ew \":00\"      | true",
    "localTime co \"30\"       | true",
    "localTime gt \"12:29:59\" | true",
    "localTime lt \"12:29:59\" | false"
  })
  public void timesAreMatchedAsTheirJsonString(String filter, boolean expected) throws FilterParseException {
    // a time is a SCIM string, written as 12:30:00, so an object and a patch Map match the same way
    FilterExpression expression = new Filter(filter).getExpression();

    assertThat(FilterExpressions.<Object>inMemory(expression, SCHEMA).test(DATES)).isEqualTo(expected);
    assertThat(FilterExpressions.<Object>inMemoryMap(expression, SCHEMA).test(Map.of("localTime", "12:30:00"))).isEqualTo(expected);
  }

  private static void assertMatches(FilterBuilder builder) {
    assertThat(FilterExpressions.<Object>inMemory(builder.build().getExpression(), SCHEMA).test(DATES)).isTrue();
  }

  @ScimExtensionType(id = "urn:test:dates", name = "Dates", description = "Dates")
  record DatesExtension(
    @ScimAttribute Instant instant,
    @ScimAttribute Date date,
    @ScimAttribute OffsetDateTime offsetDateTime,
    @ScimAttribute LocalDateTime localDateTime,
    @ScimAttribute LocalDate localDate,
    @ScimAttribute LocalTime localTime) implements ScimExtension {

    @Override
    public String getUrn() {
      return "urn:test:dates";
    }
  }
}
