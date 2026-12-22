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

import java.net.URI;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.enterprise.inject.spi.CDI;
import jakarta.ws.rs.core.*;
import jakarta.ws.rs.core.Response.ResponseBuilder;
import jakarta.ws.rs.core.Response.Status;
import jakarta.ws.rs.core.Response.Status.Family;

import org.apache.directory.scim.core.repository.ETag;
import org.apache.directory.scim.protocol.exception.ScimException;
import org.apache.directory.scim.server.exception.*;
import org.apache.directory.scim.core.repository.RepositoryRegistry;
import org.apache.directory.scim.core.repository.Repository;
import org.apache.directory.scim.core.schema.SchemaRegistry;
import org.apache.directory.scim.spec.exception.ResourceException;
import org.apache.directory.scim.spec.schema.Meta;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.apache.directory.scim.core.repository.annotations.ScimProcessingExtension;
import org.apache.directory.scim.core.repository.extensions.AttributeFilterExtension;
import org.apache.directory.scim.core.repository.extensions.ProcessingExtension;
import org.apache.directory.scim.core.repository.extensions.ClientFilterException;
import org.apache.directory.scim.protocol.adapter.FilterWrapper;
import org.apache.directory.scim.protocol.BaseResourceTypeResource;
import org.apache.directory.scim.server.configuration.ServerConfiguration;
import org.apache.directory.scim.spec.filter.PageRequest;
import org.apache.directory.scim.spec.filter.attribute.AttributeReference;
import org.apache.directory.scim.spec.filter.attribute.AttributeReferenceListWrapper;
import org.apache.directory.scim.protocol.data.ListResponse;
import org.apache.directory.scim.protocol.data.PatchRequest;
import org.apache.directory.scim.protocol.data.SearchRequest;
import org.apache.directory.scim.spec.filter.FilterResponse;
import org.apache.directory.scim.spec.filter.Filter;
import org.apache.directory.scim.spec.schema.ResourceType;
import org.apache.directory.scim.spec.schema.Schema;
import org.apache.directory.scim.spec.filter.SortOrder;
import org.apache.directory.scim.core.repository.ScimRequestContext;
import org.apache.directory.scim.spec.resources.ScimResource;

public abstract class BaseResourceTypeResourceImpl<T extends ScimResource> implements BaseResourceTypeResource<T> {
  /** A logger for this class */
  private static final Logger log = LoggerFactory.getLogger(BaseResourceTypeResourceImpl.class);

  private final RepositoryRegistry repositoryRegistry;

  private final SchemaRegistry schemaRegistry;

  private final AttributeUtil attributeUtil;

  private final Class<T> resourceClass;

  private final ServerConfiguration serverConfiguration;

  // TODO: Field injection of UriInfo, Request should work with all implementations
  // CDI can be used directly in Jakarta WS 4
  @Context
  UriInfo uriInfo;

  @Context
  Request request;

  @Context
  HttpHeaders headers;

  public BaseResourceTypeResourceImpl(SchemaRegistry schemaRegistry, RepositoryRegistry repositoryRegistry, Class<T> resourceClass) {
    this(schemaRegistry, repositoryRegistry, resourceClass, new ServerConfiguration());
  }

  /**
   * Creates a new instance with an explicit {@link ServerConfiguration}.
   *
   * @param schemaRegistry      the schema registry
   * @param repositoryRegistry  the repository registry
   * @param resourceClass       the SCIM resource class managed by this endpoint
   * @param serverConfiguration the server configuration, used to enforce limits
   */
  public BaseResourceTypeResourceImpl(SchemaRegistry schemaRegistry, RepositoryRegistry repositoryRegistry, Class<T> resourceClass, ServerConfiguration serverConfiguration) {
    this.schemaRegistry = schemaRegistry;
    this.repositoryRegistry = repositoryRegistry;
    this.resourceClass = resourceClass;
    this.attributeUtil = new AttributeUtil(schemaRegistry);
    this.serverConfiguration = serverConfiguration;
  }

