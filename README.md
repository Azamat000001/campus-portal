# Campus Portal

[![Java 17](https://img.shields.io/badge/Java-17-ED8B00?style=flat-square)](https://adoptium.net/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.5.16-6DB33F?style=flat-square)](https://spring.io/projects/spring-boot)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-336791?style=flat-square)](https://www.postgresql.org/)
[![Docker](https://img.shields.io/badge/Docker-2496ED?style=flat-square)](https://www.docker.com/)
[![Render](https://img.shields.io/badge/Render-Deploy-46E3B7?style=flat-square)](https://render.com/)

## Live Demo

[![Open Campus Portal](https://img.shields.io/badge/Live_Demo-Open_Portal-426B96?style=for-the-badge)](https://campus-portal-2vog.onrender.com/)

- **Demo:** [https://campus-portal-2vog.onrender.com/](https://campus-portal-2vog.onrender.com/)
- **GitHub:** [https://github.com/Azamat000001/campus-portal](https://github.com/Azamat000001/campus-portal)

The public version uses an isolated demonstration database with synthetic records. Render Free can spin down after inactivity; a cold start may take about a minute. Do not enter real personal data.

## About the Project

Campus Portal is an educational academic management application for a fictional university. It brings schedules, grades, attendance, assignments and contract payments into a role-based web interface. Campus Technologies and Ala Horizon University are fictional concepts.

The backend exposes REST endpoints using Spring MVC and JDBC. A JavaScript frontend consumes these endpoints. Flyway manages the PostgreSQL schema.

## Key Features

- Academic catalogs, semesters, course offerings and enrollments
- Weekly schedules, class changes, substitutions and iCalendar export
- Attendance, weighted grades, grade history and provisional configurable GPA
- Assignments, feedback, notifications and contract payment history
- Administrative management and audit records
- Campus AI with a local assistant and optional server-side Gemini integration
- Light and dark themes with Russian, English and Kyrgyz interface languages

The Render profile disables file uploads and downloads. Gemini requires operator configuration and user consent; its activation in the public demo is not assumed.

## User Roles

| Role | Main workflows |
| --- | --- |
| Student | View personal schedules, grades, attendance, payments, assignments and notifications. |
| Teacher | View assigned courses and rosters, record attendance and grades, and manage assignment feedback where enabled. |
| Administrator | Manage students, teachers, groups, catalogs, offerings and schedules; review finances and audit history. |

## Technology Stack

| Layer | Technology |
| --- | --- |
| Backend | Java 17, Spring Boot 3.5.16, Spring MVC, Spring Security |
| Persistence | PostgreSQL, Spring JDBC / JdbcTemplate, HikariCP, Flyway |
| Frontend | HTML, CSS, JavaScript |
| Build and delivery | Maven, Maven Wrapper, Docker, Docker Compose, GitHub Actions, Render |
| Testing | JUnit, MockMvc, Playwright |

## System Architecture

```mermaid
flowchart LR
    UI[Browser: HTML, CSS, JavaScript] --> SEC[Spring Security filters]
    SEC --> CTRL[Spring MVC controllers]
    CTRL --> SVC[Service layer]
    SVC --> REPO[Repository interfaces]
    REPO --> JDBC[JDBC implementations / JdbcTemplate]
    JDBC --> PG[(PostgreSQL)]
    FW[Flyway migrations] --> PG
    SVC --> AI[Local Assistant / optional Gemini]
```

Controllers handle HTTP requests and responses. Services implement academic workflows and transactional operations. Core services use repository interfaces backed by JDBC implementations. Audit and notification infrastructure also use JdbcTemplate directly. Flyway runs versioned migrations against the database at startup.

## Object-Oriented Programming Principles

| Concept | Implementation |
| --- | --- |
| Encapsulation | Records such as `Student` expose defined components and behavior such as `getDebt()`. Records expose defined state. `OfferingRoster` defensively copies its relationship lists. |
| Inheritance | `AccountStatusFilter` extends Spring's `OncePerRequestFilter`. The project does not use a custom domain inheritance hierarchy. |
| Polymorphism | `PortalUserDetails` implements Spring Security's `UserDetails`; `AccountService` implements `UserDetailsService`. |
| Abstraction | Services such as `ScheduleService` and `OfferingService` expose workflow methods that hide SQL details from their callers. |
| Inversion of Control | Spring creates and wires `@Service`, `@Component` and `@Configuration` beans. |
| Dependency Injection | `OfferingController` receives `OfferingService` and `GpaService` from Spring. |
| Constructor Injection | `ScheduleService` receives `ScheduleRepository`, `AuditService` and `NotificationService` in its constructor. |
| Separation of Concerns | `ScheduleController` handles HTTP, while `ScheduleService` handles scheduling rules and delegates persistence to `ScheduleRepository`. |
| Repository Pattern | `ScheduleRepository` and `JdbcScheduleRepository` separate scheduling SQL from service rules; the same pattern is used for accounts, payments and academic workflows. |
| Service Layer | `GradeWorkflowService` coordinates grade changes, audit and notifications. |
| MVC | `PortalController` and other REST controllers handle requests; records such as `Student` carry response data, and static JavaScript renders the UI. |
| CRUD | `AdminManagementService` and `ScheduleService` create and update records and support logical deletion through deactivation. |
| One-to-Many | `OfferingRoster` contains enrollments, each containing assessments. `student_groups` also has many `students` through `student_group_id`. |
| Many-to-Many | `OfferingRoster.Enrollment` links a student reference and an offering reference. The database uses `offering_enrollments` for the same association. |
| Exception Handling | `ApiExceptionHandler` maps validation and status exceptions to the existing message envelope. Project exceptions include `ResourceNotFoundException`, `ValidationException`, `BusinessRuleException` and `ConflictException`. |
| Input Validation | Request records use Jakarta Validation annotations such as `@NotBlank`, `@Positive` and `@Valid`, for example in `AdminManagementController`. |

## Database Design and Entity Relationships

The following diagram shows selected relations. Legacy course-level enrollments and grades remain separate from offering-level records.

```mermaid
erDiagram
    FACULTIES ||--o{ DEPARTMENTS : contains
    DEPARTMENTS ||--o{ ACADEMIC_PROGRAMS : contains
    ACADEMIC_PROGRAMS o|--o{ STUDENT_GROUPS : linked_to
    STUDENT_GROUPS ||--o{ STUDENTS : contains
    ACADEMIC_YEARS ||--o{ SEMESTERS : contains
    SEMESTERS ||--o{ COURSE_OFFERINGS : includes
    COURSES ||--o{ COURSE_OFFERINGS : offered_as
    TEACHERS ||--o{ COURSE_OFFERINGS : teaches
    STUDENT_GROUPS ||--o{ COURSE_OFFERINGS : assigned_to
    COURSE_OFFERINGS ||--o{ OFFERING_ENROLLMENTS : has
    STUDENTS ||--o{ OFFERING_ENROLLMENTS : joins
    OFFERING_ENROLLMENTS ||--o{ OFFERING_GRADES : receives
    COURSE_OFFERINGS o|--o{ SCHEDULE : schedules
    SCHEDULE ||--o{ SCHEDULE_OVERRIDES : changes
    COURSES ||--o{ ASSIGNMENTS : has
    ASSIGNMENTS ||--o{ ASSIGNMENT_SUBMISSIONS : receives
    STUDENTS ||--o{ ASSIGNMENT_SUBMISSIONS : submits
    STUDENTS ||--o{ CONTRACT_PAYMENTS : pays
    STUDENTS o|--o| USER_ACCOUNTS : student_identity
    TEACHERS o|--o| USER_ACCOUNTS : teacher_identity
```

Flyway runs versioned SQL migrations in `src/main/resources/db/clean` for clean schemas and `db/migration` for the local demo profile. The application enables Flyway and sets `spring.sql.init.mode=never`. The [academic schema snapshot](docs/schema.sql) is for manual reference or installation into an empty database only. It is never initialized automatically and does not replace Flyway. Migration history and validation track applied changes.

## Project Structure

```text
src/main/java/ru/campus/portal/
  controller/     HTTP endpoints, security configuration and error handling
  service/        Academic workflows and integrations
  repository/     Interfaces and JDBC implementations
  exception/      Business and validation exceptions
  model/          Records and Spring Security identity model
  config/         Localization and message configuration
src/main/resources/
  application*.properties
  db/clean/       Clean-schema Flyway migrations
  db/migration/   Local demo Flyway migrations
  static/         Browser UI and assets
src/test/         Automated Java tests
scripts/          Browser and database verification scripts
docs/             Architecture, testing and deployment documentation
```

## API Endpoints

Paths below are declared by the Java controllers. Roles describe intended access; ownership checks also apply. Public mutation requests still require a CSRF token. Obtain it from `GET /api/auth/csrf` and send the returned header and cookie with unsafe requests. File operations marked local demo only are disabled in the Render profile.

| Method | Endpoint | Description | Required role |
| --- | --- | --- | --- |
| GET | `/api/admin/finance` | View contract totals and outstanding balances. | Admin |
| GET | `/api/admin/attendance/summary` | View attendance aggregates. | Admin |
| GET | `/api/admin/groups` | List student groups. | Admin |
| POST | `/api/admin/announcements` | Publish an announcement to an audience. | Admin |
| POST | `/api/admin/students` | Create a student and account. | Admin |
| PUT | `/api/admin/students/{id}` | Update student details. | Admin |
| PATCH | `/api/admin/students/{id}/enabled` | Enable or disable a student account. | Admin |
| PATCH | `/api/admin/students/{id}/group` | Move a student to a group. | Admin |
| POST | `/api/admin/teachers` | Create a teacher and account. | Admin |
| PUT | `/api/admin/teachers/{id}` | Update teacher details. | Admin |
| PATCH | `/api/admin/teachers/{id}/enabled` | Enable or disable a teacher account. | Admin |
| POST | `/api/admin/groups` | Create a student group. | Admin |
| PUT | `/api/admin/groups/{id}` | Update a student group. | Admin |
| PUT | `/api/admin/courses/{id}` | Update a course. | Admin |
| DELETE | `/api/admin/courses/{id}` | Deactivate a course. | Admin |
| GET | `/api/admin/courses/{id}/students` | List students associated with a course. | Admin |
| GET | `/api/assignments/capabilities` | Report assignment file availability. | Authenticated |
| GET | `/api/assignments` | List visible assignments. | Authenticated, scoped |
| POST | `/api/assignments` | Create an assignment. | Teacher, local demo only |
| PUT | `/api/assignments/{id}/publish` | Publish an assignment. | Teacher, local demo only |
| POST | `/api/assignments/{id}/submit` | Submit an assignment file. | Student, local demo only |
| GET | `/api/assignments/{id}/submissions` | List submissions for an assignment. | Teacher, assigned |
| PUT | `/api/assignments/submissions/{id}/grade` | Grade a submission. | Teacher, assigned |
| GET | `/api/assignments/{id}/material` | Download an accessible assignment material. | Student or Teacher, local demo only |
| GET | `/api/assignments/submissions/{id}/file` | Download an accessible submission. | Student or Teacher, local demo only |
| GET | `/api/attendance/teacher/courses` | List courses for attendance. | Teacher |
| GET | `/api/attendance/roster` | Get the roster for a dated class. | Teacher, assigned |
| PUT | `/api/attendance/batch` | Save attendance marks in a batch. | Teacher, assigned |
| GET | `/api/attendance/students/{studentId}/summary` | View a student's attendance summary. | Student (own) or Admin |
| GET | `/api/attendance/students/{studentId}/history` | View a student's attendance history. | Student (own) or Admin |
| GET | `/api/auth/csrf` | Get a CSRF token. | Public |
| POST | `/api/auth/login` | Authenticate and start a session. | Public |
| GET | `/api/auth/me` | Read the current account identity. | Authenticated |
| POST | `/api/auth/logout` | End the current session. | Authenticated |
| GET | `/api/schedule/week.ics` | Export the weekly schedule as iCalendar. | Student or Teacher |
| GET | `/api/admin/catalog` | Read the academic catalog. | Admin |
| PUT | `/api/admin/catalog/{kind}/{id}` | Update a catalog item. | Admin |
| PATCH | `/api/admin/catalog/courses/{id}` | Change course activation state. | Admin |
| GET | `/api/dashboard/student` | Read the student dashboard. | Student |
| GET | `/api/dashboard/teacher` | Read the teacher dashboard. | Teacher |
| GET | `/api/admin/history/students/{studentId}` | Review legacy grades for a student. | Admin |
| POST | `/api/admin/history/confirm` | Confirm an explicit historical grade mapping. | Admin |
| GET | `/api/notifications` | List the current account's notifications. | Authenticated |
| GET | `/api/notifications/unread-count` | Count unread notifications. | Authenticated |
| PATCH | `/api/notifications/{id}/read` | Mark a notification as read. | Authenticated, own |
| PATCH | `/api/notifications/read-all` | Mark all own notifications as read. | Authenticated |
| GET | `/api/notifications/audit` | Read recent audit entries. | Admin |
| GET | `/api/offerings/gpa` | Calculate the current student's provisional GPA. | Student |
| GET | `/api/offerings/{id}/history` | Read permitted offering grade history. | Admin or assigned Teacher or Student (own) |
| GET | `/api/offerings` | List visible course offerings. | Authenticated, scoped |
| POST | `/api/offerings` | Create a course offering. | Admin |
| POST | `/api/offerings/{id}/enrollments` | Enroll a student in an offering. | Admin |
| GET | `/api/offerings/{id}/roster` | Read the permitted offering roster. | Admin or assigned Teacher or Student (own) |
| PUT | `/api/offerings/{id}/grades` | Record an offering grade. | Teacher, assigned |
| GET | `/api/students/{id}/payments` | Read contract payment history. | Student (own) or Admin |
| POST | `/api/students/{id}/payments` | Record a contract payment. | Admin |
| GET | `/api/students` | List students. | Admin |
| GET | `/api/students/{id}` | Read a student profile. | Student (own) or Admin |
| GET | `/api/students/{id}/courses` | List a student's legacy course enrollments. | Student (own) or Admin |
| GET | `/api/students/{id}/schedule` | Read a student's schedule. | Student (own) or Admin |
| GET | `/api/students/{id}/grades` | Read a student's legacy grades. | Student (own) or Admin |
| GET | `/api/courses` | List courses. | Authenticated |
| POST | `/api/students/{studentId}/courses/{courseId}` | Enroll a student in a legacy course. | Student (own) or Admin |
| GET | `/api/teachers` | List teachers. | Admin |
| GET | `/api/grades` | List legacy grades within the permitted scope. | Teacher or Admin |
| POST | `/api/grades` | Record a legacy grade. | Teacher (assigned) or Admin |
| POST | `/api/courses` | Create a course. | Admin |
| GET | `/api/admin/summary` | Read administrative dashboard totals. | Admin |
| POST | `/api/admin/students/{id}/recovery` | Issue a student recovery token. | Admin |
| POST | `/api/auth/recovery` | Reset a password using a recovery token. | Public, recovery token |
| GET | `/api/schedule/week` | Read the weekly schedule. | Authenticated, scoped |
| POST | `/api/schedule` | Create a recurring schedule slot. | Admin |
| PUT | `/api/schedule/{id}` | Update a schedule slot. | Admin |
| DELETE | `/api/schedule/{id}` | Delete a schedule slot. | Admin |
| POST | `/api/schedule/{id}/overrides` | Cancel or move a dated class or assign a substitute. | Admin |
| GET | `/api/admin/structure` | Read faculties, departments and programs. | Admin |
| POST | `/api/admin/structure/faculties` | Create a faculty. | Admin |
| POST | `/api/admin/structure/departments` | Create a department. | Admin |
| POST | `/api/admin/structure/programs` | Create an academic program. | Admin |
| PUT | `/api/admin/structure/groups/{id}` | Link a group to a program. | Admin |
| POST | `/api/support/chat` | Ask Campus AI a question. | Authenticated |
| DELETE | `/api/support/chat` | Clear the session's assistant context. | Authenticated |
| GET | `/api/teacher/courses/{courseId}/students` | List students for an assigned legacy course. | Teacher, assigned |
| GET | `/api/admin/terms` | List academic years and semesters. | Admin |
| POST | `/api/admin/terms/years` | Create an academic year. | Admin |
| POST | `/api/admin/terms/semesters` | Create a semester. | Admin |

The public UI is served at `/` and `/about`. The platform health endpoint is `/actuator/health`. Other actuator endpoints are restricted or not exposed.

## Prerequisites

- Java 17 and Maven, or the included Maven Wrapper
- PostgreSQL for local execution
- Docker and Docker Compose if using the containerized demo
- Node.js, Playwright and Microsoft Edge for the browser test scenarios

## Installation and Configuration

Clone the [GitHub repository](https://github.com/Azamat000001/campus-portal) and enter the project directory.

Create a dedicated local demo database and role using your PostgreSQL administration tools. For a default local installation:

```sh
createuser --pwprompt campus_demo_local
createdb --owner=campus_demo_local campus_portal_demo
```

Enter a unique password at the prompt. Add the appropriate PostgreSQL connection options for your installation. Never use an institutional database.

Configuration is in `src/main/resources/application.properties` and profile-specific properties. Set `DB_URL` to the JDBC URL for the dedicated local database, without credentials, and set `DB_USERNAME` and `DB_PASSWORD` separately. The `demo` profile enables local fixtures. Keep secrets in the current process environment or a secret store.

## Build and Run Instructions

CI provisions isolated PostgreSQL databases for the four integration profiles and the admin report checks. See `scripts/prepare-ci-databases.sh` and `.github/workflows/ci.yml` for the required environment variables.

With Maven installed, run `mvn verify` to build and test, then `mvn spring-boot:run` to start the application after configuring the environment.

Windows PowerShell:

```powershell
$env:SPRING_PROFILES_ACTIVE = "demo"
$env:DB_URL = Read-Host "Local demo JDBC URL without credentials"
$env:DB_USERNAME = Read-Host "Local demo database role"
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new("", (Read-Host "Database password" -AsSecureString)).Password
.\mvnw.cmd verify
.\mvnw.cmd spring-boot:run
```

Linux / Bash:

```bash
export SPRING_PROFILES_ACTIVE=demo
read -r -p "Local demo JDBC URL without credentials: " DB_URL
read -r -p "Local demo database role: " DB_USERNAME
read -r -s -p "Database password: " DB_PASSWORD
echo
export DB_URL DB_USERNAME DB_PASSWORD
./mvnw verify
./mvnw spring-boot:run
```

Open [http://127.0.0.1:8080](http://127.0.0.1:8080). On Windows, the alternative `./run-demo.ps1 -Build -Background` uses `CAMPUS_DEMO_DB_PASSWORD` or `DB_PASSWORD` for the dedicated local demo database. Stop it with `./run-demo.ps1 -Stop`.

For an isolated container demo, set `DB_PASSWORD` securely and run `docker compose up --build`. Stop with `docker compose down`. Check that the required local ports are free.

For optional Gemini access, set `GEMINI_API_KEY` and `GEMINI_ENABLED=true` securely before starting. `GEMINI_MODEL` and `GEMINI_DAILY_BUDGET` are configurable. External requests require consent; do not send personal data. See the [test plan](docs/TEST_PLAN.md) and [Render guide](docs/RENDER_DEMO.md) for additional setup.

## Security

Spring Security uses session authentication, role checks, CSRF protection and BCrypt password hashing. Services check ownership for sensitive records. The Render profile uses secure cookies, separate migration and runtime database identities, and disables file uploads.

The project is intended for synthetic demonstrations. It has not been validated for real student data. The current Spring Framework version matches three advisories whose affected rendering paths were not found in the reviewed code. See the [dependency review](docs/DEPENDENCY_AUDIT_PLATFORM.md) and [security policy](SECURITY.md). Reassess dependencies before deployment.

## Screenshots

Synthetic local screenshots:

| Student | Teacher | Administrator |
| --- | --- | --- |
| ![Student dashboard](docs/screenshots/STUDENT-light.png) | ![Teacher dashboard](docs/screenshots/TEACHER-light.png) | ![Administrator dashboard](docs/screenshots/ADMIN-light.png) |

[Student dark](docs/screenshots/STUDENT-dark.png) / [Teacher dark](docs/screenshots/TEACHER-dark.png) / [Administrator dark](docs/screenshots/ADMIN-dark.png) / [About Us](docs/screenshots/ABOUT-light.png)

## Project Status

Core academic workflows, role dashboards, localization and optional assistant integration are implemented. The public deployment is a demonstration with free hosting limits. The project is not approved for real institutional data.

## Instructor Requirements Audit

This is a source-based assessment. PASS means the feature is present, PARTIAL means the implementation has limitations against the stated requirement, and FAIL means the requested artifact or pattern is absent. Paths in the evidence column are relative to `src/main/java/ru/campus/portal/` unless shown otherwise.

| Requirement | Status | Evidence |
| --- | --- | --- |
| Domain Modeling | PASS | `model/OfferingRoster.java` models offering enrollments and their assessments with immutable lists. Enrollment connects a student and an offering. |
| Repository Interfaces | PASS | `repository/StudentRepository.java` and `repository/JdbcStudentRepository.java` separate data access. |
| JdbcTemplate CRUD | PASS | `service/AdminManagementService.java`, `service/PortalService.java`, `service/ScheduleService.java`. Deletes are logical deactivations. |
| Service Layer | PASS | `service/ScheduleService.java`, `service/OfferingService.java`. |
| Custom Exceptions | PASS | `exception/` defines business exceptions handled by `controller/ApiExceptionHandler.java`. |
| Constructor Injection | PASS | `controller/OfferingController.java`, `service/ScheduleService.java`. |
| Clean Architecture | PARTIAL | Controllers, services and repository interfaces are separated. Some infrastructure services use JDBC directly and projections remain coupled to workflows. |
| Customer UI | PASS | `src/main/resources/static/index.html` and `src/main/resources/static/app.js` provide the student and teacher interfaces. |
| Admin Panel | PASS | `src/main/resources/static/app.js`, `src/main/resources/static/structure.js` and `controller/AdminManagementController.java`. |
| application.properties | PASS | `src/main/resources/application.properties` and profile-specific files. |
| schema.sql | PASS | `docs/schema.sql` is a manually applied snapshot of the clean Flyway schema. |
| README.md | PASS | This file documents setup, architecture, roles and API. |
| Endpoint List | PASS | The API table above is based on `controller/*Controller.java`. |

## Developer

GitHub: [Azamat000001](https://github.com/Azamat000001). Project repository: [Campus Portal](https://github.com/Azamat000001/campus-portal).
