#!/usr/bin/env bash
# Pulls the pinned Chrome for Testing archive from GHCR, verifies it against the
# approved SHA-256, and installs it over any Chrome preinstalled on the runner.
# Driven by the env vars set in action.yml; not intended to be run standalone.
set -euo pipefail

echo "::group::Resolving pinned Chrome"
# Chrome for Testing publishes the plain upstream version, so drop the Debian revision.
CHROME_VERSION="${INPUT_VERSION%-*}"
EXPECTED_SHA256="$(echo "$EXPECTED_SHA256" | tr '[:upper:]' '[:lower:]' | tr -d '[:space:]')"
ARCHIVE="chrome-${CHROME_PLATFORM}.zip"

if ! [[ "$CHROME_VERSION" =~ ^[0-9]+(\.[0-9]+){3}$ ]]; then
  echo "::error::Invalid version '${INPUT_VERSION}' - expected e.g. 133.0.6943.141"
  exit 1
fi
if ! [[ "$EXPECTED_SHA256" =~ ^[0-9a-f]{64}$ ]]; then
  echo "::error::sha256 must be 64 hexadecimal characters, got '${EXPECTED_SHA256}'"
  exit 1
fi

echo "Pinned version : ${CHROME_VERSION}"
echo "Platform       : ${CHROME_PLATFORM}"
echo "Expected sha256: ${EXPECTED_SHA256}"
echo "GHCR source    : ${CHROME_OCI_REPO}:${CHROME_VERSION}"
echo "::endgroup::"

WORK_DIR="$(mktemp -d)"
trap 'rm -rf "${WORK_DIR}"' EXIT
cd "$WORK_DIR"

echo "::group::Pulling ${ARCHIVE} from GHCR"
REGISTRY="${CHROME_OCI_REPO%%/*}"
SOURCE="${CHROME_OCI_REPO}:${CHROME_VERSION}"

# No fallback by design: the pinned build must come from GHCR, so a failed
# pull is a hard error rather than a silent download from Google.
if ! echo "$GH_TOKEN" | oras login "$REGISTRY" -u "$GH_ACTOR" --password-stdin; then
  echo "::error::Could not log in to ${REGISTRY}. The calling job needs 'permissions: packages: read'."
  exit 1
fi
if ! oras pull "$SOURCE" || [ ! -s "$ARCHIVE" ]; then
  echo "::error::Could not pull ${SOURCE}."
  echo "Publish it with the upload-chrome-artifact workflow, and check this repository has"
  echo "Read access under Packages -> chrome-for-testing -> Manage Actions access."
  exit 1
fi
oras logout "$REGISTRY" >/dev/null 2>&1 || true
ls -la "$ARCHIVE"
echo "::endgroup::"

echo "::group::Verifying ${ARCHIVE}"
ACTUAL_SHA256="$(sha256sum "$ARCHIVE" | cut -d' ' -f1)"
echo "expected: ${EXPECTED_SHA256}"
echo "actual  : ${ACTUAL_SHA256}"
if [ "$ACTUAL_SHA256" != "$EXPECTED_SHA256" ]; then
  echo "::error::SHA256 mismatch for ${ARCHIVE} obtained from ${SOURCE}. Refusing to install."
  exit 1
fi
echo "OK: archive matches the pinned digest."
echo "::endgroup::"

echo "::group::Installing runtime dependencies"
# The zip carries no package metadata, so shared libraries are installed
# explicitly; runner apt indexes can be stale, hence the update retries.
for attempt in 1 2 3; do
  if sudo apt-get update; then
    break
  fi
  if [ "$attempt" -eq 3 ]; then
    echo "::error::apt-get update failed after 3 attempts."
    exit 1
  fi
  echo "apt-get update failed (attempt ${attempt}/3); retrying in 5s"
  sleep 5
done
sudo apt-get install -y unzip fonts-liberation libcairo2 libdbus-1-3 libdrm2 \
    libgbm1 libnspr4 libnss3 libpango-1.0-0 libx11-6 libxcb1 libxcomposite1 \
    libxdamage1 libxext6 libxfixes3 libxkbcommon0 libxrandr2 xdg-utils
# These carry a "t64" suffix since Ubuntu 24.04, so try both names.
for pkg in libasound2 libatk-bridge2.0-0 libatk1.0-0 libatspi2.0-0 libcups2 \
           libglib2.0-0 libgtk-3-0; do
    sudo apt-get install -y "${pkg}t64" || sudo apt-get install -y "${pkg}"
done
echo "::endgroup::"

echo "::group::Installing Chrome ${CHROME_VERSION}"
# Drop any Chrome preinstalled on the runner so only the pinned build is used.
sudo apt-mark unhold google-chrome-stable || true
sudo apt-get purge -y google-chrome-stable || true
rm -rf ~/.config/google-chrome ~/.cache/google-chrome
sudo rm -f /usr/bin/google-chrome /usr/bin/google-chrome-stable
sudo rm -rf "${INSTALL_DIR}"

sudo mkdir -p "${INSTALL_DIR}"
sudo unzip -q -o "$ARCHIVE" -d "${INSTALL_DIR}"
sudo ln -sf "${INSTALL_DIR}/chrome-${CHROME_PLATFORM}/chrome" /usr/bin/google-chrome
sudo ln -sf "${INSTALL_DIR}/chrome-${CHROME_PLATFORM}/chrome" /usr/bin/google-chrome-stable
echo "::endgroup::"

echo "::group::Verifying installed Chrome"
INSTALLED="$(google-chrome --version)"
echo "google-chrome --version -> ${INSTALLED}"
if [[ "$INSTALLED" != *"$CHROME_VERSION"* ]]; then
  echo "::error::Chrome version mismatch - expected ${CHROME_VERSION} but got '${INSTALLED}'"
  exit 1
fi
echo "Chrome ${CHROME_VERSION} installed."
echo "  Version : ${INSTALLED}"
echo "  Source  : ${SOURCE}"
echo "  Path    : ${INSTALL_DIR}/chrome-${CHROME_PLATFORM}/chrome"
echo "::endgroup::"