  public Repository<T> getRepository() {
    return repositoryRegistry.getRepository(resourceClass);
  }

  Repository<T> getRepositoryInternal() throws ScimException {
    Repository<T> repository = getRepository();
    if (repository == null) {
      throw new ScimException(Status.NOT_IMPLEMENTED, "Provider not defined");
    }
    return repository;
  }

  @Override
  public Response getById(String id, AttributeReferenceListWrapper attributes, AttributeReferenceListWrapper excludedAttributes) throws ScimException, ResourceException {
    if (uriInfo.getQueryParameters().getFirst("filter") != null) {
      return Response.status(Status.FORBIDDEN).build();
    }
    
    Set<AttributeReference> attributeReferences = AttributeReferenceListWrapper.getAttributeReferences(attributes);
    Set<AttributeReference> excludedAttributeReferences = AttributeReferenceListWrapper.getAttributeReferences(excludedAttributes);
    validateAttributes(attributeReferences, excludedAttributeReferences);
    attributeReferences = qualifyReferences(attributeReferences);
    excludedAttributeReferences = qualifyReferences(excludedAttributeReferences);

    Repository<T> repository = getRepositoryInternal();

    T resource = null;
    try {
      resource = repository.get(id, new ScimRequestContext(attributeReferences, excludedAttributeReferences));
    } catch (UnableToRetrieveResourceException e2) {
      Status status = Status.fromStatusCode(e2.getStatus());
      if (status.getFamily().equals(Family.SERVER_ERROR)) {
        throw e2;
      }
    }

    if (resource == null) {
      throw notFoundException(id);
    }

    EntityTag etag = fromVersion(resource);
    if (etag != null) {
      ResponseBuilder evaluatePreconditionsResponse = request.evaluatePreconditions(etag);
      if (evaluatePreconditionsResponse != null) {
        return Response.status(Status.NOT_MODIFIED).build();
      }
    }

    // Process Attributes
    resource = processFilterAttributeExtensions(repository, resource, attributeReferences, excludedAttributeReferences);
    resource = attributesForDisplayThrowOnError(resource, attributeReferences, excludedAttributeReferences);
    return Response.ok()
                   .entity(resource)
                   .location(uriInfo.getAbsolutePath())
                   .tag(etag)
                   .build();
  }

  @Override
  public Response query(AttributeReferenceListWrapper attributes, AttributeReferenceListWrapper excludedAttributes, FilterWrapper filter, AttributeReference sortBy, SortOrder sortOrder, Integer startIndex, Integer count) throws ScimException, ResourceException {
    SearchRequest searchRequest = new SearchRequest();
    searchRequest.setAttributes(AttributeReferenceListWrapper.getAttributeReferences(attributes));
    searchRequest.setExcludedAttributes(AttributeReferenceListWrapper.getAttributeReferences(excludedAttributes));

    if (filter != null) {
      searchRequest.setFilter(filter.getFilter());
    }
    else {
      searchRequest.setFilter(null);
    }

    searchRequest.setSortBy(sortBy);
    searchRequest.setSortOrder(sortOrder);
    searchRequest.setStartIndex(startIndex);
    searchRequest.setCount(count);

    return find(searchRequest);
  }

