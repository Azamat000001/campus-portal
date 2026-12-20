# GitHub publication handoff

- Repository name: campus-portal
- Visibility: Public after approval and clearance of the data provenance check.
- Default branch: main
- Description: Academic portal for students, teachers, and administrators, built with Spring Boot and PostgreSQL.
- Topics: java, spring-boot, postgresql, flyway, maven, docker, playwright, education, student-information-system, academic-management
- Suggested license: Apache-2.0, subject to the rights holder's approval and verification of third-party materials.
- Target tag: v0.9.0-beta, as a GitHub prerelease.

After explicit owner approval and closure of the release checks, use an empty GitHub repository. Replace OWNER with the real account name.

    git remote add origin https://github.com/OWNER/campus-portal.git
    git push -u origin main

Inspect the Actions run and resolve any failures before tagging the verified commit.

    git tag -a v0.9.0-beta -m "Campus Portal v0.9.0-beta" main
    git push origin refs/tags/v0.9.0-beta
    gh release create v0.9.0-beta --prerelease --verify-tag --title "Campus Portal v0.9.0-beta" --notes-file docs/RELEASE_v0.9.0-beta.md

With no GitHub CLI, author the prerelease in GitHub's Releases interface after pushing the verified tag. No repository, tag or release was created externally during preparation.
