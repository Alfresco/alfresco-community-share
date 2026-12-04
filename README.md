# Share

Alfresco Share (share.war) is a web application that runs on the Java Platform. In a development environment it is usually deployed and run on top of Apache Tomcat. 
Share is an option for the front end of the Alfresco Content Service offering. 

Share is built up of a main menu that leads to pages, which is similar to most other web applications that you might come across. However, there is one special page type called Dashboard that contains Dashlets. A Dashboard page can be configured by the end-user, who can add, remove, and organize the Dashlets on the page.

More about Share: https://support.hyland.com/p/alfresco

## Maven dependency resolution and publishing

CI resolves Maven dependencies and plugins through the `alfresco-internal`
Cloudsmith mirror configured in `.ci.settings.xml`. Every Maven build or release
job authenticates using GitHub OIDC through `cloudsmith-auth`, with
`vars.CLOUDSMITH_NAMESPACE` and `id-token: write`. The action exports
`CLOUDSMITH_USERNAME` and `CLOUDSMITH_API_KEY` for both dependency resolution and
deployment; no long-lived Nexus or Maven repository secrets are required.

Maven-authenticated PR validation runs only when the PR head and base repositories
match. Fork PRs skip these jobs; changes must be reviewed and moved to a trusted
repository branch before running authenticated validation. Cloudsmith's OIDC
policy must also reject untrusted fork identities.

CI lint uses Python 3.12 for compatibility with the current GitHub-hosted Ubuntu
runners. The AGS UI and Share TAS modules retain their existing TAS utility
versions but exclude its unused legacy MySQL JDBC driver, which Cloudsmith
quarantines. The AGS UI exclusion is managed so it also covers utility reached
transitively through the REST API dependencies.
Packaging builds that rebuild a published Share tag need a new
Share release containing these exclusions; existing tags are not modified.

| Artifacts | GA and M releases | A releases, such as `25.3.13-A.1` |
|-----------|-------------------|---------------------------------|
| Share and community modules | `alfresco-community-releases` | `alfresco-internal-releases` |
| AGS enterprise and automation modules | `alfresco-enterprise-releases` | `alfresco-internal-releases` |
| Share TAS tests | `alfresco-internal-releases` | `alfresco-internal-releases` |

Deployment uses `https://maven.cloudsmith.io/hyland/<repository>/` until the DNS
record for `maven.artifacts.hyland.dev` exists. The pull mirror uses
`https://artifacts.hyland.dev/basic/alfresco-internal/maven/`.

This branch retains its Maven Release Plugin workflow and Java 17 configuration.
`scripts/ci/maven_release.sh` activates the `prerelease` profile for `-A.x`
versions during both release preparation and deployment. Regular CI builds
install snapshots locally without publishing them.

## CI browser and image setup

Enterprise AGS UI jobs install the pinned Chrome Debian package with APT, which
resolves its required libraries. They do not require the separate `libu2f-udev`
package, which is unavailable on Ubuntu 26.04 and is not required by this browser.

AGS UI jobs use `docker images --format` to select the locally built repository
image for the `latest` tag. They do not parse Docker's human-readable table,
whose columns can change between Docker versions.

Enterprise AGS UI jobs run the shared hosted-runner disk cleanup before Java and
Python setup to leave room for the Docker builds and application stack. Available
disk space is logged before and after cleanup and again before starting Alfresco.
