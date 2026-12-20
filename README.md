# Campus Portal

A role-based academic portal for students, teachers, and administrators. Run the demo locally with its synthetic PostgreSQL fixtures.

## Features

- Course offerings, enrollment, term schedules, attendance and calendar export
- Weighted grades, grade history and a configurable provisional GPA
- Assignment drafts, publication, submissions, feedback and notifications
- Contract payments, academic organization management and audited administrative changes

## Architecture

Java 17, Spring Boot, PostgreSQL, Flyway, and a JavaScript frontend. Spring Security enforces roles and resource ownership at API boundaries. The application and migrations can use separate database identities. The local demo and clean schemas have independent migration directories.

| Student | Teacher | Administrator |
| --- | --- | --- |
| ![Student dashboard](docs/screenshots/STUDENT-light.png) | ![Teacher dashboard](docs/screenshots/TEACHER-light.png) | ![Administrator dashboard](docs/screenshots/ADMIN-light.png) |

## Run locally

Install Docker with Compose, copy .env.example to .env, and set a dedicated demo DB_PASSWORD. Run:

```sh
docker compose up --build
```

Open http://127.0.0.1:8080. The demo accounts are student `261201 / Campus123!`, teacher `teacher.elena / Teach123!`, and admin `admin / Admin123!`. These credentials are for a loopback demo only. On Windows with the dedicated local PostgreSQL demo database provisioned, use `run-demo.ps1 -Background`.

## Verify

Run `mvn verify` or the Maven Wrapper if present. The PostgreSQL and Playwright scenarios require the isolated campus_portal_test database, Node.js, Playwright, and Microsoft Edge. See [Test plan](docs/TEST_PLAN.md). The demo database is separate from automated tests.

## Security and deployment

Production uploads stay disabled pending antivirus integration. Keep database dumps, credentials and student records outside Git and the build context. Review the [security policy](SECURITY.md), [database grants](docs/DATABASE.md), and [deployment and rollback guide](docs/DEPLOYMENT.md). Public demo and real-data release have separate acceptance criteria.