  @Override
  public Response create(T resource, AttributeReferenceListWrapper attributes, AttributeReferenceListWrapper excludedAttributes) throws ScimException, ResourceException {
    Repository<T> repository = getRepositoryInternal();

    Set<AttributeReference> attributeReferences = AttributeReferenceListWrapper.getAttributeReferences(attributes);
    Set<AttributeReference> excludedAttributeReferences = AttributeReferenceListWrapper.getAttributeReferences(excludedAttributes);
    validateAttributes(attributeReferences, excludedAttributeReferences);
    attributeReferences = qualifyReferences(attributeReferences);
    excludedAttributeReferences = qualifyReferences(excludedAttributeReferences);

    T created = repository.create(resource, new ScimRequestContext(attributeReferences, excludedAttributeReferences, null, null, null));

    EntityTag etag = fromVersion(created);

    // Process Attributes
    created = processFilterAttributeExtensions(repository, created, attributeReferences, excludedAttributeReferences);

    try {
      created = attributesForDisplay(created, attributeReferences, excludedAttributeReferences);
    } catch (AttributeException e) {
        log.debug("Exception thrown while processing attributes", e);
    }

    Objects.requireNonNull(created.getId(), "Repository must supply an id for a resource");
    URI location = uriInfo.getAbsolutePathBuilder()
      .path(created.getId())
      .build();

    return Response.status(Status.CREATED)
      .location(location)
      .tag(etag)
      .entity(created)
      .build();
  }

  @Override
  public Response find(SearchRequest request) throws ScimException, ResourceException {
    Repository<T> repository = getRepositoryInternal();

    Set<AttributeReference> attributeReferences = Optional.ofNullable(request.getAttributes())
                                                          .orElse(Collections.emptySet());
    Set<AttributeReference> excludedAttributeReferences = Optional.ofNullable(request.getExcludedAttributes())
                                                                  .orElse(Collections.emptySet());
    validateAttributes(attributeReferences, excludedAttributeReferences);
    attributeReferences = qualifyReferences(attributeReferences);
    excludedAttributeReferences = qualifyReferences(excludedAttributeReferences);

    Filter filter = request.getFilter();
    PageRequest pageRequest = clampPageRequest(request.getPageRequest());
    ScimRequestContext requestContext = new ScimRequestContext(attributeReferences, excludedAttributeReferences, pageRequest, request.getSortRequest(), null);

    ListResponse<T> listResponse = new ListResponse<>();

    FilterResponse<T> filterResp = repository.find(filter, requestContext);

    // totalResults is the number of matches before pagination, so report it even when
    // this page is empty, e.g. for count=0 or a startIndex past the last match.
    // No repository response means no matches, so totalResults stays 0.
    // (https://tools.ietf.org/html/rfc7644#section-3.4.2.4)
    if (filterResp != null) {
      listResponse.setTotalResults(filterResp.getTotalResults());
    }

    Collection<T> resources = filterResp != null && filterResp.getResources() != null
      ? filterResp.getResources()
      : Collections.emptyList();

    // With no matches, return only totalResults=0. Otherwise this is a page of results:
    // Resources is required when totalResults is non-zero, and startIndex and itemsPerPage
    // are required for a page, even an empty one.
    // (https://tools.ietf.org/html/rfc7644#section-3.4.2)
    if (!resources.isEmpty() || listResponse.getTotalResults() > 0) {
      log.debug("Find returned " + resources.size());
      listResponse.setItemsPerPage(resources.size());
      int startIndex = Optional.ofNullable(request.getPageRequest().getStartIndex()).orElse(1);
      listResponse.setStartIndex(startIndex);

      List<T> results = new ArrayList<>();

      for (T resource : resources) {

        // Process Attributes
        resource = processFilterAttributeExtensions(repository, resource, attributeReferences, excludedAttributeReferences);
        resource = attributesForDisplayThrowOnError(resource, attributeReferences, excludedAttributeReferences);
        results.add(resource);
      }

      listResponse.setResources(results);
    }

    return Response.ok()
                   .entity(listResponse)
                   .build();
  }

  @Override
  public Response update(T resource, String id, AttributeReferenceListWrapper attributes, AttributeReferenceListWrapper excludedAttributes) throws ScimException, ResourceException {
    return update(attributes, excludedAttributes, (requestContext, repository) -> repository.update(id, resource, requestContext));
  }

  @Override
  public Response patch(PatchRequest patchRequest, String id, AttributeReferenceListWrapper attributes, AttributeReferenceListWrapper excludedAttributes) throws ScimException, ResourceException {
    return update(attributes, excludedAttributes, (requestContext, repository)
      -> repository.patch(id, patchRequest.getPatchOperationList(), requestContext));
  }

