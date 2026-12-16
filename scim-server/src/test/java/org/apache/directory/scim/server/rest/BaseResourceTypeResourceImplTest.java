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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import jakarta.ws.rs.core.MultivaluedMap;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;

import jakarta.ws.rs.core.UriInfo;
import org.apache.directory.scim.core.repository.RepositoryRegistry;
import org.apache.directory.scim.core.repository.ScimRequestContext;
import org.apache.directory.scim.core.schema.SchemaRegistry;
import org.apache.directory.scim.protocol.exception.ScimException;
import org.apache.directory.scim.server.configuration.ServerConfiguration;
import org.apache.directory.scim.spec.exception.ResourceException;
import org.apache.directory.scim.spec.filter.FilterResponse;
import org.apache.directory.scim.spec.filter.PageRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;

import org.apache.directory.scim.core.repository.Repository;
import org.apache.directory.scim.test.stub.ExampleObjectExtension;
import org.apache.directory.scim.test.stub.ExampleObjectExtension.ComplexObject;
import org.apache.directory.scim.spec.extension.EnterpriseExtension;
import org.apache.directory.scim.spec.extension.EnterpriseExtension.Manager;
import org.apache.directory.scim.spec.phonenumber.PhoneNumberParseException;
import org.apache.directory.scim.spec.filter.attribute.AttributeReferenceListWrapper;
import org.apache.directory.scim.protocol.data.ListResponse;
import org.apache.directory.scim.protocol.data.PatchRequest;
import org.apache.directory.scim.protocol.data.SearchRequest;
import org.apache.directory.scim.spec.resources.Address;
import org.apache.directory.scim.spec.resources.Name;
import org.apache.directory.scim.spec.resources.PhoneNumber;
import org.apache.directory.scim.spec.resources.ScimUser;
import org.apache.directory.scim.spec.resources.PhoneNumber.GlobalPhoneNumberBuilder;
import org.apache.directory.scim.spec.resources.PhoneNumber.LocalPhoneNumberBuilder;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
public class BaseResourceTypeResourceImplTest {
  
  @Mock
  Repository<ScimUser> repository;
  
  AttributeReferenceListWrapper includedAttributeList = new AttributeReferenceListWrapper("name.givenName, name.familyName");
  AttributeReferenceListWrapper excludedAttributeList = new AttributeReferenceListWrapper("emails, phoneNumbers");
  
  @Test
  public void testGetProviderInternal_ScimServerExceptionThrownWhenNoProvider() throws ScimException {
    // given
    @SuppressWarnings("rawtypes")
    BaseResourceTypeResourceImpl baseResourceImpl = mock(BaseResourceTypeResourceImpl.class);
    
    when(baseResourceImpl.getRepositoryInternal()).thenCallRealMethod();
    
    // when
    assertThrows(ScimException.class, () -> baseResourceImpl.getRepositoryInternal());
  }
  
  @SuppressWarnings("unchecked")
  @Test
  public void testGetById_ForbiddenIfNoFilter() throws ScimException, ResourceException {
    // given
    @SuppressWarnings("rawtypes")
    BaseResourceTypeResourceImpl baseResourceImpl = mock(BaseResourceTypeResourceImpl.class);
    UriInfo uriInfo = mock(UriInfo.class);
    MultivaluedMap queryParams = mock(MultivaluedMap.class);
    baseResourceImpl.uriInfo = uriInfo;

    when(uriInfo.getQueryParameters()).thenReturn(queryParams);
    when(queryParams.getFirst("filter")).thenReturn("not null");
    when(baseResourceImpl.getById("1", includedAttributeList, excludedAttributeList)).thenCallRealMethod();
    
    // when
    Response response = baseResourceImpl.getById("1", includedAttributeList, excludedAttributeList);
    
    // then
    assertNotNull(response);
    assertEquals(response.getStatus(), Status.FORBIDDEN.getStatusCode());
  }
  
  @Test
  public void testQuery_NullParametersValid() throws ScimException, ResourceException {
    // given
    @SuppressWarnings("rawtypes")
    BaseResourceTypeResourceImpl baseResourceImpl = mock(BaseResourceTypeResourceImpl.class);
    
    SearchRequest searchRequest = new SearchRequest();
    searchRequest.setAttributes(Collections.emptySet());
    searchRequest.setExcludedAttributes(Collections.emptySet());

    when(baseResourceImpl.find(searchRequest)).thenReturn(Response.ok().build());
    
    when(baseResourceImpl.query(null, null, null, null, null, null, null)).thenCallRealMethod();
    
    // when
    Response response = baseResourceImpl.query(null, null, null, null, null, null, null);
    
    // then
    verify(baseResourceImpl, times(1)).find(searchRequest);
    assertNotNull(response);
    assertEquals(response.getStatus(), Status.OK.getStatusCode());
  }
  
