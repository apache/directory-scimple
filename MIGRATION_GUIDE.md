# Migration Guide

## Migrating from `1.0.0-M1` to `1.0.0`

This guide covers the breaking changes to the `org.apache.directory.scim.core.repository.Repository` interface and how to update your implementations.

> [!CAUTION]
> The `Repository` interface has **breaking changes** that require updates to all implementations.

---

## Summary of Changes

The `Repository` interface has been refactored to use `ScimRequestContext` instead of passing individual parameters. This consolidates request metadata (included/excluded attributes, pagination, sorting, and ETags) into a single context object.

### Key Changes

1. **Package Change**: `ScimRequestContext` moved from `org.apache.directory.scim.spec` to `org.apache.directory.scim.core.repository`
2. **ETag Handling**: ETag information is now accessed via `ScimRequestContext.getETag()` instead of being a separate method parameter
3. **Simplified Signatures**: All methods now use `ScimRequestContext` to consolidate request metadata

### Method Signature Changes

| Method | Old Signature (1.0.0-M1) | New Signature (1.0.0) |
|--------|--------------------------|----------------------|
| `create` | `create(T)` | `create(T, ScimRequestContext)` |
| `get` | `get(String)` | `get(String, ScimRequestContext)` |
| `find` | `find(Filter, PageRequest, SortRequest)` | `find(Filter, ScimRequestContext)` |
| `update` | `update(String, String, T, Set<AttributeReference>, Set<AttributeReference>)` | `update(String, T, ScimRequestContext)` |
| `patch` | `patch(String, String, List<PatchOperation>, Set<AttributeReference>, Set<AttributeReference>)` | `patch(String, List<PatchOperation>, ScimRequestContext)` |

---

## New Classes

### `org.apache.directory.scim.core.repository.ETag`

A new `ETag` class has been added to represent HTTP ETags for optimistic concurrency control:

```java
import org.apache.directory.scim.core.repository.ETag;

// ETag is used for versioning and optimistic concurrency
// The constructor takes a value and a boolean indicating if it's a weak ETag
ETag etag = new ETag("abc123", false);  // Strong ETag
ETag weakEtag = new ETag("abc123", true); // Weak ETag

// Useful methods
etag.getValue();   // Returns the ETag value
etag.isWeak();     // Returns true if this is a weak ETag
```

---

## Migration Steps

### Step 1: Update Imports

Update the import for `ScimRequestContext` - the package has changed:

**Before (1.0.0-M1):**
```java
import org.apache.directory.scim.spec.ScimRequestContext;
```

**After (1.0.0):**
```java
import org.apache.directory.scim.core.repository.ScimRequestContext;
```

Also, the ETag import is no longer needed as a separate parameter (ETags are accessed via `ScimRequestContext`):

```java
// No longer needed as a method parameter, but still available via ScimRequestContext
import org.apache.directory.scim.core.repository.ETag;
```

### Step 2: Update Method Signatures

#### `create` Method

**Before (1.0.0-M1):**
```java
@Override
public ScimUser create(ScimUser resource) throws ResourceException {
    // implementation
}
```

**After (1.0.0):**
```java
@Override
public ScimUser create(ScimUser resource, ScimRequestContext requestContext) throws ResourceException {
    // implementation - requestContext available if needed for attribute filtering
}
```

#### `get` Method

**Before (1.0.0-M1):**
```java
@Override
public ScimUser get(String id) throws ResourceException {
  // implementation
}
```

**After (1.0.0):**
```java
@Override
public ScimUser get(String id, ScimRequestContext requestContext) throws ResourceException {
  // implementation - requestContext available if needed for attribute filtering
}
```

#### `find` Method

**Before (1.0.0-M1):**
```java
@Override
public FilterResponse<ScimUser> find(Filter filter, PageRequest pageRequest, SortRequest sortRequest) throws ResourceException {
    long count = pageRequest != null ? pageRequest.getCount() : users.size();
    long startIndex = pageRequest != null ? pageRequest.getStartIndex() - 1 : 0;
    // ...
}
```

**After (1.0.0):**
```java
@Override
public FilterResponse<ScimUser> find(Filter filter, ScimRequestContext requestContext) throws ResourceException {
    long count = requestContext.getPageRequest().map(PageRequest::getCount).orElse(users.size());
    long startIndex = requestContext.getPageRequest().map(PageRequest::getStartIndex).map(it -> it - 1).orElse(0);
    // ...
}
```

#### `update` Method

**Before (1.0.0-M1):**
```java
@Override
public ScimUser update(String id, String version, ScimUser resource, 
                       Set<AttributeReference> includedAttributes, 
                       Set<AttributeReference> excludedAttributes) throws ResourceException {
    // version was a String for ETag
    // implementation
}
```

**After (1.0.0):**
```java
@Override
public ScimUser update(String id, ScimUser resource, 
                       ScimRequestContext requestContext) throws ResourceException {
    // ETag is now accessed via requestContext.getETag()
    // includedAttributes/excludedAttributes are also in requestContext
    // implementation
}
```

