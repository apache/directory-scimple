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

import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.directory.scim.spec.ObjectMapperFactory;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class MetaJsonTest {

  private final ObjectMapper objectMapper = ObjectMapperFactory.getObjectMapper();

  @Test
  public void datesAreWrittenInUtc() {
    Meta meta = new Meta()
      .setCreated(Instant.parse("2010-01-23T04:56:22Z"))
      .setLastModified(Instant.parse("2011-05-13T04:42:34.882Z"));

    JsonNode json = objectMapper.valueToTree(meta);

    assertThat(json.get("created").asText()).isEqualTo("2010-01-23T04:56:22Z");
    assertThat(json.get("lastModified").asText()).isEqualTo("2011-05-13T04:42:34.882Z");
  }

  @Test
  public void datesAreRead() throws Exception {
    Meta meta = objectMapper.readValue("{\"created\":\"2010-01-23T04:56:22Z\",\"lastModified\":\"2011-05-13T06:42:34+02:00\"}", Meta.class);

    assertThat(meta.getCreated()).isEqualTo(Instant.parse("2010-01-23T04:56:22Z"));
    assertThat(meta.getLastModified()).isEqualTo(Instant.parse("2011-05-13T04:42:34Z"));
  }

  @Test
  public void missingOffsetIsReadAsUtc() throws Exception {
    // as written by older versions of SCIMple
    Meta meta = objectMapper.readValue("{\"created\":\"2010-01-23T04:56:22.123456\"}", Meta.class);

    assertThat(meta.getCreated()).isEqualTo(Instant.parse("2010-01-23T04:56:22.123456Z"));
  }

  @Test
  public void missingDatesStayNull() throws Exception {
    Meta meta = objectMapper.readValue("{\"created\":null}", Meta.class);

    assertThat(meta.getCreated()).isNull();
    assertThat(meta.getLastModified()).isNull();
    assertThat(objectMapper.<JsonNode>valueToTree(meta).hasNonNull("created")).isFalse();
  }

  @Test
  public void invalidDateIsRejected() {
    assertThatThrownBy(() -> objectMapper.readValue("{\"created\":\"yesterday\"}", Meta.class))
      .isInstanceOf(JsonMappingException.class);
  }
}