  @Test
  public void testCreate_ErrorIfBothAttributesAndExcludedAttributesExist() throws ScimException, ResourceException, PhoneNumberParseException {
    // given
    @SuppressWarnings("unchecked")
    BaseResourceTypeResourceImpl<ScimUser> baseResourceImpl = mock(BaseResourceTypeResourceImpl.class);
    
    ScimUser scimUser = getScimUser();
    
    when(baseResourceImpl.create(scimUser, includedAttributeList, excludedAttributeList)).thenCallRealMethod();
    
    // when
    ScimException exception = assertThrows(ScimException.class, () -> baseResourceImpl.create(scimUser, includedAttributeList, excludedAttributeList));

    // then
    assertEquals(exception.getStatus(), Status.BAD_REQUEST);
    assertThat(exception.getError().getDetail(), is("Cannot include both attributes and excluded attributes in a single request"));
  }
  
  @Test
  public void testFind_ErrorIfBothAttributesAndExcludedAttributesExist() throws ScimException, ResourceException {
    // given
    @SuppressWarnings("rawtypes")
    BaseResourceTypeResourceImpl baseResourceImpl = mock(BaseResourceTypeResourceImpl.class);
    
    SearchRequest searchRequest = new SearchRequest();
    searchRequest.setAttributes(includedAttributeList.getAttributeReferences());
    searchRequest.setExcludedAttributes(excludedAttributeList.getAttributeReferences());

    when(baseResourceImpl.find(searchRequest)).thenCallRealMethod();
    
    // when
    ScimException exception = assertThrows(ScimException.class, () -> baseResourceImpl.find(searchRequest));

    // then
    assertEquals(exception.getStatus(), Status.BAD_REQUEST);
    assertThat(exception.getError().getDetail(), is("Cannot include both attributes and excluded attributes in a single request"));
  }
  
  @Test
  public void testUpdate_ErrorIfBothAttributesAndExcludedAttributesExist() throws ScimException, ResourceException, PhoneNumberParseException {
    // given
    @SuppressWarnings("unchecked")
    BaseResourceTypeResourceImpl<ScimUser> baseResourceImpl = mock(BaseResourceTypeResourceImpl.class);
    
    ScimUser scimUser = getScimUser();
    
    when(baseResourceImpl.update(scimUser, "1", includedAttributeList, excludedAttributeList)).thenCallRealMethod();
    
    // when
    ScimException exception = assertThrows(ScimException.class, () -> baseResourceImpl.update(scimUser, "1", includedAttributeList, excludedAttributeList));

    // then
    assertEquals(exception.getStatus(), Status.BAD_REQUEST);
    assertThat(exception.getError().getDetail(), is("Cannot include both attributes and excluded attributes in a single request"));
  }
  
  @Test
  public void testPatch_ErrorIfBothAttributesAndExcludedAttributesExist() throws Exception {
    // given
    @SuppressWarnings("unchecked")
    BaseResourceTypeResourceImpl<ScimUser> baseResourceImpl = mock(BaseResourceTypeResourceImpl.class);
    
    PatchRequest patchRequest = new PatchRequest();
    
    when(baseResourceImpl.patch(patchRequest, "1", includedAttributeList, excludedAttributeList)).thenCallRealMethod();
    
    // when
    ScimException exception = assertThrows(ScimException.class, () -> baseResourceImpl.patch(patchRequest, "1", includedAttributeList, excludedAttributeList));

    // then
    assertEquals(exception.getStatus(), Status.BAD_REQUEST);
    assertThat(exception.getError().getDetail(), is("Cannot include both attributes and excluded attributes in a single request"));
  }

  @Test
  public void repositoryNotImplemented() throws ScimException {
    // given
    @SuppressWarnings("rawtypes")
    BaseResourceTypeResourceImpl baseResourceImpl = mock(BaseResourceTypeResourceImpl.class);
    when(baseResourceImpl.getRepository()).thenReturn(null);
    when(baseResourceImpl.getRepositoryInternal()).thenCallRealMethod();

    // when
    ScimException exception = assertThrows(ScimException.class, baseResourceImpl::getRepositoryInternal);

    // then
    assertEquals(exception.getStatus(), Status.NOT_IMPLEMENTED);
    assertThat(exception.getError().getDetail(), is("Provider not defined"));
  }

