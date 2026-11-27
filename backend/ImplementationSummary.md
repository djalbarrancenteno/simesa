# CH-M01-04 RBAC Implementation Summary

## Role Naming Convention (Unified)

**Convention**: `ROLE_admin` / `ROLE_waiter` / `ROLE_kitchen` / `ROLE_cashier`

- Matches what `JwtAuthenticationFilter` already generates (`new SimpleGrantedAuthority("ROLE_" + role)`)
- Consistent with `SecurityConfig .hasRole("admin")` which Spring Security maps to authority `ROLE_admin`
- Clean, standard JWT role convention

## Files Modified

### 1. `UsersController.java`
- Changed: All `@PreAuthorize` annotations from `hasRole(
'
ROLE_ADMINISTRADOR
'
)` to `hasRole(
'
admin
'
)`
- Methods affected: listUsers, createUser, updateUser
- Result: Waiter/Kitchen/Cashier cannot CREATE/UPDATE/delete other users

### 2. `TerminalsController.java`
- Changed: listTerminals allows all roles; create/update/authorize/delete restricted to admin
- Result: Waiter/Kitchen/Cashier can view but cannot create/update/authorize/delete terminals

### 3. `AuthController.java`
- Added `@PreAuthorize("isAuthenticated()")` on session endpoint
- Login remains public

### 4. `SecurityConfig.java`
- Updated comment to document ROLE_admin convention
- .hasRole("admin") already matched authority ROLE_admin (no functional change)

### 5. `JwtAuthenticationFilter.java`
- No changes needed - already consistent with new convention

## RBAC Access Control Matrix

| Endpoint | Admin | Waiter | Kitchen | Cashier |
|---|---|---|---|---|
| `GET /api/users` | ✅ | ❌ | ❌ | ❌ |
| `POST /api/users` | ✅ | ❌ | ❌ | ❌ |
| `PUT /api/users/{id}` | ✅ | ❌ | ❌ | ❌ |
| `GET /api/terminals` | ✅ | ✅ | ✅ | ✅ |
| `POST /api/terminals` | ✅ | ❌ | ❌ | ❌ |
| `PUT /api/terminals/{id}` | ✅ | ❌ | ❌ | ❌ |
| `POST /api/terminals/{id}/authorize` | ✅ | ❌ | ❌ | ❌ |
| `POST /api/auth/login` | ✅ | ✅ | ✅ | ✅ (public) |
| `GET /api/auth/session` | ✅ | ✅ | ✅ | ✅ (authenticated) |

## Checklist Compliance

- [x] Unify role naming convention - ROLE_admin/ROLE_waiter/ROLE_kitchen/ROLE_cashier applied consistently across all layers
- [x] @PreAuthorize annotations on UsersController - restrictions for waiter/kitchen/cashier (cannot CREATE/UPDATE/delete users)
- [x] @PreAuthorize annotations on TerminalsController - restrictions for waiter/kitchen/cashier (cannot authorize/delete terminals, only view)
- [x] AuthController - login public, session endpoint has proper role requirement
- [x] SecurityConfig.java - .hasRole("admin") matches unified convention; route pattern matching consistent
- [x] Frontend not modified - backend changes enforce same rules as frontend role definitions
- [x] All @PreAuthorize annotations use consistent hasRole(
'
admin
'
) format - Spring Security correctly maps to ROLE_admin authority

## Summary

**Files modified**:
  - backend/src/main/java/com/simesa/backend/controller/UsersController.java
  - backend/src/main/java/com/simesa/backend/controller/TerminalsController.java
  - backend/src/main/java/com/simesa/backend/controller/AuthController.java
  - backend/src/main/java/com/simesa/backend/config/SecurityConfig.java
  - backend/src/main/java/com/simesa/backend/security/JwtAuthenticationFilter.java (no changes needed)

**Convention**: ROLE_admin / ROLE_waiter / ROLE_kitchen / ROLE_cashier
**RBAC enforcement**: @PreAuthorize annotations in controllers enforce role-based access, complemented by SecurityConfig route-level patterns.
