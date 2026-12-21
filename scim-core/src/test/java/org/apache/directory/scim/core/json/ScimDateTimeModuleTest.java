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

package org.apache.directory.scim.core.json;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import jakarta.xml.bind.annotation.XmlElement;
import org.apache.directory.scim.core.repository.DefaultPatchHandler;
import org.apache.directory.scim.core.schema.SchemaRegistry;
import org.apache.directory.scim.spec.annotation.ScimAttribute;
import org.apache.directory.scim.spec.annotation.ScimExtensionType;
import org.apache.directory.scim.spec.exception.InvalidValueException;
import org.apache.directory.scim.spec.filter.FilterParseException;
import org.apache.directory.scim.spec.filter.ValuePathExpression;
import org.apache.directory.scim.spec.filter.attribute.AttributeReference;
import org.apache.directory.scim.spec.patch.PatchOperation;
import org.apache.directory.scim.spec.patch.PatchOperationPath;
import org.apache.directory.scim.spec.resources.ScimExtension;
import org.apache.directory.scim.spec.resources.ScimResource;
import org.apache.directory.scim.spec.resources.ScimUser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class ScimDateTimeModuleTest {

  private static final String URN = "urn:test:dates";

  private final SchemaRegistry schemaRegistry = schemaRegistry();

  private final ObjectMapper objectMapper = ObjectMapperFactory.createObjectMapper(schemaRegistry);

  @Test
  public void extensionDatesAreWrittenByType() {
    JsonNode json = objectMapper.<JsonNode>valueToTree(user()).get(URN);

    assertThat(json.get("instant").textValue()).isEqualTo("2011-05-13T04:42:34.005Z");
    assertThat(json.get("date").textValue()).isEqualTo("2011-05-13T04:42:34.005Z");
    assertThat(json.get("offsetDateTime").textValue()).isEqualTo("2011-05-13T06:42:34+02:00");
    assertThat(json.get("localDateTime").textValue()).isEqualTo("2011-05-13T04:42:34");
    assertThat(json.get("localDate").textValue()).isEqualTo("1985-04-12T00:00:00");
    assertThat(json.get("localDates").get(0).textValue()).isEqualTo("1985-04-12T00:00:00");
    assertThat(json.get("localTime").textValue()).isEqualTo("12:30:00");
  }

  @Test
  public void extensionDatesRoundTrip() throws Exception {
    ScimResource actual = objectMapper.readValue(objectMapper.writeValueAsString(user()), ScimResource.class);

    assertDates(actual.getExtension(DatesExtension.class), dates());
  }

  @ParameterizedTest
  @CsvSource({
    "instant,        '\"2011-05-13T04:42:34\"',   must have a time zone offset",
    "date,           '\"2011-05-13T04:42:34\"',   must have a time zone offset",
    "offsetDateTime, '\"2011-05-13T04:42:34\"',   must have a time zone offset",
    "localDateTime,  '\"2011-05-13T04:42:34Z\"',  must not have a time zone offset",
    "localDate,      '\"1985-04-12T00:00:00Z\"',  must not have a time zone offset",
    "localDate,      '\"1985-04-12T10:00:00\"',   must be midnight",
    "localDate,      '\"1985-04-12\"',            could not be parsed",
    "instant,        '\"\"',                      could not be parsed",
    // a SCIM dateTime is a JSON string
    "date,           1305261754005,               must be a string",
    "localDate,      '[1985,4,12]',               must be a string",
    "localTime,      '\"1985-04-12T12:30:00\"',   could not be parsed",
    "localTime,      '[12,30]',                   must be a string"
  })
  public void invalidDatesAreRejected(String name, String value, String message) {
    assertThatThrownBy(() -> objectMapper.readValue("{\"" + name + "\":" + value + "}", DatesExtension.class))
      .isInstanceOf(InvalidFormatException.class)
      .hasMessageContaining(message);
  }

  @Test
  public void nullDatesStayNull() throws Exception {
    assertThat(objectMapper.readValue("{\"instant\":null}", DatesExtension.class).instant).isNull();
  }

  @Test
  public void datesArePatched() throws Exception {
    ScimUser updated = patch("localDate", "1990-01-31T00:00:00");

    DatesExtension expected = dates();
    expected.localDate = LocalDate.parse("1990-01-31");
    assertDates(updated.getExtension(DatesExtension.class), expected);
  }

  @Test
  public void javaDatesArePatched() throws Exception {
    ScimUser updated = patch("instant", Instant.parse("2020-01-01T00:00:00Z"));

    assertThat(updated.getExtension(DatesExtension.class).instant).isEqualTo(Instant.parse("2020-01-01T00:00:00Z"));
  }

  @Test
  public void invalidPatchDateIsAnInvalidValue() {
    assertThatThrownBy(() -> patch("instant", "2020-01-01T00:00:00"))
      .isInstanceOf(InvalidValueException.class)
      .hasMessageContaining("must have a time zone offset");
  }

  @Test
  public void serverErrorIsNotAnInvalidValue() {
    SchemaRegistry registry = new SchemaRegistry();
    registry.addSchema(ScimUser.class, List.of(NoDefaultConstructorExtension.class));
    ScimUser user = new ScimUser().setUserName("test");
    user.addExtension(new NoDefaultConstructorExtension("test"));
    PatchOperation operation = new PatchOperation()
      .setOperation(PatchOperation.Type.REPLACE)
      .setPath(new PatchOperationPath(new ValuePathExpression(new AttributeReference("displayName"))))
      .setValue("valid");

    assertThatThrownBy(() -> new DefaultPatchHandler(registry).apply(user, List.of(operation)))
      .isInstanceOf(IllegalArgumentException.class);
  }

  private ScimUser patch(String attribute, Object value) throws FilterParseException {
    PatchOperation operation = new PatchOperation()
      .setOperation(PatchOperation.Type.REPLACE)
      .setPath(PatchOperationPath.fromString(URN + ":" + attribute))
      .setValue(value);
    return new DefaultPatchHandler(schemaRegistry).apply(user(), List.of(operation));
  }

  private static SchemaRegistry schemaRegistry() {
    SchemaRegistry schemaRegistry = new SchemaRegistry();
    schemaRegistry.addSchema(ScimUser.class, List.of(DatesExtension.class));
    return schemaRegistry;
  }

  private static ScimUser user() {
    ScimUser user = new ScimUser().setUserName("test");
    user.addExtension(dates());
    return user;
  }

  private static DatesExtension dates() {
    DatesExtension dates = new DatesExtension();
    dates.instant = Instant.parse("2011-05-13T04:42:34.005Z");
    dates.date = Date.from(dates.instant);
    dates.offsetDateTime = OffsetDateTime.parse("2011-05-13T06:42:34+02:00");
    dates.localDateTime = LocalDateTime.parse("2011-05-13T04:42:34");
    dates.localDate = LocalDate.parse("1985-04-12");
    dates.localDates = new ArrayList<>(List.of(dates.localDate));
    dates.localTime = LocalTime.parse("12:30");
    return dates;
  }

  private static void assertDates(DatesExtension actual, DatesExtension expected) {
    assertThat(actual.instant).isEqualTo(expected.instant);
    assertThat(actual.date).isEqualTo(expected.date);
    // equals() because isEqualTo() ignores the offset
    assertThat(actual.offsetDateTime.equals(expected.offsetDateTime)).isTrue();
    assertThat(actual.localDateTime).isEqualTo(expected.localDateTime);
    assertThat(actual.localDate).isEqualTo(expected.localDate);
    assertThat(actual.localDates).isEqualTo(expected.localDates);
    assertThat(actual.localTime).isEqualTo(expected.localTime);
  }

  @ScimExtensionType(id = URN, name = "Dates", description = "Dates")
  public static class DatesExtension implements ScimExtension {

    @XmlElement
    @ScimAttribute
    private Instant instant;

    @XmlElement
    @ScimAttribute
    private Date date;

    @XmlElement
    @ScimAttribute
    private OffsetDateTime offsetDateTime;

    @XmlElement
    @ScimAttribute
    private LocalDateTime localDateTime;

    @XmlElement
    @ScimAttribute
    private LocalDate localDate;

    @XmlElement
    @ScimAttribute
    private List<LocalDate> localDates;

    @XmlElement
    @ScimAttribute
    private LocalTime localTime;

    @Override
    public String getUrn() {
      return URN;
    }
  }

  @ScimExtensionType(id = "urn:test:no-default-constructor", name = "NoDefaultConstructor", description = "Can't be read")
  public static class NoDefaultConstructorExtension implements ScimExtension {

    @XmlElement
    @ScimAttribute
    private final String value;

    public NoDefaultConstructorExtension(String value) {
      this.value = value;
    }

    @Override
    public String getUrn() {
      return "urn:test:no-default-constructor";
    }
  }
}
