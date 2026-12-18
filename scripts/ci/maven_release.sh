#!/usr/bin/env bash
echo "=========================== Starting Release Script ==========================="
PS4="\[\e[35m\]+ \[\e[m\]"
set -vex
pushd "$(dirname "${BASH_SOURCE[0]}")/../../"

# Use full history for release
git checkout -B "${BRANCH_NAME}"

# Add email to link commits to user
git config user.email "${GIT_EMAIL}"
git config user.name "${GIT_USERNAME}"

POM_VERSION=$(mvn -B -q help:evaluate -Dexpression=project.version -DforceStdout)
RELEASE_PROFILES="ags"
if [[ "${POM_VERSION}" == *-A.* ]]; then
  RELEASE_PROFILES="${RELEASE_PROFILES},prerelease"
fi

mvn -B \
  "-P${RELEASE_PROFILES}" \
  "-Darguments=-Dmaven.javadoc.skip=true -P${RELEASE_PROFILES} -DskipTests -Dbuild-number=$GITHUB_RUN_NUMBER" \
  release:clean release:prepare release:perform \
  -DscmCommentPrefix="[maven-release-plugin][skip ci] " \
  -Dusername="${GIT_USERNAME}" \
  -Dpassword="${GIT_PASSWORD}"

popd
set +vex
echo "=========================== Finishing Release Script =========================="
