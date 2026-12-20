# Platform dependency review

Scope covers the first 12 advisories from the 98-coordinate pre-release OSV scan. Severity is the GHSA label reported by OSV. Versions below are advisory-specific fixes. Applicability to deployed features remains unverified. No runtime tests or dependency changes were made in this review.

| Advisory | Scanned Maven artifact | Severity | Fixed versions | Impact area |
|---|---|---|---|---|
| [CVE-2026-49844](https://osv.dev/vulnerability/GHSA-qv9r-c865-cp47) | log4j-api 2.24.3 |Moderate|2.25.5 / 2.26.1|MapMessage JSON integrity|
| [CVE-2026-55956](https://osv.dev/vulnerability/GHSA-5v3h-fjv2-54fg) | tomcat-embed-core 10.1.55 |Moderate|10.1.56|Authorization|
| [CVE-2026-65905](https://osv.dev/vulnerability/GHSA-9xv2-5v5q-p794) | tomcat-embed-core 10.1.55 |Critical|10.1.58|DIGEST authentication|
| [CVE-2026-65637](https://osv.dev/vulnerability/GHSA-f525-44xv-f2qj) | tomcat-embed-core 10.1.55 |Critical|10.1.59|HTTP/2 and SNI validation|
| [CVE-2026-65182](https://osv.dev/vulnerability/GHSA-gcx9-497g-6cp6) | tomcat-embed-core 10.1.55 |Critical|10.1.58|Access control|
| [CVE-2026-68525](https://osv.dev/vulnerability/GHSA-h3x4-894j-xpx5) | tomcat-embed-core 10.1.55 |Critical|10.1.58|FORM authentication|
| [CVE-2026-53404](https://osv.dev/vulnerability/GHSA-h792-v28v-ppgr) | tomcat-embed-core 10.1.55 |High|10.1.56|Rewrite valve control flow|
| [CVE-2026-55276](https://osv.dev/vulnerability/GHSA-mqg3-r7h5-24x4) | tomcat-embed-core 10.1.55 |Critical|10.1.56|Container control flow|
| [CVE-2026-59281](https://osv.dev/vulnerability/GHSA-549f-4rpc-3rw9) | spring-web 6.2.19 |Moderate|6.2.20 / 7.0.9|EscapedErrors output encoding|
| [CVE-2026-47890](https://osv.dev/vulnerability/GHSA-j9f9-w8pj-32f8) | spring-webmvc 6.2.19 |Critical|6.2.20 / 7.0.9|SSE fragment integrity|
| [CVE-2026-47884](https://osv.dev/vulnerability/GHSA-pc63-qcmh-9cmg) | spring-webmvc 6.2.19 |Critical|6.2.20 / 7.0.9|XsltView path restrictions|
| [CVE-2026-54291](https://osv.dev/vulnerability/GHSA-j92g-9f8w-j867) | postgresql 42.7.11 |High|42.7.12|Authentication channel binding|

## Release decision

Keep release blocked pending remediation or a documented applicability decision for each finding. For these advisories, align all embedded Tomcat modules on at least 10.1.59, pgJDBC on at least 42.7.12 and Log4j modules on a patched line (2.25.5 or 2.26.1 respectively). Verify resolved versions in the packaged artifact.

Spring identifies 6.2.20 as Enterprise Support Only and 7.0.9 as OSS in [59281](https://spring.io/security/cve-2026-59281), [47890](https://spring.io/security/cve-2026-47890) and [47884](https://spring.io/security/cve-2026-47884). Do not override individual Framework modules to 7.x in Boot 3.5. Evaluate a compatible Boot upgrade separately. Commercial support requires owner approval.

Re-run the full scan after resolution and test authentication, proxy handling, MVC rendering, logging and JDBC connections. These historical fix levels do not establish that later advisories are resolved.

## Campus Portal applicability and resolution

- CVE-2026-49844: Log4j API is present through the logging bridge. No MapMessage-based JSON logging path was found. Align the Log4j family through the parent BOM override.
- CVE-2026-55956, CVE-2026-65182 and CVE-2026-55276: Tomcat handles campus HTTP requests. Exposure for each affected container configuration is unproven. Update the full embedded Tomcat family.
- CVE-2026-65905 and CVE-2026-68525: No container DIGEST or FORM login is configured. The application authenticates through Spring Security. Update the full embedded Tomcat family.
- CVE-2026-65637: No embedded TLS/HTTP2 connector is configured in the checked deployment profile. Update the full embedded Tomcat family.
- CVE-2026-53404: No rewrite valve is configured. Update the full embedded Tomcat family.
- CVE-2026-54291: JDBC is active. Local trust tests do not exercise TLS channel binding. Upgrade the driver and verify the production authentication mode separately.
- CVE-2026-59281: Validation failures are returned as JSON. No server-side HTML rendering through EscapedErrors was found.
- CVE-2026-47890: No SSE fragment rendering was found.
- CVE-2026-47884: No XsltView was found.
- The last three remain OSV matches while the application uses the Spring Boot 3.5 OSS line. These are static applicability findings. The release cannot be described as vulnerability-free.
