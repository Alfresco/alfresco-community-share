#!/usr/bin/env bats

INPUTS=(INPUT_JAVA_VERSION INPUT_CHROME_VERSION INPUT_CHROME_SHA256 INPUT_AGS_UI_SELENIUM_IMAGE INPUT_SHARE_UI_EXCLUDED_GROUPS
    INPUT_UNIT_TESTS INPUT_AGS_UNIT_TESTS INPUT_SHARE_UI_TESTS INPUT_COMMUNITY_AGS_UI_TESTS INPUT_ENTERPRISE_AGS_UI_TESTS)
SETTINGS=(java-version chrome-version chrome-sha256 ags-ui-selenium-image share-ui-excluded-groups unit-tests ags-unit-tests
    share-ui-tests community-ags-ui-tests enterprise-ags-ui-tests)
SHA="0e51d229098b5c2330ec91190bae6e48bb5b8a5cff2e2593b03af573221816e1"

setup() {
    CI_DIR="$( cd "$( dirname "$BATS_TEST_FILENAME" )/.." >/dev/null 2>&1 && pwd )"
    RESOLVE="$CI_DIR/resolve-ci-config.sh"

    export GITHUB_OUTPUT="$BATS_TEST_TMPDIR/github_output"
    : > "$GITHUB_OUTPUT"
    unset "${INPUTS[@]}" CI_LOGIC_REF CODE_REF
}

# helper: CI as master runs it (its own build.yml, same ref as the code)
as_master() {
    export CI_LOGIC_REF="Alfresco/alfresco-enterprise-share/.github/workflows/build.yml@refs/heads/master"
    export CODE_REF="refs/heads/master"
}

# helper: CI as a release branch runs it (master's build.yml for the release branch's code)
as_release() {
    export CI_LOGIC_REF="Alfresco/alfresco-enterprise-share/.github/workflows/build.yml@refs/heads/master"
    export CODE_REF="refs/heads/release/25.N"
}

# helper: the required single values a release branch's caller passes
release_required() {
    export INPUT_JAVA_VERSION="17"
    export INPUT_SHARE_UI_EXCLUDED_GROUPS="bug,tobefixed"
}

# helper: a named output written to $GITHUB_OUTPUT
get_output() {
    grep "^$1=" "$GITHUB_OUTPUT" | cut -d= -f2-
}

# helper: a jq query on a named output
query() {
    get_output "$1" | jq -r "$2"
}

# helper: a scratch git repository on the given branch, holding a copy of .github/ci and a placeholder build.yml
make_repo() {
    REPO="$BATS_TEST_TMPDIR/repo"
    mkdir -p "$REPO/.github/workflows"
    cp -r "$CI_DIR" "$REPO/.github/ci"
    echo "name: placeholder for master's full workflow" > "$REPO/.github/workflows/build.yml"
    git init -q -b "$1" "$REPO"
}

# --- resolve-ci-config.sh ---------------------------------------------------------------------------

@test "no inputs: master's defaults from defaults.yml" {
    run bash "$RESOLVE"

    [ "$status" -eq 0 ]
    [ "$(get_output java-version)" = "21" ]
    [ "$(get_output chrome-version)" = "133.0.6943.141-1" ]
    [ "$(get_output chrome-sha256)" = "$SHA" ]
    [ "$(get_output ags-ui-selenium-image)" = "" ]
    [ "$(get_output share-ui-excluded-groups)" = "bug,tobefixed,tobedeleted,Abandoned" ]
    [ "$(get_output unit-tests)" = '["share","share-encryption","web-framework-commons"]' ]
    [ "$(get_output ags-unit-tests)" = '["alfresco-governance-services-community-share","alfresco-governance-services-enterprise-share"]' ]
    [ "$(query share-ui-tests 'length')" = "20" ]
    [ "$(query community-ags-ui-tests 'join(",")')" = "communitySmokeRMSite,communityLevel2Tests,communityL2AuditRulesDashboardNodeBrowserTests" ]
    [ "$(query enterprise-ags-ui-tests 'length')" = "9" ]
    [ "$(query enterprise-ags-ui-tests 'index("wormTestSuite")')" = "null" ]
}

