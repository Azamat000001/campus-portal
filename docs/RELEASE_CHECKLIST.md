# Release checklist

- [x] English README, screenshots, security reporting, hosting guide, and local instructions.
- [x] Maven Wrapper 3.9.11, Maven verify on Windows, GitHub Actions workflow, JavaScript syntax and Compose configuration.
- [x] Flyway upgrade on campus_portal_test, Edge regression, light and dark themes, six viewport widths and restore rehearsal.
- [x] Content-based search of all reachable project revisions before this cycle for common key, token and dump patterns. Known local demo passwords remain in fixtures and tests.
- [ ] Confirm provenance of all names, email addresses, and screenshots before making Git history public.
- [ ] Verify CI and Docker build on the target platform. A Docker engine was unavailable locally.
- [ ] Complete dependency vulnerability scan and review results. Verify full production startup and Flyway with separate minimally privileged LOGIN roles and SCRAM. Separate loopback login smoke test and transactional grant regression passed.
- [ ] Verify HTTPS, cookie and proxy behavior, first-admin provisioning, accessibility, additional browsers and performance in staging.
- [ ] Provision a separate synthetic-only database and credentials for public demo. Complete rollout and rollback rehearsal.
- [ ] Before real student data, approve retention rules, academic history match evidence and official GPA policy. Keep production file uploads disabled until an antivirus integration is verified.

Publishing, deployment and paid services require owner approval.

## Beta pre-publication audit

- [x] Maven Wrapper verify. All 82 tests passed with the installed JDK 27 targeting Java 17.
- [x] Local demo health UP. No demo database updates in this cycle.
- [x] All reachable revisions searched for common private key, token, password-in-URL and dump markers. Known demo passwords remain. Pattern search is not proof of absence for arbitrary secrets.
- [x] Six current screenshots inspected directly. 25 other historical PNGs reviewed in thumbnails. Matching fixture names do not establish that the underlying identities are fictional.
- [ ] Document provenance of named fixtures and historical screenshots before publication of the existing history.
- [ ] Triage and remediate dependency advisories and rerun verify and the scan.
- [ ] Verify GitHub Actions and the Docker build. Compose configuration validates locally, but Docker Engine is unavailable.
- [ ] Confirm visibility, owner, license and authorization. GitHub CLI was not found. GitHub authentication was not verified.

OSV querybatch checked 98 resolved project Maven coordinates, including transitive and test dependencies. It flagged 8 packages and 24 advisory matches. These are version matches, not a finding that every advisory applies to this application. Build plugins and base images were outside this scan.

| Maven package | Version | Scope | Advisory IDs |
|---|---|---|---|
| org.apache.logging.log4j:log4j-api | 2.24.3 | compile | GHSA-qv9r-c865-cp47 |
| org.apache.tomcat.embed:tomcat-embed-core | 10.1.55 | compile | GHSA-5v3h-fjv2-54fg, GHSA-9xv2-5v5q-p794, GHSA-f525-44xv-f2qj, GHSA-gcx9-497g-6cp6, GHSA-h3x4-894j-xpx5, GHSA-h792-v28v-ppgr, GHSA-mqg3-r7h5-24x4 |
| org.springframework:spring-web | 6.2.19 | compile | GHSA-549f-4rpc-3rw9 |
| org.springframework:spring-webmvc | 6.2.19 | compile | GHSA-j9f9-w8pj-32f8, GHSA-pc63-qcmh-9cmg |
| org.postgresql:postgresql | 42.7.11 | runtime | GHSA-j92g-9f8w-j867 |
| com.fasterxml.jackson.core:jackson-databind | 2.21.4 | compile | GHSA-5gvw-p9qm-jgwh, GHSA-5jmj-h7xm-6q6v, GHSA-cxp5-3px4-pw24, GHSA-gx83-3vf8-gh7j, GHSA-mhm7-754m-9p8w, GHSA-q4xh-88c3-wmh7, GHSA-vvgp-rfg2-7rr6, GHSA-wjgm-6hv5-3cvf, GHSA-wv8q-qhhj-9h54 |
| com.fasterxml.jackson.core:jackson-core | 2.21.4 | compile | GHSA-7hhh-6rmp-j9qf, GHSA-p6pp-m3f8-5c89 |
| org.apache.commons:commons-lang3 | 3.17.0 | compile | GHSA-j288-q9x7-2f5v |

## Updated dependency verification

OSV scanned 99 resolved coordinates after the update. The original 24 findings fell to 3. The scanner continues to report them and exits nonzero when findings remain.

| Family | Before | After | Original findings remaining |
|---|---|---|---|
| Embedded Tomcat | 10.1.55 | 10.1.63 | 0 / 7 |
| Jackson Core and Databind | 2.21.4 | 2.21.10 | 0 / 11 |
| Commons Lang | 3.17.0 | 3.20.0 | 0 / 1 |
| Log4j API | 2.24.3 | 2.26.1 | 0 / 1 |
| PostgreSQL JDBC | 42.7.11 | 42.7.15 | 0 / 1 |
| Spring Web and Web MVC | 6.2.19 | 6.2.19 | 3 / 3 |

The Spring Boot baseline is 3.5.16. See DEPENDENCY_AUDIT_PLATFORM.md and DEPENDENCY_AUDIT_JSON.md for the individual findings. A published repository remains gated on data provenance and the decision on Spring support. See SYNTHETIC_DATA.md for the replacement and history options.

Temurin 17.0.21.1: Maven Wrapper verify passed 82/82. PostgreSQL test schemas, Flyway, Edge regression, both restore rehearsals and runtime grants passed. The public release is still gated.
