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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

public class FilterExpressionsTest {

  @ParameterizedTest
  @CsvSource({"true, true", "True, true", "TRUE, true", "false, false", "fAlSe, false"})
  public void toBooleanReadsBooleanStrings(String value, boolean expected) {
    assertThat(FilterExpressions.toBoolean(value)).contains(expected);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "yes", "1", " true"})
  public void toBooleanRejectsOtherStrings(String value) {
    assertThat(FilterExpressions.toBoolean(value)).isEmpty();
  }

  @Test
  public void toBooleanHandlesNonStrings() {
    assertThat(FilterExpressions.toBoolean(Boolean.TRUE)).contains(true);
    assertThat(FilterExpressions.toBoolean(null)).isEmpty();
    assertThat(FilterExpressions.toBoolean(1)).isEmpty();
  }
}