#### `patch` Method

**Before (1.0.0-M1):**
```java
@Override
public ScimUser patch(String id, String version, List<PatchOperation> patchOperations,
                      Set<AttributeReference> includedAttributes,
                      Set<AttributeReference> excludedAttributes) throws ResourceException {
    // version was a String for ETag
    // implementation
}
```

**After (1.0.0):**
```java
@Override
public ScimUser patch(String id, List<PatchOperation> patchOperations,
                      ScimRequestContext requestContext) throws ResourceException {
    // ETag is now accessed via requestContext.getETag()
    // includedAttributes/excludedAttributes are also in requestContext
    // implementation
}
```

---

## Additional Notes

### Java Version Requirement

The minimum JDK version has changed from **JDK 11** to **JDK 17**.

### Dates

Dates are now read and written by their Java type. A SCIM `dateTime` must have a date and a time, and may have an offset ([RFC 7643 section 2.3.5](https://www.rfc-editor.org/rfc/rfc7643#section-2.3.5)).

| Java type | JSON | When reading |
|-----------|------|--------------|
| `Instant`, `Date` | `2011-05-13T04:42:34Z` | Must have an offset |
| `OffsetDateTime` | `2011-05-13T06:42:34+02:00` | Must have an offset, which is kept |
| `LocalDateTime` | `2011-05-13T04:42:34` | Must not have an offset |
| `LocalDate` | `1985-04-12T00:00:00` | Must not have an offset, and must be midnight |

Extension attributes can use any of these types without an adapter. An `@XmlJavaTypeAdapter` on an attribute still takes priority.

#### `Meta` Uses `Instant`

`Meta.created` and `Meta.lastModified` are now `Instant` instead of `LocalDateTime`. They were written in the server's local time with no offset, so a client could not tell which moment they meant. They are now written in UTC.

```java
// Before
meta.setLastModified(LocalDateTime.now());

// After
meta.setLastModified(Instant.now());
```

When reading `Meta`, a date with no offset, as older SCIMple versions wrote it, is read as UTC. If the older server was not running in UTC, the date is off by that server's offset.

#### Other Changes

- `Date` attributes are now a `dateTime` string. They were written as a number of milliseconds, which is not valid SCIM. Numbers are no longer read either, so upgrade clients and servers together, and convert any stored JSON.
- The year must be from `0000` to `9999`. Use no value, instead of `Instant.MAX`, for a date that never comes.
- A badly formatted value in a request body or a patch, e.g. a date with a missing offset, or `"yes"` for a boolean, now returns a `400` with `invalidValue`. It was a `500`.
- `LocalTime` attributes are now a `string` in the schema, because a `dateTime` must have a date. They are written in ISO 8601 format, e.g. `12:30:00`, and no longer need an adapter.
- `FilterBuilder` writes dates in the forms above, and also accepts `Instant` and `OffsetDateTime`. Use the same type as the attribute, e.g. an `Instant` for `meta.lastModified`. A class that implements `FilterBuilder` must add the new methods.
- `LocalDateTimeAdapter` and `Iso8601DateTimeAdapter` are removed, remove the annotation from attributes that use them.
- `AttributeComparisonExpression.toDateString()` and `toDateTimeString()` are removed, use `ScimDateTimes.format()`.

### Using ScimRequestContext

The `ScimRequestContext` provides access to all request metadata:

| Method | Description |
|--------|-------------|
| `getIncludedAttributes()` | Attributes that should be included in the response |
| `getExcludedAttributes()` | Attributes that should be excluded from the response |
| `getPageRequest()` | Pagination information (returns `Optional<PageRequest>`) |
| `getSortRequest()` | Sorting information |
| `getETag()` | ETag(s) from the `If-Match` header for optimistic concurrency |

### ETag Handling

ETags are now accessed via `ScimRequestContext.getETag()` instead of being a separate method parameter. This returns a `Set<ETag>` which aligns with the HTTP `If-Match` header semantics (which can contain multiple ETags).

If you need to implement optimistic locking with ETags:

```java
@Override
public ScimUser update(String id, ScimUser resource, 
                       ScimRequestContext requestContext) throws ResourceException {
    ScimUser existing = store.get(id);
    if (existing == null) {
        throw new ResourceNotFoundException(id);
    }
    
    // Optional: Check ETag for optimistic concurrency
    Set<ETag> etags = requestContext.getETag();
    if (etags != null && !etags.isEmpty()) {
        String currentVersion = existing.getMeta().getVersion();
        boolean matches = etags.stream()
            .anyMatch(etag -> etag.getValue().equals(currentVersion));
        if (!matches) {
            throw new PreconditionFailedException("ETag mismatch");
        }
    }
    
    store.save(resource);
    return resource;
}
```

---

## Need Help?

If you encounter issues during migration, please:
1. Check the [Apache Directory SCIMple documentation](https://directory.apache.org/scimple/)
2. Open an issue on the [GitHub repository](https://github.com/apache/directory-scimple)
