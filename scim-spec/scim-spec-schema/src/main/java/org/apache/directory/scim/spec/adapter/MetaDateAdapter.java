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

package org.apache.directory.scim.spec.adapter;

import jakarta.xml.bind.annotation.adapters.XmlAdapter;
import org.apache.directory.scim.spec.schema.ScimDateTimes;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAccessor;

/**
 * Converts the dates in {@link org.apache.directory.scim.spec.schema.Meta}, which are always written in UTC.
 * <p>
 * Older versions of SCIMple wrote these dates with no offset. Those are read as UTC, so that a client can still read
 * resources from an older server.
 */
public class MetaDateAdapter extends XmlAdapter<String, Instant> {

  @Override
  public Instant unmarshal(String value) {
    if (value == null) {
      return null;
    }
    TemporalAccessor dateTime = ScimDateTimes.parse(value);
    return dateTime instanceof LocalDateTime localDateTime
      ? localDateTime.toInstant(ZoneOffset.UTC)
      : ScimDateTimes.parseInstant(value);
  }

  @Override
  public String marshal(Instant value) {
    return value == null ? null : ScimDateTimes.format(value);
  }
}