  // ---------------------------------------------------------------------------
  // filterMaxResults clamping tests
  // ---------------------------------------------------------------------------

  /** Builds a UserResourceImpl with the given ceiling and a mock repository. */
  @SuppressWarnings("unchecked")
  private UserResourceImpl buildUserImplWithCeiling(int ceiling, Repository<ScimUser> userRepository) throws Exception {
    SchemaRegistry schemaRegistry = new SchemaRegistry();
    RepositoryRegistry repositoryRegistry = new RepositoryRegistry(schemaRegistry);
    when(userRepository.getExtensionList()).thenReturn(Collections.emptyList());
    repositoryRegistry.registerRepository(ScimUser.class, userRepository);

    ServerConfiguration config = new ServerConfiguration();
    config.setFilterMaxResults(ceiling);

    return new UserResourceImpl(schemaRegistry, repositoryRegistry, config);
  }

  /** Returns a FilterResponse with one dummy user and the given totalResults. */
  private FilterResponse<ScimUser> singleUserResponse(int totalResults) {
    ScimUser user = new ScimUser();
    user.setId("test-id");
    user.setUserName("test-user");
    return new FilterResponse<>(List.of(user), totalResults);
  }

  @Test
  @SuppressWarnings("unchecked")
  public void testFind_clampViaGET() throws Exception {
    // GET with count=200, ceiling=50 -> captured PageRequest.count == 50
    Repository<ScimUser> userRepository = mock(Repository.class);
    UserResourceImpl impl = buildUserImplWithCeiling(50, userRepository);

    ArgumentCaptor<ScimRequestContext> ctxCaptor = ArgumentCaptor.forClass(ScimRequestContext.class);
    when(userRepository.find(any(), ctxCaptor.capture())).thenReturn(singleUserResponse(1));

    SearchRequest searchRequest = new SearchRequest();
    searchRequest.setAttributes(Collections.emptySet());
    searchRequest.setExcludedAttributes(Collections.emptySet());
    searchRequest.setStartIndex(1);
    searchRequest.setCount(200);

    Response response = impl.find(searchRequest);

    assertThat(response.getStatus()).isEqualTo(Status.OK.getStatusCode());
    ScimRequestContext captured = ctxCaptor.getValue();
    assertThat(captured.getPageRequest())
      .isPresent()
      .get()
      .extracting(PageRequest::getCount)
      .isEqualTo(50);
  }

  @Test
  @SuppressWarnings("unchecked")
  public void testFind_clampViaSearchPost() throws Exception {
    // POST .search with count=200, ceiling=50 -> clamped
    Repository<ScimUser> userRepository = mock(Repository.class);
    UserResourceImpl impl = buildUserImplWithCeiling(50, userRepository);

    ArgumentCaptor<ScimRequestContext> ctxCaptor = ArgumentCaptor.forClass(ScimRequestContext.class);
    when(userRepository.find(any(), ctxCaptor.capture())).thenReturn(singleUserResponse(1));

    SearchRequest searchRequest = new SearchRequest();
    searchRequest.setAttributes(Collections.emptySet());
    searchRequest.setExcludedAttributes(Collections.emptySet());
    searchRequest.setCount(200);

    impl.find(searchRequest);

    PageRequest captured = ctxCaptor.getValue().getPageRequest().orElseThrow();
    assertThat(captured.getCount()).isEqualTo(50);
  }

  @Test
  @SuppressWarnings("unchecked")
  public void testFind_nonDefaultServerConfigRead() throws Exception {
    // count=200, ceiling=50 -> captured count==50
    Repository<ScimUser> userRepository = mock(Repository.class);
    UserResourceImpl impl = buildUserImplWithCeiling(50, userRepository);

    ArgumentCaptor<ScimRequestContext> ctxCaptor = ArgumentCaptor.forClass(ScimRequestContext.class);
    when(userRepository.find(any(), ctxCaptor.capture())).thenReturn(singleUserResponse(200));

    SearchRequest searchRequest = new SearchRequest();
    searchRequest.setAttributes(Collections.emptySet());
    searchRequest.setExcludedAttributes(Collections.emptySet());
    searchRequest.setCount(200);

    Response response = impl.find(searchRequest);

    assertThat(response.getStatus()).isEqualTo(Status.OK.getStatusCode());
    PageRequest captured = ctxCaptor.getValue().getPageRequest().orElseThrow();
    assertThat(captured.getCount()).isEqualTo(50);
  }

