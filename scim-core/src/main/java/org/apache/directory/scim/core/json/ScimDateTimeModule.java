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

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.core.Version;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import org.apache.directory.scim.spec.schema.ScimDateTimes;

import java.io.IOException;
import java.io.Serial;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.function.Function;

/**
 * Reads and writes Java dates as SCIM {@code dateTime} values, see {@link ScimDateTimes}. A {@link LocalTime} has no
 * date, so it is a SCIM {@code string} in ISO 8601 format, e.g. {@code 12:30:00}. An adapter annotation on a field takes
 * priority over this module.
 */
class ScimDateTimeModule extends SimpleModule {

  @Serial
  private static final long serialVersionUID = -5127336404962815367L;

  ScimDateTimeModule() {
    super("scim-date-times", Version.unknownVersion());
    add(Instant.class, ScimDateTimes::format, ScimDateTimes::parseInstant);
    add(Date.class, ScimDateTimes::format, value -> Date.from(ScimDateTimes.parseInstant(value)));
    add(OffsetDateTime.class, ScimDateTimes::format, ScimDateTimes::parseOffsetDateTime);
    add(LocalDateTime.class, ScimDateTimes::format, ScimDateTimes::parseLocalDateTime);
    add(LocalDate.class, ScimDateTimes::format, ScimDateTimes::parseLocalDate);
    add(LocalTime.class, value -> DateTimeFormatter.ISO_LOCAL_TIME.format(value), LocalTime::parse);
  }

  private <T> void add(Class<T> type, Function<T, String> format, Function<String, T> parse) {
    addSerializer(type, new DateTimeSerializer<>(type, format));
    addDeserializer(type, new DateTimeDeserializer<>(type, parse));
  }

  private static class DateTimeSerializer<T> extends StdSerializer<T> {

    @Serial
    private static final long serialVersionUID = 4803527518846150472L;

    private final transient Function<T, String> format;

    DateTimeSerializer(Class<T> type, Function<T, String> format) {
      super(type);
      this.format = format;
    }

    @Override
    public void serialize(T value, JsonGenerator generator, SerializerProvider provider) throws IOException {
      generator.writeString(format.apply(value));
    }
  }

  private static class DateTimeDeserializer<T> extends StdDeserializer<T> {

    @Serial
    private static final long serialVersionUID = -1934718352650429128L;

    private final transient Function<String, T> parse;

    DateTimeDeserializer(Class<T> type, Function<String, T> parse) {
      super(type);
      this.parse = parse;
    }

    @Override
    @SuppressWarnings("unchecked")
    public T deserialize(JsonParser parser, DeserializationContext context) throws IOException {
      if (!parser.hasToken(JsonToken.VALUE_STRING)) {
        throw InvalidFormatException.from(parser, "A date must be a string", parser.getText(), handledType());
      }
      String value = parser.getText();
      try {
        return parse.apply(value);
      } catch (DateTimeException e) {
        return (T) context.handleWeirdStringValue(handledType(), value, "%s", e.getMessage());
      }
    }
  }
}