  @Override
  public Response delete(String id) throws ScimException, ResourceException {
      Repository<T> repository = getRepositoryInternal();
      repository.delete(id);
      return Response.noContent()
        .build();
  }

  private Response update(AttributeReferenceListWrapper attributes, AttributeReferenceListWrapper excludedAttributes, UpdateFunction<T> updateFunction) throws ScimException, ResourceException {
    Repository<T> repository = getRepositoryInternal();

    Set<AttributeReference> attributeReferences = AttributeReferenceListWrapper.getAttributeReferences(attributes);
    Set<AttributeReference> excludedAttributeReferences = AttributeReferenceListWrapper.getAttributeReferences(excludedAttributes);
    validateAttributes(attributeReferences, excludedAttributeReferences);
    attributeReferences = qualifyReferences(attributeReferences);
    excludedAttributeReferences = qualifyReferences(excludedAttributeReferences);

    String requestEtag = headers.getHeaderString("If-Match");
    Set<ETag> etags = EtagParser.parseETag(requestEtag);
    ScimRequestContext requestContext = new ScimRequestContext(attributeReferences, excludedAttributeReferences, null, null, etags);

    T updated = updateFunction.update(requestContext, repository);

    // Process Attributes
    updated = processFilterAttributeExtensions(repository, updated, attributeReferences, excludedAttributeReferences);
    updated = attributesForDisplayIgnoreErrors(updated, attributeReferences, excludedAttributeReferences);

    EntityTag etag = fromVersion(updated);
    return Response.ok(updated)
      .location(uriInfo.getAbsolutePath())
      .tag(etag)
      .build();
  }

  @SuppressWarnings("unchecked")
  private T processFilterAttributeExtensions(Repository<T> repository, T resource, Set<AttributeReference> attributeReferences, Set<AttributeReference> excludedAttributeReferences) throws ScimException {
    ScimProcessingExtension annotation = repository.getClass()
                                                 .getAnnotation(ScimProcessingExtension.class);
    if (annotation != null) {
      Class<? extends ProcessingExtension>[] value = annotation.value();
      for (Class<? extends ProcessingExtension> class1 : value) {
        ProcessingExtension processingExtension = CDI.current().select(class1).get();
        if (processingExtension instanceof AttributeFilterExtension attributeFilterExtension) {
          ScimRequestContext scimRequestContext = new ScimRequestContext()
            .setIncludedAttributes(attributeReferences)
            .setExcludedAttributes(excludedAttributeReferences);

          try {
            resource = (T) attributeFilterExtension.filterAttributes(resource, scimRequestContext);
            log.debug("Resource now - " + resource.toString());
          } catch (ClientFilterException e) {
            throw new ScimException(Status.fromStatusCode(e.getStatus()), e.getMessage(), e);
          }
        }
      }
    }

    return resource;
  }

  private <T extends ScimResource> T attributesForDisplay(T resource, Set<AttributeReference> includedAttributes, Set<AttributeReference> excludedAttributes) throws AttributeException {
    if (!excludedAttributes.isEmpty()) {
      resource = attributeUtil.setExcludedAttributesForDisplay(resource, excludedAttributes);
    } else {
      resource = attributeUtil.setAttributesForDisplay(resource, includedAttributes);
    }
    return resource;
  }

  private T attributesForDisplayIgnoreErrors(T resource, Set<AttributeReference> includedAttributes, Set<AttributeReference> excludedAttributes) {
    try {
      return attributesForDisplay(resource, includedAttributes, excludedAttributes);
    } catch (AttributeException e) {
      if (log.isDebugEnabled()) {
        log.debug("Failed to handle attribute processing in update " + e.getMessage(), e);
      } else {
        log.warn("Failed to handle attribute processing in update " + e.getMessage());
      }
    }
    return resource;
  }