  @Test
  @SuppressWarnings("unchecked")
  public void testFind_countBelowLimitUnchanged() throws Exception {
    // count=10, ceiling=50 -> captured count==10 (unchanged)
    Repository<ScimUser> userRepository = mock(Repository.class);
    UserResourceImpl impl = buildUserImplWithCeiling(50, userRepository);

    ArgumentCaptor<ScimRequestContext> ctxCaptor = ArgumentCaptor.forClass(ScimRequestContext.class);
    when(userRepository.find(any(), ctxCaptor.capture())).thenReturn(singleUserResponse(10));

    SearchRequest searchRequest = new SearchRequest();
    searchRequest.setAttributes(Collections.emptySet());
    searchRequest.setExcludedAttributes(Collections.emptySet());
    searchRequest.setCount(10);

    impl.find(searchRequest);

    PageRequest captured = ctxCaptor.getValue().getPageRequest().orElseThrow();
    assertThat(captured.getCount()).isEqualTo(10);
  }

  @Test
  @SuppressWarnings("unchecked")
  public void testFind_nullCountClamped() throws Exception {
    // count=null (not specified), ceiling=50 -> captured count==50
    Repository<ScimUser> userRepository = mock(Repository.class);
    UserResourceImpl impl = buildUserImplWithCeiling(50, userRepository);

    ArgumentCaptor<ScimRequestContext> ctxCaptor = ArgumentCaptor.forClass(ScimRequestContext.class);
    when(userRepository.find(any(), ctxCaptor.capture())).thenReturn(singleUserResponse(0));

    SearchRequest searchRequest = new SearchRequest();
    searchRequest.setAttributes(Collections.emptySet());
    searchRequest.setExcludedAttributes(Collections.emptySet());
    // count deliberately not set (null)

    impl.find(searchRequest);

    PageRequest captured = ctxCaptor.getValue().getPageRequest().orElseThrow();
    assertThat(captured.getCount()).isEqualTo(50);
  }

  @Test
  @SuppressWarnings("unchecked")
  public void testFind_zeroCountPreserved() throws Exception {
    // count=0 (RFC 7644: return no resources, only totalResults) must NOT be clamped
    Repository<ScimUser> userRepository = mock(Repository.class);
    UserResourceImpl impl = buildUserImplWithCeiling(50, userRepository);

    ArgumentCaptor<ScimRequestContext> ctxCaptor = ArgumentCaptor.forClass(ScimRequestContext.class);
    when(userRepository.find(any(), ctxCaptor.capture())).thenReturn(singleUserResponse(0));

    SearchRequest searchRequest = new SearchRequest();
    searchRequest.setAttributes(Collections.emptySet());
    searchRequest.setExcludedAttributes(Collections.emptySet());
    searchRequest.setCount(0);

    impl.find(searchRequest);

    PageRequest captured = ctxCaptor.getValue().getPageRequest().orElseThrow();
    assertThat(captured.getCount()).isEqualTo(0);
  }

  @Test
  @SuppressWarnings("unchecked")
  public void testFind_ceilingZeroDisablesClamp() throws Exception {
    // filterMaxResults=0 means "disabled" — any count must pass through unchanged
    Repository<ScimUser> userRepository = mock(Repository.class);
    UserResourceImpl impl = buildUserImplWithCeiling(0, userRepository);

    ArgumentCaptor<ScimRequestContext> ctxCaptor = ArgumentCaptor.forClass(ScimRequestContext.class);
    when(userRepository.find(any(), ctxCaptor.capture())).thenReturn(singleUserResponse(200));

    SearchRequest searchRequest = new SearchRequest();
    searchRequest.setAttributes(Collections.emptySet());
    searchRequest.setExcludedAttributes(Collections.emptySet());
    searchRequest.setCount(200);

    impl.find(searchRequest);

    PageRequest captured = ctxCaptor.getValue().getPageRequest().orElseThrow();
    assertThat(captured.getCount()).isEqualTo(200);
  }

