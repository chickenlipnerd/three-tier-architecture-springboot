# Three-Tier Architecture with Spring Boot & Hibernate
### A developer's guide to the code we built together

---

## Table of Contents

1. [The Big Picture — What Is Three-Tier Architecture?](#1-the-big-picture)
2. [How a Request Flows Through the App](#2-request-flow)
3. [Tier 1 — The Presentation Layer (Controllers)](#3-tier-1-controllers)
4. [Tier 2 — The Business Logic Layer (Services)](#4-tier-2-services)
5. [Tier 3 — The Data Layer (Repositories & Models)](#5-tier-3-data-layer)
6. [What Is Hibernate? What Is JPA?](#6-hibernate-and-jpa)
7. [What Is Spring Boot?](#7-spring-boot)
8. [Dependency Injection — The Core Spring Idea](#8-dependency-injection)
9. [Spring Security & JWT Authentication](#9-security-and-jwt)
10. [DTOs — Why We Don't Expose Models Directly](#10-dtos)
11. [The `application.properties` File Explained](#11-application-properties)
12. [The DataInitializer — Seed Data on Startup](#12-datainitializer)
13. [Swagger / OpenAPI Docs](#13-swagger)
14. [Java Constructs Cheat Sheet](#14-java-constructs)
15. [Project File Map](#15-project-file-map)

---

## 1. The Big Picture

**Three-tier architecture** is the most common way to structure a back-end web application. It separates concerns into three layers so each one can be changed independently:

```
┌─────────────────────────────────────────┐
│  TIER 1 — PRESENTATION                  │  ← HTTP, JSON, REST endpoints
│  Controller classes                     │
└──────────────────┬──────────────────────┘
                   │  calls
┌──────────────────▼──────────────────────┐
│  TIER 2 — BUSINESS LOGIC                │  ← Rules, validation, orchestration
│  Service classes                        │
└──────────────────┬──────────────────────┘
                   │  calls
┌──────────────────▼──────────────────────┐
│  TIER 3 — DATA / PERSISTENCE            │  ← SQL queries, database I/O
│  Repository interfaces + Model classes  │
└─────────────────────────────────────────┘
                   │  persisted to
            ┌──────▼──────┐
            │  PostgreSQL  │
            └─────────────┘
```

**Why does this matter?**
- You can swap PostgreSQL for MySQL by only touching Tier 3.
- You can change business rules without touching the API or database.
- You can add a mobile app front-end without changing anything in Tiers 2 or 3.

---

## 2. Request Flow

Here is the complete journey of a `POST /api/auth/login` request:

```
1. HTTP request arrives
        │
2. JwtAuthFilter (security filter chain)
   — checks if request has a Bearer token
   — skips auth for /api/auth/** (public routes)
        │
3. AuthController.login()   ← Tier 1
   — validates the request body (email, password)
   — delegates to AuthService
        │
4. AuthServiceImpl.login()  ← Tier 2
   — calls AuthenticationManager to verify credentials
   — calls JwtUtil to generate a signed token
   — returns AuthResponseDTO
        │
5. UserRepository / database ← Tier 3
   — Hibernate fetches User from PostgreSQL
        │
6. HTTP 200 + JSON response with JWT token
```

---

## 3. Tier 1 — Controllers

**File:** `src/main/java/com/threetier/controller/`

Controllers are the front door of your app. They:
- Receive HTTP requests
- Validate input
- Call a service
- Return an HTTP response

### `@RestController`
Tells Spring: "this class handles HTTP requests and returns JSON automatically."
Without this, you'd need `@ResponseBody` on every method.

```java
@RestController
@RequestMapping("/api/users")   // all methods here live under /api/users
public class UserController {
```

### `@RequestMapping` / `@GetMapping` / `@PostMapping`
Maps a URL + HTTP method to a Java method.

| Annotation | HTTP Method | Typical Use |
|---|---|---|
| `@GetMapping` | GET | Read data |
| `@PostMapping` | POST | Create data |
| `@PutMapping` | PUT | Replace/update data |
| `@DeleteMapping` | DELETE | Remove data |

```java
@GetMapping("/{id}")                        // GET /api/users/42
public ResponseEntity<User> getById(@PathVariable Long id) {
    return ResponseEntity.ok(userService.findById(id));
}
```

### `@PathVariable` and `@RequestBody`
- `@PathVariable` pulls a value out of the URL path: `/users/{id}` → `id`
- `@RequestBody` reads the JSON body of the request and turns it into a Java object

### `ResponseEntity<T>`
A wrapper that lets you control the HTTP status code along with the body:
```java
ResponseEntity.ok(data)              // 200
ResponseEntity.status(201).body(x)   // 201 Created
ResponseEntity.noContent().build()   // 204 No Content
```

### `@PreAuthorize`
Locks a whole controller or individual method to users with a specific role:
```java
@PreAuthorize("hasRole('ADMIN')")   // only ROLE_ADMIN can call any method here
```

---

## 4. Tier 2 — Services

**Files:** `src/main/java/com/threetier/service/`

Services contain the **business logic** — the rules of your application. They sit between controllers and repositories so neither layer needs to know the other exists.

### Interface + Implementation Pattern

We define a **Java interface** first:
```java
// UserService.java
public interface UserService {
    List<User> findAll();
    User findById(Long id);
    User create(UserDTO dto);
    // ...
}
```

Then a separate **implementation class**:
```java
// UserServiceImpl.java
@Service
public class UserServiceImpl implements UserService {
    @Override
    public User findById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("User not found: " + id));
    }
}
```

**Why separate them?** Because the controller depends on `UserService` (the interface), not `UserServiceImpl`. This means you could swap in a mock implementation for testing, or a different real implementation later, without changing any controller code.

### `@Service`
Registers this class with Spring's container. Spring creates one instance of it and injects it wherever it's needed.

### `@Transactional`
Wraps the method (or all methods in the class) in a database transaction.  
- If everything succeeds → **COMMIT** (changes saved)
- If an exception is thrown → **ROLLBACK** (changes cancelled)

```java
@Transactional                         // writes are wrapped in a transaction
public User create(UserDTO dto) { ... }

@Transactional(readOnly = true)        // optimizes SELECT-only operations
public List<User> findAll() { ... }
```

---

## 5. Tier 3 — The Data Layer

**Files:** `src/main/java/com/threetier/model/` and `src/main/java/com/threetier/repository/`

### Models — The Java Representation of a Database Table

```java
// User.java
@Entity                     // ← this class maps to a DB table
@Table(name = "users")      // ← the table is named "users"
public class User {

    @Id                                          // primary key
    @GeneratedValue(strategy = GenerationType.IDENTITY)  // auto-increment
    private Long id;

    @Column(nullable = false, unique = true)     // NOT NULL UNIQUE in SQL
    private String email;

    @ManyToMany(fetch = FetchType.EAGER)         // User has many Roles
    @JoinTable(
        name = "user_roles",                     // the join table in the DB
        joinColumns = @JoinColumn(name = "user_id"),
        inverseJoinColumns = @JoinColumn(name = "role_id")
    )
    private Set<Role> roles = new HashSet<>();
}
```

Hibernate reads these annotations and automatically creates the SQL schema.

### Repositories — The Java Interface to the Database

```java
// UserRepository.java
@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);   // Spring generates the SQL automatically!
    boolean existsByEmail(String email);
}
```

`JpaRepository<User, Long>` means:
- `User` = the entity type being managed
- `Long` = the type of the primary key

You get `findAll()`, `findById()`, `save()`, `deleteById()`, `count()` and more **for free** — no SQL needed.

The custom method `findByEmail(String email)` is also auto-generated by Spring Data JPA — it reads the method name and writes the SQL for you.

---

## 6. Hibernate and JPA

### JPA (Java Persistence API)
JPA is a **specification** (a set of rules and annotations) that defines how Java objects map to database tables. It's not a library — it's a standard. Think of it as the blueprint.

Key JPA annotations used in this project:

| Annotation | Meaning |
|---|---|
| `@Entity` | This class is a DB table |
| `@Table(name="...")` | Override the table name |
| `@Id` | This field is the primary key |
| `@GeneratedValue` | DB auto-generates the key (auto-increment) |
| `@Column(...)` | Override column constraints |
| `@ManyToMany` | A join table relationship |
| `@Enumerated(EnumType.STRING)` | Store enum as its string name, not a number |

### Hibernate
Hibernate is the most popular **implementation** of JPA. It's the engine doing the actual work — connecting to PostgreSQL, translating Java method calls into SQL, managing the session cache.

When you call `userRepository.save(user)`, Hibernate turns that into:
```sql
INSERT INTO users (name, email, password) VALUES (?, ?, ?)
```

When you call `userRepository.findByEmail("alice@threetier.com")`, Hibernate generates:
```sql
SELECT * FROM users WHERE email = 'alice@threetier.com'
```

### `spring.jpa.hibernate.ddl-auto=update`
This setting in `application.properties` tells Hibernate what to do with the schema on startup:

| Value | Behavior |
|---|---|
| `create` | Drop and recreate schema every time (destroys data!) |
| `create-drop` | Create on start, drop on stop |
| `update` | Add missing columns/tables, never removes |
| `validate` | Check schema matches models, fail if not |
| `none` | Do nothing (production default) |

We use `update` in development. **Never use `create` in production.**

---

## 7. Spring Boot

Spring Boot is a framework that makes building Java web apps fast by providing:

### Auto-Configuration
Spring Boot scans your dependencies and configures things automatically. You added `spring-boot-starter-data-jpa` to `pom.xml` and Spring Boot:
- Created a `DataSource` bean
- Set up Hibernate
- Configured Spring Data JPA repositories
- Made `@Transactional` work

You added `spring-boot-starter-security` and it:
- Locked all routes by default
- Created the `AuthenticationManager`
- Made `@PreAuthorize` and `hasRole()` work

### The Application Entry Point

```java
// ThreeTierApplication.java
@SpringBootApplication   // = @Configuration + @EnableAutoConfiguration + @ComponentScan
public class ThreeTierApplication {
    public static void main(String[] args) {
        SpringApplication.run(ThreeTierApplication.class, args);
        // ↑ Starts the embedded Tomcat server, scans for @Component classes,
        //   wires everything together, runs DataInitializer
    }
}
```

### `pom.xml` — Maven Build File
Maven is the build tool. `pom.xml` is where you declare:
- **Dependencies** — libraries your app needs (Spring Boot, Hibernate, jjwt, etc.)
- **Plugins** — tools for building and packaging (like the Spring Boot Maven plugin)
- **Java version** — we use Java 17

---

## 8. Dependency Injection

This is Spring's most important concept. Instead of classes creating their own dependencies with `new`, Spring **injects** them.

### Without DI (bad — tightly coupled):
```java
public class UserController {
    private UserService userService = new UserServiceImpl();  // hardcoded!
}
```

### With DI (Spring way — loosely coupled):
```java
public class UserController {
    private final UserService userService;

    public UserController(UserService userService) {  // Spring injects this
        this.userService = userService;
    }
}
```

Spring sees that `UserController` needs a `UserService`, finds the `@Service`-annotated `UserServiceImpl`, creates it (or reuses the one it already made), and passes it in.

**Key annotations that register classes with Spring:**

| Annotation | Meaning |
|---|---|
| `@Component` | Generic Spring-managed class |
| `@Service` | Business logic class (semantic alias for `@Component`) |
| `@Repository` | Data access class (also adds DB exception translation) |
| `@Controller` / `@RestController` | HTTP handler class |
| `@Configuration` | Contains `@Bean` factory methods |

`@Bean` is used in `@Configuration` classes to register objects that aren't your own classes:
```java
@Bean
public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();   // tells Spring: "when anyone needs a PasswordEncoder, give them this"
}
```

---

## 9. Security and JWT

### Spring Security Filter Chain
Every HTTP request passes through a chain of filters before reaching a controller. We added `JwtAuthFilter` to the front of that chain:

```
Request → JwtAuthFilter → UsernamePasswordAuthenticationFilter → ... → Controller
```

`JwtAuthFilter` does this on every request:
1. Read the `Authorization: Bearer <token>` header
2. Extract the username from the token
3. Load the user from the database
4. Validate the token (signature + expiry)
5. Set the user's identity in the security context so `@PreAuthorize` works

### JWT (JSON Web Token)
A JWT is a compact, signed string that proves who you are. Structure:

```
eyJhbGciOiJIUzI1NiJ9        ← Header (algorithm)
.eyJzdWIiOiJhZG1pbi4..      ← Payload (email, roles, expiry)
.SflKxwRJSMeKKF2QT4f..      ← Signature (HMAC-SHA256)
```

The server **signs** the token with a secret key (`jwt.secret`). When you send it back, the server **verifies** the signature — no database lookup needed for every request.

```java
// JwtUtil.java
public String generateToken(UserDetails userDetails) {
    return Jwts.builder()
        .subject(userDetails.getUsername())        // stores email
        .claim("roles", roles)                     // stores role list
        .expiration(new Date(now + jwtExpiration)) // expires in 24h
        .signWith(getSigningKey())                 // HMAC-SHA256 signature
        .compact();
}
```

### BCrypt Password Hashing
We **never** store plain text passwords. BCrypt is a one-way hashing algorithm:

```java
// Storing a password:
user.setPassword(passwordEncoder.encode("Admin@1234"));
// Stored in DB: "$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy"

// Verifying a password:
passwordEncoder.matches("Admin@1234", storedHash);  // returns true/false
```

BCrypt automatically salts each hash, so two users with the same password get different hashes.

### Role-Based Access Control (RBAC)
Roles are stored in the `roles` table and linked to users via the `user_roles` join table:

```
users           user_roles       roles
──────────      ──────────────   ──────────────
id              user_id ───┐     id
name            role_id ──┐│     name (ROLE_USER / ROLE_ADMIN)
email                    ││
                          └┘
```

`@PreAuthorize("hasRole('ADMIN')")` checks the roles in the JWT before allowing access.

---

## 10. DTOs

**DTO = Data Transfer Object**

A DTO is a simple class used to carry data between layers — specifically between the HTTP layer and the service layer. We use them to:
- Control exactly what fields the client can send
- Avoid accidentally exposing sensitive fields (like `password`)
- Validate input with annotations

```java
// UserDTO.java  — what the client sends when creating/updating a user
public class UserDTO {
    @NotBlank private String name;
    @Email @NotBlank private String email;
}

// User.java (model) — what Hibernate maps to the DB
// Has: id, name, email, password, roles
```

The controller accepts `UserDTO`, the service maps it to `User`, and the repository saves `User`. The `password` field in `User` is never exposed to the client.

---

## 11. `application.properties` Explained

```properties
# The port the embedded Tomcat server listens on
server.port=8080

# JDBC connection string to PostgreSQL
spring.datasource.url=jdbc:postgresql://localhost:5432/threetier_db

# Hibernate schema management — "update" adds missing tables/columns
spring.jpa.hibernate.ddl-auto=update

# Prints the generated SQL to the console (useful during development)
spring.jpa.show-sql=true

# The secret key used to sign JWT tokens — must be Base64-encoded, 256+ bits
jwt.secret=dGhpcy1pcy1hLXZlcnktbG9uZy1zZWNyZXQta2V5...

# JWT expiry in milliseconds — 86400000 = 24 hours
jwt.expiration=86400000
```

> ⚠️ **In production:** move `jwt.secret`, `spring.datasource.password`, and any credentials to environment variables or a secrets manager — never commit them to git.

---

## 12. DataInitializer

**File:** `src/main/java/com/threetier/config/DataInitializer.java`

`CommandLineRunner` is a Spring Boot interface. Any `@Bean` that implements it runs automatically after the application context is fully loaded — right after startup.

```java
@Bean
CommandLineRunner seedDatabase(RoleRepository roleRepo, UserRepository userRepo, ...) {
    return args -> {
        // This lambda runs on startup.
        // args = command-line arguments passed to the app (usually empty)

        // findByName() returns Optional<Role>
        // .orElseGet() runs the lambda only if the value is absent
        Role roleUser = roleRepo.findByName(ROLE_USER)
                .orElseGet(() -> roleRepo.save(new Role(ROLE_USER)));
    };
}
```

The `existsByEmail()` guard makes the whole thing **idempotent** — safe to run on every restart without creating duplicates.

---

## 13. Swagger / OpenAPI

**File:** `src/main/java/com/threetier/config/OpenApiConfig.java`

Swagger UI at `http://localhost:8080/swagger-ui.html` gives you an interactive web page to:
- Browse all endpoints
- See required request bodies and response shapes
- Click "Authorize 🔒", paste your JWT, and call live endpoints

Annotations used on controllers:

| Annotation | Purpose |
|---|---|
| `@Tag(name="Users")` | Groups endpoints under a label in Swagger |
| `@Operation(summary="...")` | Describes what a single endpoint does |
| `@ApiResponse(responseCode="200")` | Documents possible HTTP responses |
| `@SecurityRequirement(name="bearerAuth")` | Shows the 🔒 lock icon on the endpoint |

---

## 14. Java Constructs Cheat Sheet

| Construct | Example in this project | What it does |
|---|---|---|
| `interface` | `UserService`, `AuthService` | Defines a contract without implementation |
| `implements` | `UserServiceImpl implements UserService` | Fulfills the contract |
| `Optional<T>` | `userRepository.findByEmail(email)` | A container that may or may not hold a value — avoids NullPointerException |
| `.orElseThrow()` | `findById(...).orElseThrow(...)` | Unwrap Optional or throw if empty |
| `Set<T>` | `Set<Role> roles` | A collection with no duplicates |
| `enum` | `Role.RoleName` | A fixed set of named constants |
| `@Value("${prop}")` | `@Value("${jwt.secret}")` | Inject a value from `application.properties` |
| Lambda `args -> { ... }` | `CommandLineRunner` seed method | Anonymous function passed as an argument |
| `stream().map().collect()` | Role list in `AuthServiceImpl` | Transform a collection into another form |
| Constructor injection | All service/controller constructors | Pass dependencies in via constructor (preferred over field injection) |

---

## 15. Project File Map

```
src/main/java/com/threetier/
│
├── ThreeTierApplication.java          ← Entry point — starts everything
│
├── config/
│   ├── DataInitializer.java           ← Seeds DB with roles + users on startup
│   ├── GlobalExceptionHandler.java    ← Catches exceptions, returns clean JSON errors
│   ├── OpenApiConfig.java             ← Swagger UI configuration
│   └── SecurityConfig.java            ← JWT filter chain, route permissions, BCrypt bean
│
├── controller/                        ── TIER 1 (Presentation)
│   ├── AuthController.java            ← POST /api/auth/register  POST /api/auth/login
│   └── UserController.java            ← GET/POST/PUT/DELETE /api/users (admin only)
│
├── service/                           ── TIER 2 (Business Logic)
│   ├── AuthService.java               ← Interface
│   ├── UserService.java               ← Interface
│   └── impl/
│       ├── AuthServiceImpl.java       ← Registers users, issues JWTs
│       └── UserServiceImpl.java       ← CRUD operations with validation
│
├── repository/                        ── TIER 3 (Data Access)
│   ├── UserRepository.java            ← JPA repo for users table
│   └── RoleRepository.java            ← JPA repo for roles table
│
├── model/                             ── TIER 3 (Entities / DB mapping)
│   ├── User.java                      ← @Entity mapped to users table
│   └── Role.java                      ← @Entity mapped to roles table
│
├── dto/
│   ├── LoginDTO.java                  ← Request body: email + password
│   ├── RegisterDTO.java               ← Request body: name + email + password
│   ├── UserDTO.java                   ← Request body: name + email (no password)
│   └── AuthResponseDTO.java           ← Response: token + email + roles
│
└── security/
    ├── JwtAuthFilter.java             ← Reads Bearer token, validates, sets auth context
    ├── JwtUtil.java                   ← Generates and validates JWT tokens
    └── UserDetailsServiceImpl.java    ← Loads User from DB for Spring Security

src/main/resources/
└── application.properties            ← DB URL, JWT config, Hibernate settings
```

---

*Built with Spring Boot 3, Hibernate 6, Spring Security 6, jjwt, Springdoc OpenAPI, PostgreSQL, and Java 17.*
