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

import org.apache.directory.scim.spec.filter.attribute.AttributeReference;
import org.apache.directory.scim.spec.resources.ScimUser;
import org.apache.directory.scim.spec.schema.AttributeContainer;
import org.apache.directory.scim.spec.schema.Schema;
import org.apache.directory.scim.spec.schema.Schemas;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every mapper subclass, not just the in-memory one, should get Booleans for boolean attributes.
 */
public class BaseFilterExpressionMapperTest {

  private static final Schema USER_SCHEMA = Schemas.schemaFor(ScimUser.class);

  @Test
  public void booleanStringIsCoercedForBooleanAttribute() throws FilterParseException {
    assertThat(compareValues("active eq \"True\"")).containsExactly(Boolean.TRUE);
    assertThat(compareValues("active ne \"FALSE\"")).containsExactly(Boolean.FALSE);
  }

  @Test
  public void booleanStringIsCoercedInLogicalAndGroupExpressions() throws FilterParseException {
    assertThat(compareValues("active eq \"true\" and not (userName eq \"True\")"))
      .containsExactly(Boolean.TRUE, "True");
  }

  @Test
  public void onlyEqAndNeAreCoerced() throws FilterParseException {
    assertThat(compareValues("active co \"true\"")).containsExactly("true");
    assertThat(compareValues("active sw \"True\"")).containsExactly("True");
    assertThat(compareValues("active ew \"e\"")).containsExactly("e");
    assertThat(compareValues("active gt \"false\"")).containsExactly("false");
    assertThat(compareValues("active le \"TRUE\"")).containsExactly("TRUE");
  }

  @Test
  public void attributeWithSchemaUrnIsCoerced() throws FilterParseException {
    assertThat(compareValues(ScimUser.SCHEMA_URI + ":active eq \"True\"")).containsExactly(Boolean.TRUE);
  }

  @Test
  public void attributeWithOtherUrnIsUnchanged() throws FilterParseException {
    // an extension's "active" isn't the core boolean "active"
    assertThat(compareValues("urn:example:params:scim:schemas:extension:custom:2.0:User:active eq \"True\""))
      .containsExactly("True");
  }

  @Test
  public void attributeWithUrnInSubAttributeContainerIsCoercedForItsSchemaOnly() {
    // for a value path, the container is the multi-valued attribute
    Schema.Attribute emails = USER_SCHEMA.getAttribute("emails");

    assertThat(compareValues(new AttributeComparisonExpression(new AttributeReference(ScimUser.SCHEMA_URI, "primary"), CompareOperator.EQ, "True"), emails))
      .containsExactly(Boolean.TRUE);
    assertThat(compareValues(new AttributeComparisonExpression(new AttributeReference("urn:example:custom", "primary"), CompareOperator.EQ, "True"), emails))
      .containsExactly("True");
  }

  @Test
  public void booleanLiteralIsUnchanged() throws FilterParseException {
    assertThat(compareValues("active eq true")).containsExactly(Boolean.TRUE);
  }

  @Test
  public void stringAttributeIsUnchanged() throws FilterParseException {
    assertThat(compareValues("userName eq \"True\"")).containsExactly("True");
  }

  @Test
  public void nonBooleanStringIsUnchanged() throws FilterParseException {
    assertThat(compareValues("active eq \"yes\"")).containsExactly("yes");
  }

  @Test
  public void unknownAttributeIsUnchanged() throws FilterParseException {
    assertThat(compareValues("doesNotExist eq \"True\"")).containsExactly("True");
  }

  @Test
  public void nullContainerIsUnchanged() throws FilterParseException {
    CompareValueCollector collector = new CompareValueCollector();
    collector.apply(new Filter("active eq \"True\"").getExpression(), null);
    assertThat(collector.compareValues).containsExactly("True");
  }

  @Test
  public void unchangedExpressionIsSameInstance() throws FilterParseException {
    FilterExpression expression = new Filter("userName eq \"True\"").getExpression();
    CompareValueCollector collector = new CompareValueCollector();
    collector.apply(expression, USER_SCHEMA);
    assertThat(collector.expressions).containsExactly((AttributeComparisonExpression) expression);
    assertThat(collector.expressions.get(0)).isSameAs(expression);
  }

  private static List<Object> compareValues(String filter) throws FilterParseException {
    return compareValues(new Filter(filter).getExpression(), USER_SCHEMA);
  }

  private static List<Object> compareValues(FilterExpression expression, AttributeContainer attributeContainer) {
    CompareValueCollector collector = new CompareValueCollector();
    collector.apply(expression, attributeContainer);
    return collector.compareValues;
  }

  /**
   * Records the comparisons it's given.
   */
  private static class CompareValueCollector extends BaseFilterExpressionMapper<Void> {

    private final List<Object> compareValues = new ArrayList<>();

    private final List<AttributeComparisonExpression> expressions = new ArrayList<>();

    @Override
    protected Void apply(AttributeComparisonExpression expression, AttributeContainer attributeContainer) {
      expressions.add(expression);
      compareValues.add(expression.getCompareValue());
      return null;
    }

    @Override
    protected Void apply(LogicalOperator op, Void left, Void right) {
      return null;
    }

    @Override
    protected Void negate(Void expression) {
      return null;
    }

    @Override
    protected Void apply(AttributePresentExpression expression, AttributeContainer attributeContainer) {
      return null;
    }

    @Override
    protected Void apply(ValuePathExpression expression, AttributeContainer attributeContainer) {
      return null;
    }
  }
}