  private T attributesForDisplayThrowOnError(T resource, Set<AttributeReference> includedAttributes, Set<AttributeReference> excludedAttributes) throws ScimException {
    try {
      return attributesForDisplay(resource, includedAttributes, excludedAttributes);
    } catch (AttributeException e) {
      throw new ScimException(Status.INTERNAL_SERVER_ERROR, "Failed to parse the attribute query value " + e.getMessage(), e);
    }
  }

  private ScimException notFoundException(String id) {
    return new ScimException(Status.NOT_FOUND, "Resource " + id + " not found");
  }

  private void validateAttributes(Set<AttributeReference> attributeReferences, Set<AttributeReference> excludedAttributeReferences) throws ScimException {
    if (!attributeReferences.isEmpty() && !excludedAttributeReferences.isEmpty()) {
      throw new ScimException(Status.BAD_REQUEST, "Cannot include both attributes and excluded attributes in a single request");
    }
  }

  private EntityTag fromVersion(ScimResource resource) {
    Meta meta = resource.getMeta();
    if (meta != null) {
      String version = meta.getVersion();
      if (version != null) {
        return new EntityTag(version);
      }
    }
    return null;
  }

  /**
   * Normalizes {@link AttributeReference} objects to their fully qualified form by
   * resolving unqualified attribute names against the base schema and extension schemas
   * for this resource type. References that already have a URN are returned as-is.
   */
  private Set<AttributeReference> qualifyReferences(Set<AttributeReference> refs) {
    if (refs == null || refs.isEmpty()) {
      return refs;
    }

    org.apache.directory.scim.spec.annotation.ScimResourceType annotation =
      resourceClass.getAnnotation(org.apache.directory.scim.spec.annotation.ScimResourceType.class);
    if (annotation == null) {
      return refs;
    }

    ResourceType resourceType = schemaRegistry.getResourceType(annotation.name());
    if (resourceType == null) {
      return refs;
    }

    Schema baseSchema = schemaRegistry.getSchema(resourceType.getSchemaUrn());

    return refs.stream()
      .map(ref -> {
        if (ref.isFullyQualified()) {
          return ref;
        }

        // Try base schema first
        if (baseSchema != null && baseSchema.getAttribute(ref.getAttributeName()) != null) {
          return new AttributeReference(baseSchema.getId(), ref.getFullAttributeName());
        }

        // Try extension schemas
        if (resourceType.getSchemaExtensions() != null) {
          for (ResourceType.SchemaExtensionConfiguration ext : resourceType.getSchemaExtensions()) {
            Schema extSchema = schemaRegistry.getSchema(ext.getSchemaUrn());
            if (extSchema != null && extSchema.getAttribute(ref.getAttributeName()) != null) {
              return new AttributeReference(extSchema.getId(), ref.getFullAttributeName());
            }
          }
        }

        return ref; // best-effort: leave unresolved
      })
      .collect(Collectors.toUnmodifiableSet());
  }

  /**
   * Returns a {@link PageRequest} whose {@code count} is capped at
   * {@link ServerConfiguration#getFilterMaxResults()} when that ceiling is
   * positive (i.e. enabled). A null or negative {@code count} is treated as
   * "no limit / invalid" and is replaced by the ceiling. A count of 0 is
   * preserved (RFC 7644: zero means return no resources, only totalResults).
   * If {@code original} is null it is returned as-is.
   */
  private PageRequest clampPageRequest(PageRequest original) {
    if (original == null) {
      return null;
    }
    int ceiling = serverConfiguration.getFilterMaxResults();
    if (ceiling <= 0) {
      return original;
    }
    Integer count = original.getCount();
    if (count != null && count == 0) {
      return original;
    }
    if (count == null || count < 0 || count > ceiling) {
      return new PageRequest()
        .setStartIndex(original.getStartIndex())
        .setCount(ceiling);
    }
    return original;
  }

  @FunctionalInterface
  private interface UpdateFunction<T extends ScimResource> {
    T update(ScimRequestContext requestContext, Repository<T> repository) throws ResourceException;
  }
}
