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

package org.apache.directory.scim.server.rest;

import com.fasterxml.jackson.core.JsonProcessingException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.MultivaluedHashMap;
import org.apache.directory.scim.core.schema.SchemaRegistry;
import org.apache.directory.scim.spec.exception.InvalidValueException;
import org.apache.directory.scim.spec.resources.ScimUser;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.annotation.Annotation;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class ScimJacksonXmlBindJsonProviderTest {

  private final ScimJacksonXmlBindJsonProvider provider = new ScimJacksonXmlBindJsonProvider(schemaRegistry());

  @Test
  public void readsUser() throws IOException {
    Object user = read("{\"schemas\":[\"urn:ietf:params:scim:schemas:core:2.0:User\"],\"userName\":\"test\",\"active\":true}");

    assertThat(user).isInstanceOf(ScimUser.class);
    assertThat(((ScimUser) user).getActive()).isTrue();
  }

  @Test
  public void valueThatDoesNotFitItsTypeIsAnInvalidValue() {
    assertThatThrownBy(() -> read("{\"schemas\":[\"urn:ietf:params:scim:schemas:core:2.0:User\"],\"userName\":\"test\",\"active\":\"banana\"}"))
      .isInstanceOf(InvalidValueException.class)
      .hasMessageContaining("banana")
      .hasMessageNotContaining(ScimUser.class.getName());
  }

  @Test
  public void malformedJsonIsNotAnInvalidValue() {
    assertThatThrownBy(() -> read("{\"userName\":"))
      .isInstanceOf(JsonProcessingException.class);
  }

  @SuppressWarnings("unchecked")
  private Object read(String json) throws IOException {
    Class<Object> type = (Class<Object>) (Class<?>) ScimUser.class;
    return provider.readFrom(type, ScimUser.class, new Annotation[0], MediaType.APPLICATION_JSON_TYPE, new MultivaluedHashMap<>(),
      new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
  }

  private static SchemaRegistry schemaRegistry() {
    SchemaRegistry schemaRegistry = new SchemaRegistry();
    schemaRegistry.addSchema(ScimUser.class, List.of());
    return schemaRegistry;
  }
}
