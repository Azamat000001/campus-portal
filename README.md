# Campus Portal

Campus Portal is an educational demonstration of a role-based academic portal for students, teachers, and administrators. Campus Technologies, Ala Horizon University, users, academic records and financial records are fictional. Screenshots use synthetic data.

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

Requirements are Java 17, PostgreSQL and the Maven Wrapper included in the repository. Docker Compose is an optional isolated demo environment.

For a local PostgreSQL installation, create a dedicated demo database and role. Use a unique password and enter it interactively.

```sh
createuser --pwprompt campus_demo_local
createdb --owner=campus_demo_local campus_portal_demo
```

These commands use the default local PostgreSQL connection settings. Add `-h`, `-p` or `-U` as needed for your installation. Never point the demo at an existing institutional database.

On Windows, set `CAMPUS_DEMO_DB_PASSWORD` in the current PowerShell session using a secure prompt, then run

```powershell
$env:CAMPUS_DEMO_DB_PASSWORD = [System.Net.NetworkCredential]::new("", (Read-Host "Demo database password" -AsSecureString)).Password
./run-demo.ps1 -Build -Background
./run-demo.ps1 -Stop
```

Open http://127.0.0.1:8080. The script uses the demo profile and the dedicated demo database on localhost:5432. Use `./run-demo.ps1 -Background` to restart. Demo accounts are for local demonstration only.

Alternatively, set `DB_PASSWORD` securely in the environment or in an untracked `.env` file and run `docker compose up --build`. Compose starts its own PostgreSQL container and binds ports to loopback. Check that ports 5432 and 8080 are free. Stop it with `docker compose down`. The database volume persists until explicitly removed.

## Verify

Run `./mvnw verify` on Unix or `.\mvnw.cmd verify` on Windows with Java 17. The PostgreSQL and Playwright scenarios require the isolated campus_portal_test database, Node.js, Playwright, and Microsoft Edge. See [Test plan](docs/TEST_PLAN.md). The demo database is separate from automated tests.

## Security and deployment

For the isolated Render Free demonstration, follow the [Render setup guide](docs/RENDER_DEMO.md). It includes database role setup, environment variables, security limitations and verification steps.

This project has not been validated for real student data or production deployment. The current Spring Framework version matches advisories for [escaped errors](https://spring.io/security/cve-2026-59281/), [SSE fragments](https://spring.io/security/cve-2026-47890/) and [XsltView](https://spring.io/security/cve-2026-47884/). The reviewed application does not use the affected rendering paths. Reassess advisories before any deployment and follow the [dependency review](docs/DEPENDENCY_AUDIT_PLATFORM.md).

Demo credentials and fixtures are for isolated demonstrations. Keep secrets outside Git. Production use requires separate database roles, HTTPS, secure secret management, backups and a deployment-specific security review. File uploads remain disabled in production.

Production uploads stay disabled pending antivirus integration. Keep database dumps, credentials and student records outside Git and the build context. Review the [security policy](SECURITY.md), [database grants](docs/DATABASE.md), and [deployment and rollback guide](docs/DEPLOYMENT.md). Public demo and real-data release have separate acceptance criteria.

## Campus AI

The portal defaults to Local Assistant. Signed-in users can ask about their own portal records. Grade and payment summaries use the authenticated student ID, and schedules use existing server-side role checks.

To enable general tutoring, set GEMINI_ENABLED=true and GEMINI_API_KEY in the backend process environment. Use a Google AI Studio key supplied through your secret store. GEMINI_MODEL defaults to gemini-3.5-flash-lite. GEMINI_DAILY_BUDGET defaults to 100 attempts per process per UTC day. Leave GEMINI_ENABLED=false to disable external calls. With Docker Compose, provide these settings through an ignored .env or the shell environment. Avoid printing the resolved Compose configuration when using a real key.

Users explicitly enable external requests in the chat. Use only anonymized educational prompts. The backend sends the prompt and at most two preceding Gemini turns. It never includes database records, account identifiers, local answers, tools, or privileged actions in the request. The input filter blocks common sensitive patterns and identity strings from the current account, but free-form text can still contain unrecognized personal information. Keep external mode disabled when this is unsuitable for your data policies.

The service limits incoming messages to 1,200 characters and six requests per account per minute, with at most three simultaneous provider requests per instance and one per conversation. Results are limited to 768 output tokens and 4,000 displayed characters. Conversation context is kept in session memory and expires after inactivity or is removed via Clear. Counters reset on restart. Use a provider quota as an independent ceiling for multi-instance deployments.

Each reply identifies Gemini AI, Local Assistant or Fallback Mode. Fallback replies show a fixed diagnostic reason. Provider safety blocks are shown without retrying with another model. Diagnostics contain reason codes only. Only a limited Markdown subset is rendered, with HTML displayed as text. Automated tests use mocked responses and require no key.

For a local Windows demo, stop the running server and set the variables in the same PowerShell session used to start it. Enter the key at the secure prompt. Do not paste it into chat or save it in Git.

```powershell
./run-demo.ps1 -Stop
$secret = Read-Host "Gemini API key" -AsSecureString
$env:GEMINI_API_KEY = [System.Net.NetworkCredential]::new("", $secret).Password
$env:GEMINI_ENABLED = "true"
$env:GEMINI_MODEL = "gemini-3.5-flash-lite"
./run-demo.ps1 -Background
Remove-Item Env:GEMINI_API_KEY
$secret.Dispose()
```

The Java process inherits these variables when started. The key remains in that process until it stops. Enable external requests in the chat for a general educational question. Check Google AI Studio project access and quota if the reply reports an error. No paid plan is required by the application.

[Gemini model documentation](https://ai.google.dev/gemini-api/docs/models/gemini-3.5-flash-lite)

## Interface languages

Campus Portal supports Russian (default), English and Kyrgyz. Use the globe selector on sign-in, About Us or the portal header. The selection is stored in the browser and sent to the backend through Accept-Language. Language changes update the current page without a full reload.

The frontend dictionary lives in static/translations.js and the language manager in static/i18n.js. Spring uses MessageSource bundles in src/main/resources/messages*.properties. Interface text is translated locally. Names, course titles, user comments and uploaded content remain unchanged. Campus AI uses the selected language by default and keeps personal academic requests local.

Run the dictionary check with node scripts/check-i18n.cjs. The browser test scripts/i18n-test.cjs requires Playwright, Edge and the local demo server on port 8080. Gemini calls are mocked or disabled during testing.