  @Test
  @SuppressWarnings("unchecked")
  public void testFind_negativeCountClamped() throws Exception {
    // count=-1 is invalid; must be normalized to the ceiling (50), not passed through
    Repository<ScimUser> userRepository = mock(Repository.class);
    UserResourceImpl impl = buildUserImplWithCeiling(50, userRepository);

    ArgumentCaptor<ScimRequestContext> ctxCaptor = ArgumentCaptor.forClass(ScimRequestContext.class);
    when(userRepository.find(any(), ctxCaptor.capture())).thenReturn(singleUserResponse(0));

    SearchRequest searchRequest = new SearchRequest();
    searchRequest.setAttributes(Collections.emptySet());
    searchRequest.setExcludedAttributes(Collections.emptySet());
    searchRequest.setCount(-1);

    impl.find(searchRequest);

    PageRequest captured = ctxCaptor.getValue().getPageRequest().orElseThrow();
    assertThat(captured.getCount()).isEqualTo(50);
  }

  @Test
  @SuppressWarnings("unchecked")
  public void testFind_zeroCountReportsTotalResults() throws Exception {
    // count=0 returns no resources, but totalResults must still be the number of matches
    Repository<ScimUser> userRepository = mock(Repository.class);
    UserResourceImpl impl = buildUserImplWithCeiling(50, userRepository);
    when(userRepository.find(any(), any())).thenReturn(new FilterResponse<>(List.of(), 5));

    SearchRequest searchRequest = new SearchRequest();
    searchRequest.setAttributes(Collections.emptySet());
    searchRequest.setExcludedAttributes(Collections.emptySet());
    searchRequest.setCount(0);

    Response response = impl.find(searchRequest);

    // Resources is required when totalResults is non-zero; startIndex/itemsPerPage describe the empty page
    assertThat(response.getStatus()).isEqualTo(Status.OK.getStatusCode());
    ListResponse<ScimUser> listResponse = (ListResponse<ScimUser>) response.getEntity();
    assertThat(listResponse.getTotalResults()).isEqualTo(5);
    assertThat(listResponse.getResources()).isEmpty();
    assertThat(listResponse.getItemsPerPage()).isZero();
    assertThat(listResponse.getStartIndex()).isEqualTo(1);
  }

  @Test
  @SuppressWarnings("unchecked")
  public void testFind_emptyPageReportsTotalResults() throws Exception {
    // a startIndex past the last match returns an empty page, but totalResults is unchanged
    Repository<ScimUser> userRepository = mock(Repository.class);
    UserResourceImpl impl = buildUserImplWithCeiling(50, userRepository);
    when(userRepository.find(any(), any())).thenReturn(new FilterResponse<>(List.of(), 5));

    SearchRequest searchRequest = new SearchRequest();
    searchRequest.setAttributes(Collections.emptySet());
    searchRequest.setExcludedAttributes(Collections.emptySet());
    searchRequest.setStartIndex(11);
    searchRequest.setCount(10);

    Response response = impl.find(searchRequest);

    assertThat(response.getStatus()).isEqualTo(Status.OK.getStatusCode());
    ListResponse<ScimUser> listResponse = (ListResponse<ScimUser>) response.getEntity();
    assertThat(listResponse.getTotalResults()).isEqualTo(5);
    assertThat(listResponse.getResources()).isEmpty();
    assertThat(listResponse.getItemsPerPage()).isZero();
    assertThat(listResponse.getStartIndex()).isEqualTo(11);
  }

  @Test
  @SuppressWarnings("unchecked")
  public void testFind_noMatchesReturnsOnlyZeroTotalResults() throws Exception {
    // no matches: unchanged behavior, totalResults=0 and no Resources/startIndex/itemsPerPage
    Repository<ScimUser> userRepository = mock(Repository.class);
    UserResourceImpl impl = buildUserImplWithCeiling(50, userRepository);
    when(userRepository.find(any(), any())).thenReturn(new FilterResponse<>(List.of(), 0));

    SearchRequest searchRequest = new SearchRequest();
    searchRequest.setAttributes(Collections.emptySet());
    searchRequest.setExcludedAttributes(Collections.emptySet());
    searchRequest.setCount(10);

    Response response = impl.find(searchRequest);

    assertThat(response.getStatus()).isEqualTo(Status.OK.getStatusCode());
    ListResponse<ScimUser> listResponse = (ListResponse<ScimUser>) response.getEntity();
    assertThat(listResponse.getTotalResults()).isZero();
    assertThat(listResponse.getResources()).isNull();
    assertThat(listResponse.getItemsPerPage()).isNull();
    assertThat(listResponse.getStartIndex()).isNull();
  }

