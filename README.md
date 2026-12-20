# Campus Portal

A role-based academic portal for students, teachers, and administrators. Built with Spring Boot and PostgreSQL as an educational portfolio project.

[![Live Demo](https://img.shields.io/badge/Live_Demo-Open_Portal-426B96?style=for-the-badge)](https://campus-portal-2vog.onrender.com/)

[![Java 17](https://img.shields.io/badge/Java-17-ED8B00?style=flat-square)](https://adoptium.net/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.5.16-6DB33F?style=flat-square)](https://spring.io/projects/spring-boot)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-336791?style=flat-square)](https://www.postgresql.org/)
[![Docker](https://img.shields.io/badge/Docker-2496ED?style=flat-square)](https://www.docker.com/)
[![Render](https://img.shields.io/badge/Render-Deploy-46E3B7?style=flat-square)](https://render.com/)

**Live Demo:** [https://campus-portal-2vog.onrender.com/](https://campus-portal-2vog.onrender.com/)

The public version is a demonstration with synthetic data. Render Free may spin down after inactivity, so the first visit can take around a minute to load.

## About the Project

Campus Portal brings academic workflows into one interface. Campus Technologies and Ala Horizon University are fictional concepts created for this project. Names, records, and screenshots use synthetic data.

## Key Features

| Role | Workflows |
| --- | --- |
| Student | View schedules, grades, attendance, contract payments, assignments and notifications; enroll in available courses. |
| Teacher | View assigned courses and rosters, record attendance and grades, and manage assignments and feedback. |
| Administrator | Manage academic catalogs, students, teachers, groups, offerings and enrollments; review financial and audit records. |

The portal also includes calendar export, configurable provisional GPA calculations, and Campus AI. File uploads and downloads are disabled in the Render demo configuration.

Campus AI supports a local assistant and optional server-side Gemini integration. External requests require user consent and are subject to request limits and fallback handling. Gemini availability in the public demo is not guaranteed.

## Technology Stack

| Layer | Technology |
| --- | --- |
| Backend | Java 17, Spring Boot 3.5, Spring MVC, Spring Security |
| Database | PostgreSQL, JDBC, Flyway, HikariCP |
| Frontend | HTML, CSS, JavaScript |
| Delivery | Maven Wrapper, Docker, Docker Compose, GitHub Actions, Render |
| Testing | JUnit, MockMvc, Playwright |

## Security

Spring Security provides role-based access control, session authentication, and CSRF protection. The application checks access to individual academic records. The Render profile uses secure session cookies, separate runtime and migration database identities, and disabled file uploads.

Keep database credentials and Gemini keys in environment variables or a secret store. The project is intended for synthetic demonstrations. It has not been validated for real student data. The current Spring Framework version matches three advisories whose affected rendering paths were not found in the application. Review the [dependency security notes](docs/DEPENDENCY_AUDIT_PLATFORM.md) and [Render setup guide](docs/RENDER_DEMO.md) before deployment.

## User Interface

The interface supports light and dark themes and Russian, English, and Kyrgyz. The screenshots below show the three role dashboards with synthetic data.

| Student | Teacher | Administrator |
| --- | --- | --- |
| ![Student dashboard](docs/screenshots/STUDENT-light.png) | ![Teacher dashboard](docs/screenshots/TEACHER-light.png) | ![Administrator dashboard](docs/screenshots/ADMIN-light.png) |

[Student dark](docs/screenshots/STUDENT-dark.png) / [Teacher dark](docs/screenshots/TEACHER-dark.png) / [Administrator dark](docs/screenshots/ADMIN-dark.png) / [About Us](docs/screenshots/ABOUT-light.png)

## Run Locally

Requirements are Java 17, PostgreSQL, and the included Maven Wrapper. Docker Compose is an optional isolated demo environment.

Create a dedicated local demo database and role. Enter a unique password when prompted.

~~~sh
createuser --pwprompt campus_demo_local
createdb --owner=campus_demo_local campus_portal_demo
~~~

These commands use the default local PostgreSQL connection settings. Add the appropriate connection options for your installation. Never point the demo at an institutional database.

On Windows, set the demo database password in the current PowerShell session using a secure prompt.

~~~powershell
$env:CAMPUS_DEMO_DB_PASSWORD = [System.Net.NetworkCredential]::new("", (Read-Host "Demo database password" -AsSecureString)).Password
./run-demo.ps1 -Build -Background
~~~

Open [http://127.0.0.1:8080](http://127.0.0.1:8080). Stop or restart the server with:

~~~powershell
./run-demo.ps1 -Stop
./run-demo.ps1 -Background
~~~

Alternatively, set `DB_PASSWORD` securely in the environment and run `docker compose up --build`. Compose starts its own PostgreSQL container. Make sure its ports are available. Stop it with `docker compose down`.

For optional local Gemini access, set `GEMINI_API_KEY` securely in the process environment and `GEMINI_ENABLED=true` before starting the server. `GEMINI_MODEL` and `GEMINI_DAILY_BUDGET` can also be configured. Never commit keys. Enable external requests in the chat only when appropriate.

## Verification

Run `./mvnw verify` on Unix or `.\mvnw.cmd verify` on Windows with Java 17. PostgreSQL and Playwright scenarios require the isolated `campus_portal_test` database, Node.js, Playwright, and Microsoft Edge. See the [test plan](docs/TEST_PLAN.md).

## Project Status

The core academic workflows, role dashboards, localization, and optional assistant integration are implemented. The public Render deployment is for demonstration only. Free hosting has resource and availability limits. See the [Render guide](docs/RENDER_DEMO.md) for configuration and limitations.
