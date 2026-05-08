# three-tier-architecture-springboot

A clean three-tier Spring Boot 3 + Hibernate + PostgreSQL scaffold.

## Architecture

```
Controller (REST API)
    └── Service (Business Logic)
            └── Repository (JPA / Hibernate)
                    └── PostgreSQL
```

## Project Structure

```
src/main/java/com/threetier/
├── ThreeTierApplication.java     ← Entry point
├── config/
│   └── GlobalExceptionHandler.java
├── controller/
│   └── UserController.java       ← GET/POST/PUT/DELETE /api/users
├── service/
│   ├── UserService.java          ← Interface
│   └── impl/UserServiceImpl.java ← Business logic
├── repository/
│   └── UserRepository.java       ← JpaRepository
├── model/
│   └── User.java                 ← @Entity mapped to 'users' table
└── dto/
    └── UserDTO.java              ← Request payload (no @Entity)
```

## Prerequisites

- Java 21+
- Maven 3.9+
- PostgreSQL running locally

## Database Setup

```sql
CREATE DATABASE threetier_db;
-- Update credentials in application.properties if needed
```

## Running

```bash
mvn spring-boot:run
```

App starts at **http://localhost:8080**

## API Endpoints

| Method | Endpoint         | Description       |
|--------|-----------------|-------------------|
| GET    | /api/users       | Get all users     |
| GET    | /api/users/{id}  | Get user by ID    |
| POST   | /api/users       | Create user       |
| PUT    | /api/users/{id}  | Update user       |
| DELETE | /api/users/{id}  | Delete user       |

### Example Request

```bash
curl -X POST http://localhost:8080/api/users \
  -H "Content-Type: application/json" \
  -d '{"name":"Alice","email":"alice@example.com"}'
```

## Running Tests

```bash
mvn test
```
