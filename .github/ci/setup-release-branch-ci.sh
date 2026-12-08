#!/usr/bin/env bash
# Run once on a newly cut release branch (ACS-13098), from the repository root:
#
#   bash .github/ci/setup-release-branch-ci.sh
#
# It replaces .github/workflows/build.yml, master's full workflow, with a short build.yml that calls master's build.yml
# and passes every setting explicitly, copied from defaults.yml as it is at the cut. Master's later default changes then
# never reach the branch; its settings change only in its own build.yml.
# It then removes .github/ci/ (including this script): release branches always run master's copy of these scripts, so
# a copy on the branch would only be a stale duplicate. Review the result, then commit both changes.
set -euo pipefail
main() {
  local dir defaults target branch key
  dir="$(dirname "${BASH_SOURCE[0]}")"
  defaults="${dir}/defaults.yml"
  target=".github/workflows/build.yml"
  branch=$(git branch --show-current)
  [[ "${branch}" == release/* ]] || { echo "Run this on a release/* branch; the current branch is ${branch}" >&2; exit 1; }
  [[ -f "${target}" ]] || { echo "Run this from the repository root" >&2; exit 1; }
  {
    cat "${dir}/release-branch-ci-example.yml"
    echo "    uses: Alfresco/alfresco-enterprise-share/.github/workflows/build.yml@master"
    echo "    secrets: inherit # pragma: allowlist secret"
    echo "    with:"
    echo "      commitMessage: \${{ inputs.commitMessage }}"
    for key in java-version chrome-version chrome-sha256 ags-ui-selenium-image share-ui-excluded-groups; do
      printf '      %s: "%s"\n' "${key}" "$(yq ".[\"${key}\"]" "${defaults}")"
    done
    for key in unit-tests ags-unit-tests share-ui-tests community-ags-ui-tests enterprise-ags-ui-tests; do
      printf '      %s: |\n' "${key}"
      # The default for the key as YAML, indented to sit under "with: <key>: |"
      yq ".[\"${key}\"]" "${defaults}" | sed 's/^/        /'
    done
  } > "${target}.new"
  mv "${target}.new" "${target}"
  # build.yml checks master's .github/ci out at job.workflow_sha, so the branch never needs its own copy
  rm -rf -- .github/ci
  echo "Wrote ${target} for ${branch} and removed .github/ci/. Review both changes, then commit them."
}
# Everything runs inside main, so bash has read the whole script before main deletes it
main "$@"
exit
