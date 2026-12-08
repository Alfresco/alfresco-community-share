#!/usr/bin/env bash
# Resolves the settings and test matrices for .github/workflows/build.yml (ACS-13098). A workflow_call input always wins.
# What an empty input means depends on who runs the CI:
# - master (or a branch based on it) running its own build.yml: master's default from defaults.yml (next to this script);
# - a release branch running master's build.yml: "none", so a setting added on master after the branch was cut stays
#   off there until the branch's own caller lists it. java-version and share-ui-excluded-groups are required instead.
# Release branches run master's copy of this script, because build.yml checks it out at job.workflow_sha.
#
# Reads:  INPUT_JAVA_VERSION, INPUT_CHROME_VERSION, INPUT_CHROME_SHA256, INPUT_AGS_UI_SELENIUM_IMAGE,
#         INPUT_SHARE_UI_EXCLUDED_GROUPS, INPUT_UNIT_TESTS, INPUT_AGS_UNIT_TESTS, INPUT_SHARE_UI_TESTS,
#         INPUT_COMMUNITY_AGS_UI_TESTS, INPUT_ENTERPRISE_AGS_UI_TESTS (lists as YAML or JSON; [] means "none"),
#         CI_LOGIC_REF (job.workflow_ref, e.g. owner/repo/.github/workflows/build.yml@refs/heads/master), CODE_REF (github.ref)
# Writes: name=value lines to $GITHUB_OUTPUT (and the log)
set -euo pipefail
defaults="$(dirname "${BASH_SOURCE[0]}")/defaults.yml"
# To stderr, so the message is not swallowed when fail runs inside $(...)
fail() { echo "::error title=Invalid CI configuration::$1" >&2; exit 1; }
# The CI logic comes from the same ref as the code when a branch runs its own build.yml (on a PR both are
# refs/pull/<n>/merge). A release branch calls build.yml@master, so the two differ. Without the refs (local runs), act
# as master.
if [[ -z "${CI_LOGIC_REF:-}" || "${CI_LOGIC_REF}" == *"@${CODE_REF:-}" ]]; then
  use_defaults=true
  echo "Running this branch's own CI: settings that are not passed use defaults.yml"
else
  use_defaults=false
  echo "Running ${CI_LOGIC_REF##*@}'s CI for ${CODE_REF:-}: settings that are not passed mean none"
fi
blank() { [[ -z "${1//[[:space:]]/}" ]]; }
# A list input as compact JSON; when it is empty, the default for that key on master and [] (none) on a release branch
resolve_list() {
  local input="$1" key="$2" value
  if ! blank "${input}"; then
    value=$(yq -p=yaml -o=json -I=0 '.' <<<"${input}") || fail "${key} is not valid YAML"
  elif [[ "${use_defaults}" == true ]]; then
    value=$(yq -o=json -I=0 ".[\"${key}\"]" "${defaults}")
  else
    value="[]"
  fi
  jq -e 'type == "array" and all(.[]; type == "string" and test("^[A-Za-z0-9._-]+$"))' <<<"${value}" >/dev/null \
    || fail "${key} must be a list of names (letters, digits, '.', '_' and '-')"
  echo "${value}"
}
# A single value; when it is empty, the default on master and "" (none) on a release branch
resolve_value() {
  local input="$1" key="$2"
  if ! blank "${input}"; then
    echo "${input//[[:space:]]/}"
  elif [[ "${use_defaults}" == true ]]; then
    yq ".[\"${key}\"] // \"\"" "${defaults}"
  fi
}
# A single value that a release branch's caller must pass (it has no "none")
require() {
  if blank "$1" && [[ "${use_defaults}" != true ]]; then
    fail "$2 must be passed by a release branch's caller; it has no \"none\""
  fi
}

require "${INPUT_JAVA_VERSION:-}" java-version
require "${INPUT_SHARE_UI_EXCLUDED_GROUPS:-}" share-ui-excluded-groups
java_version=$(resolve_value "${INPUT_JAVA_VERSION:-}" java-version)
[[ "${java_version}" =~ ^[0-9]+$ ]] || fail "java-version must be a number, for example \"21\""
excluded_groups=$(resolve_value "${INPUT_SHARE_UI_EXCLUDED_GROUPS:-}" share-ui-excluded-groups)
[[ "${excluded_groups}" =~ ^[A-Za-z0-9_-]+(,[A-Za-z0-9_-]+)*$ ]] \
  || fail "share-ui-excluded-groups must be a comma-separated list of TestNG groups, for example \"bug,tobefixed\""

chrome_version=$(resolve_value "${INPUT_CHROME_VERSION:-}" chrome-version)
chrome_sha256=$(resolve_value "${INPUT_CHROME_SHA256:-}" chrome-sha256)
if [[ -n "${chrome_version}" || -n "${chrome_sha256}" ]]; then
  [[ "${chrome_version}" =~ ^[0-9]+(\.[0-9]+)+(-[0-9]+)?$ ]] \
    || fail "chrome-version must be a Chrome package version, for example \"133.0.6943.141-1\" (or empty with chrome-sha256 for none)"
  [[ "${chrome_sha256}" =~ ^[0-9a-f]{64}$ ]] \
    || fail "chrome-sha256 must be the 64 hex digit SHA-256 of chrome-linux64.zip for chrome-version ${chrome_version}"
fi
selenium_image=$(resolve_value "${INPUT_AGS_UI_SELENIUM_IMAGE:-}" ags-ui-selenium-image)
[[ -z "${selenium_image}" || "${selenium_image}" =~ ^[a-z0-9./_-]+:[A-Za-z0-9._-]+$ ]] \
  || fail "ags-ui-selenium-image must be an image with a tag, for example \"selenium/standalone-firefox:2.53.1\""

unit_tests=$(resolve_list "${INPUT_UNIT_TESTS:-}" unit-tests)
ags_unit_tests=$(resolve_list "${INPUT_AGS_UNIT_TESTS:-}" ags-unit-tests)
share_ui_tests=$(resolve_list "${INPUT_SHARE_UI_TESTS:-}" share-ui-tests)
community_ags_ui_tests=$(resolve_list "${INPUT_COMMUNITY_AGS_UI_TESTS:-}" community-ags-ui-tests)
enterprise_ags_ui_tests=$(resolve_list "${INPUT_ENTERPRISE_AGS_UI_TESTS:-}" enterprise-ags-ui-tests)

{
  echo "java-version=${java_version}"
  echo "chrome-version=${chrome_version}"
  echo "chrome-sha256=${chrome_sha256}"
  echo "ags-ui-selenium-image=${selenium_image}"
  echo "share-ui-excluded-groups=${excluded_groups}"
  echo "unit-tests=${unit_tests}"
  echo "ags-unit-tests=${ags_unit_tests}"
  echo "share-ui-tests=${share_ui_tests}"
  echo "community-ags-ui-tests=${community_ags_ui_tests}"
  echo "enterprise-ags-ui-tests=${enterprise_ags_ui_tests}"
} | tee -a "${GITHUB_OUTPUT:-/dev/null}"