@test "master running its own build.yml uses the defaults" {
    as_master

    run bash "$RESOLVE"

    [ "$status" -eq 0 ]
    [ "$(query share-ui-tests 'length')" = "20" ]
    [ "$(get_output java-version)" = "21" ]
}

@test "a release branch's inputs replace the defaults" {
    as_release
    release_required
    export INPUT_CHROME_VERSION="132.0.6834.159-1"
    export INPUT_CHROME_SHA256="$SHA"
    export INPUT_AGS_UI_SELENIUM_IMAGE="selenium/standalone-firefox:2.53.1"
    export INPUT_UNIT_TESTS="[share]"
    export INPUT_SHARE_UI_TESTS='
- user
- user-and-site-dashboard'
    export INPUT_ENTERPRISE_AGS_UI_TESTS='["enterpriseLevel2Tests","wormTestSuite"]'

    run bash "$RESOLVE"

    [ "$status" -eq 0 ]
    [ "$(get_output java-version)" = "17" ]
    [ "$(get_output chrome-version)" = "132.0.6834.159-1" ]
    [ "$(get_output ags-ui-selenium-image)" = "selenium/standalone-firefox:2.53.1" ]
    [ "$(get_output share-ui-excluded-groups)" = "bug,tobefixed" ]
    [ "$(get_output unit-tests)" = '["share"]' ]
    [ "$(get_output share-ui-tests)" = '["user","user-and-site-dashboard"]' ]
    [ "$(get_output enterprise-ags-ui-tests)" = '["enterpriseLevel2Tests","wormTestSuite"]' ]
}

@test "on a release branch, a setting that is not passed means none" {
    as_release
    release_required

    run bash "$RESOLVE"

    [ "$status" -eq 0 ]
    for list in unit-tests ags-unit-tests share-ui-tests community-ags-ui-tests enterprise-ags-ui-tests; do
        [ "$(get_output "$list")" = "[]" ]
    done
    [ "$(get_output chrome-version)" = "" ]
    [ "$(get_output chrome-sha256)" = "" ]
    [ "$(get_output ags-ui-selenium-image)" = "" ]
}

@test "a release branch must pass java-version" {
    as_release
    export INPUT_SHARE_UI_EXCLUDED_GROUPS="bug"

    run bash "$RESOLVE"

    [ "$status" -ne 0 ]
    [[ "$output" == *"java-version must be passed by a release branch's caller"* ]]
}

@test "a release branch must pass share-ui-excluded-groups" {
    as_release
    export INPUT_JAVA_VERSION="17"

    run bash "$RESOLVE"

    [ "$status" -ne 0 ]
    [[ "$output" == *"share-ui-excluded-groups must be passed by a release branch's caller"* ]]
}

@test "an input that is not passed keeps master's default" {
    export INPUT_SHARE_UI_TESTS="[user]"

    run bash "$RESOLVE"

    [ "$status" -eq 0 ]
    [ "$(get_output share-ui-tests)" = '["user"]' ]
    [ "$(query enterprise-ags-ui-tests 'length')" = "9" ]
}

@test "[] means none on master too" {
    export INPUT_COMMUNITY_AGS_UI_TESTS="[]"

    run bash "$RESOLVE"

    [ "$status" -eq 0 ]
    [ "$(get_output community-ags-ui-tests)" = "[]" ]
}

@test "a chrome-version without its chrome-sha256 is rejected" {
    as_release
    release_required
    export INPUT_CHROME_VERSION="133.0.6943.141-1"

    run bash "$RESOLVE"

    [ "$status" -ne 0 ]
    [[ "$output" == *"chrome-sha256 must be the 64 hex digit SHA-256"* ]]
}