  @Test
  @SuppressWarnings("unchecked")
  public void testFind_nullFilterResponseReportsZeroTotalResults() throws Exception {
    // a repository that returns null still yields an empty ListResponse with totalResults=0
    Repository<ScimUser> userRepository = mock(Repository.class);
    UserResourceImpl impl = buildUserImplWithCeiling(50, userRepository);
    when(userRepository.find(any(), any())).thenReturn(null);

    SearchRequest searchRequest = new SearchRequest();
    searchRequest.setAttributes(Collections.emptySet());
    searchRequest.setExcludedAttributes(Collections.emptySet());

    Response response = impl.find(searchRequest);

    assertThat(response.getStatus()).isEqualTo(Status.OK.getStatusCode());
    ListResponse<ScimUser> listResponse = (ListResponse<ScimUser>) response.getEntity();
    assertThat(listResponse.getTotalResults()).isZero();
    assertThat(listResponse.getResources()).isNull();
    assertThat(listResponse.getItemsPerPage()).isNull();
  }

  private ScimUser getScimUser() throws PhoneNumberParseException {
    ScimUser user = new ScimUser();

    user.setActive(true);
    user.setId("1");
    user.setExternalId("e1");
    user.setUserName("jed1");
    user.setActive(true);
    user.setNickName("Jonny");
    user.setPassword("secret");
    user.setPreferredLanguage("English");
    user.setProfileUrl("http://example.com/Users/JohnDoe");
    user.setUserName("jed1");
    user.setDisplayName("John Doe");

    Name name = new Name();
    name.setHonorificPrefix("Mr.");
    name.setGivenName("John");
    name.setMiddleName("E");
    name.setFamilyName("Doe");
    name.setHonorificSuffix("Jr.");
    name.setFormatted("Mr. John E. Doe Jr.");
    user.setName(name);

    List<Address> addresses = new ArrayList<>();
    Address address = new Address();
    address.setStreetAddress("123 Main St.");
    address.setLocality("State College");
    address.setRegion("PA");
    address.setPostalCode("16801");
    address.setCountry("USA");
    address.setType("home");
    address.setPrimary(true);
    address.setDisplay("123 Main St. State College, PA 16801");
    address.setFormatted("123 Main St. State College, PA 16801");

    addresses.add(address);

    address = new Address();
    address.setStreetAddress("456 Main St.");
    address.setLocality("State College");
    address.setRegion("PA");
    address.setPostalCode("16801");
    address.setCountry("USA");
    address.setType("work");
    address.setPrimary(false);
    address.setDisplay("456 Main St. State College, PA 16801");
    address.setFormatted("456 Main St. State College, PA 16801");

    addresses.add(address);
    user.setAddresses(addresses);

    List<PhoneNumber> phoneNumbers = new ArrayList<>();
    PhoneNumber phoneNumber = new LocalPhoneNumberBuilder().subscriberNumber("123-456-7890").countryCode("+1").build();
    phoneNumber.setDisplay("123-456-7890");
    phoneNumber.setPrimary(true);
    phoneNumber.setType("home");

    phoneNumbers.add(phoneNumber);

    phoneNumber = new GlobalPhoneNumberBuilder().globalNumber("1-800-555-1234").build();
    phoneNumber.setDisplay("1-800-555-1234");
    phoneNumber.setPrimary(false);
    phoneNumber.setType("work");

    phoneNumbers.add(phoneNumber);
    user.setPhoneNumbers(phoneNumbers);

    EnterpriseExtension enterpriseEntension = new EnterpriseExtension();
    enterpriseEntension.setCostCenter("CC-123");
    enterpriseEntension.setDepartment("DEPT-xyz");
    enterpriseEntension.setDivision("DIV-1");
    enterpriseEntension.setEmployeeNumber("1234567890");
    Manager manager = new Manager();
    manager.setDisplayName("Bob Smith");
    manager.setValue("0987654321");
    enterpriseEntension.setManager(manager);
    enterpriseEntension.setOrganization("ORG-X");
    
    user.addExtension(enterpriseEntension);
    
    ExampleObjectExtension exampleObjectExtension = new ExampleObjectExtension();
    exampleObjectExtension.setValueAlways("always");
    exampleObjectExtension.setValueDefault("default");
    exampleObjectExtension.setValueNever("never");
    exampleObjectExtension.setValueRequest("request");
    ComplexObject valueComplex = new ComplexObject();
    valueComplex.setDisplayName("ValueComplex");
    valueComplex.setValue("Value");
    exampleObjectExtension.setValueComplex(valueComplex);
    
    user.addExtension(exampleObjectExtension);
    
    return user;
  }
}
