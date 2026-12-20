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