@test "a bad java-version is rejected" {
    export INPUT_JAVA_VERSION="seventeen"

    run bash "$RESOLVE"

    [ "$status" -ne 0 ]
    [[ "$output" == *"java-version must be a number"* ]]
}

@test "a suite name with a space or quote is rejected" {
    export INPUT_SHARE_UI_TESTS='["user tests"]'

    run bash "$RESOLVE"

    [ "$status" -ne 0 ]
    [[ "$output" == *"share-ui-tests must be a list of names"* ]]
}

@test "a list that is not a list is rejected" {
    export INPUT_UNIT_TESTS="share"

    run bash "$RESOLVE"

    [ "$status" -ne 0 ]
    [[ "$output" == *"unit-tests must be a list of names"* ]]
}

@test "a malformed excluded-groups value is rejected" {
    export INPUT_SHARE_UI_EXCLUDED_GROUPS="bug, tobefixed;rm -rf"

    run bash "$RESOLVE"

    [ "$status" -ne 0 ]
    [[ "$output" == *"share-ui-excluded-groups must be a comma-separated list"* ]]
}

@test "a Selenium image without a tag is rejected" {
    export INPUT_AGS_UI_SELENIUM_IMAGE="selenium/standalone-firefox"

    run bash "$RESOLVE"

    [ "$status" -ne 0 ]
    [[ "$output" == *"ags-ui-selenium-image must be an image with a tag"* ]]
}

@test "every setting is written, also when it is none" {
    as_release
    release_required

    run bash "$RESOLVE"

    [ "$status" -eq 0 ]
    for setting in "${SETTINGS[@]}"; do
        grep -q "^${setting}=" "$GITHUB_OUTPUT"
    done
}

# --- setup-release-branch-ci.sh ---------------------------------------------------------------------

@test "setup: writes a caller with every default and removes .github/ci" {
    make_repo release/27.1
    cd "$REPO"

    run bash .github/ci/setup-release-branch-ci.sh

    [ "$status" -eq 0 ]
    [ ! -e .github/ci ]
    grep -q "uses: Alfresco/alfresco-enterprise-share/.github/workflows/build.yml@master" .github/workflows/build.yml
    grep -q "commitMessage: \${{ inputs.commitMessage }}" .github/workflows/build.yml
    for setting in "${SETTINGS[@]}"; do
        grep -q "^      ${setting}:" .github/workflows/build.yml
    done
}

@test "setup: the written caller resolves to master's defaults as a release branch" {
    make_repo release/27.1
    cp "$RESOLVE" "$BATS_TEST_TMPDIR/resolve.sh"
    cp "$CI_DIR/defaults.yml" "$BATS_TEST_TMPDIR/defaults.yml"
    cd "$REPO"
    bash .github/ci/setup-release-branch-ci.sh

    as_release
    for i in "${!SETTINGS[@]}"; do
        export "${INPUTS[$i]}=$(yq ".jobs.ci.with[\"${SETTINGS[$i]}\"]" .github/workflows/build.yml)"
    done
    run bash "$BATS_TEST_TMPDIR/resolve.sh"

    [ "$status" -eq 0 ]
    [ "$(get_output java-version)" = "21" ]
    [ "$(get_output chrome-sha256)" = "$SHA" ]
    [ "$(query share-ui-tests 'length')" = "20" ]
    [ "$(query enterprise-ags-ui-tests 'length')" = "9" ]
    [ "$(get_output share-ui-excluded-groups)" = "bug,tobefixed,tobedeleted,Abandoned" ]
}

@test "setup: refuses to run on a branch that is not release/*" {
    make_repo master
    cd "$REPO"

    run bash .github/ci/setup-release-branch-ci.sh

    [ "$status" -ne 0 ]
    [[ "$output" == *"Run this on a release/* branch"* ]]
    [ -e .github/ci ]
}
