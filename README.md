# Share

Alfresco Share (share.war) is a web application that runs on the Java Platform. In a development environment it is usually deployed and run on top of Apache Tomcat. 
Share is an option for the front end of the Alfresco Content Service offering. 

Share is built up of a main menu that leads to pages, which is similar to most other web applications that you might come across. However, there is one special page type called Dashboard that contains Dashlets. A Dashboard page can be configured by the end-user, who can add, remove, and organize the Dashlets on the page.

More about Share: https://docs.hyland.com/p/alfresco

## Maven dependency resolution and publishing

CI resolves Maven dependencies and plugins through the `alfresco-internal`
Cloudsmith mirror configured in [.ci.settings.xml](.ci.settings.xml). Maven build,
test, dependency graph, and release jobs authenticate using GitHub OIDC through
`cloudsmith-auth`, with `vars.CLOUDSMITH_NAMESPACE` and `id-token: write`.
The action exports `CLOUDSMITH_USERNAME` and `CLOUDSMITH_API_KEY` for both
dependency resolution and deployment; no long-lived Nexus credentials are needed.

Maven-authenticated PR validation runs only when the PR head and base repositories
match. Fork PRs skip these jobs; changes must be reviewed and moved to a trusted
repository branch before running authenticated validation. Cloudsmith's OIDC
policy must also reject untrusted fork identities.

The AGS UI and Share TAS modules exclude the unused legacy MySQL JDBC driver
from TAS utility because Cloudsmith quarantines version `5.1.18` under its license
policy. The AGS exclusion is managed so it also covers transitive REST API paths.
Existing utility versions and Share TAS's explicit MySQL `8.0.33` dependency are
unchanged.

| Artifacts | GA and M releases | A releases, such as `25.5.2-A.1` |
|-----------|-------------------|---------------------------------|
| Share and community modules | `alfresco-community-releases` | `alfresco-internal-releases` |
| AGS enterprise and automation modules | `alfresco-enterprise-releases` | `alfresco-internal-releases` |
| Share TAS tests | `alfresco-internal-releases` | `alfresco-internal-releases` |

Deployment uses `https://maven.cloudsmith.io/hyland/<repository>/` until the DNS
record for `maven.artifacts.hyland.dev` exists. The pull mirror uses
`https://artifacts.hyland.dev/basic/alfresco-internal/maven/`.

This branch retains its Java 17 configuration and `maven-release-slim` workflow.
The release action activates the `prerelease` profile for `-A.x` versions
alongside `ags,release`. Regular CI builds install snapshots locally without publishing
them. CI lint uses Python 3.12, as on `release/25.3`.

For local development, provide Cloudsmith credentials through
`CLOUDSMITH_USERNAME` and `CLOUDSMITH_API_KEY`, then select these settings with
`mvn -s .ci.settings.xml ...`, or merge them into your local Maven settings.

## CI browser setup

Enterprise AGS UI jobs use [the shared Chrome installer](scripts/ci/install_chrome.sh),
backported from `master`. It downloads the pinned Chrome for Testing build from
Google's official archive and verifies the workflow's `CHROME_SHA256` before
installing it. The Chrome version remains `132.0.6834.159`; the unavailable
third-party Debian-package mirror is no longer used.
