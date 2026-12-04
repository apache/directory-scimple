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

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.apache.directory.scim.server.exception.*;

/**
 * Provides the SCIM defined set of end-points and resources without declaring a
 * JAX-RS application. Additional end-points and extensions can be added by the
 * implementing class.
 * 
 * @author Chris Harm &lt;crh5255@psu.edu&gt;
 */
public final class ScimResourceHelper {

  static final Set<Class<?>> RESOURCE_CLASSES = Set.of(
    BulkResourceImpl.class,
    GroupResourceImpl.class,
    ResourceTypesResourceImpl.class,
    SchemaResourceImpl.class,
    SearchResourceImpl.class,
    SelfResourceImpl.class,
    ServiceProviderConfigResourceImpl.class,
    UserResourceImpl.class);

  static final Set<Class<?>> EXCEPTION_MAPPER_CLASSES = Set.of(
    UnsupportedFilterExceptionMapper.class,
    ResourceExceptionMapper.class,
    ScimExceptionMapper.class,
    FilterParseExceptionMapper.class,
    WebApplicationExceptionMapper.class,
    UnsupportedOperationExceptionMapper.class,
    MutabilityExceptionMapper.class,
    InvalidValueExceptionMapper.class,
    BulkPayloadTooLargeExceptionMapper.class,
    GenericExceptionMapper.class);

  static final Set<Class<?>> MEDIA_TYPE_SUPPORT_CLASSES = Set.of(
    ScimJacksonXmlBindJsonProvider.class
  );

  /**
   * JAX-RS {@code DynamicFeature}s registered by {@link ScimpleFeature}. These are
   * not resources or exception mappers; they bind request/response filters to
   * specific endpoints (e.g. the bulk payload-size guard on {@code POST /Bulk}).
   */
  static final Set<Class<?>> FEATURE_CLASSES = Set.of(
    BulkPayloadSizeDynamicFeature.class);

  static final Set<Class<?>> SCIMPLE_CLASSES = Stream.of(
      RESOURCE_CLASSES,
      EXCEPTION_MAPPER_CLASSES,
      MEDIA_TYPE_SUPPORT_CLASSES,
      FEATURE_CLASSES)
      .flatMap(Collection::stream)
      .collect(Collectors.toUnmodifiableSet());

  private ScimResourceHelper() {
    // Make this a utility class
  }

  public static Set<Class<?>> scimpleFeatureAndResourceClasses() {
    Set<Class<?>> classes = new HashSet<>(RESOURCE_CLASSES);
    classes.add(ScimpleFeature.class);
    return Collections.unmodifiableSet(classes);
  }
}
