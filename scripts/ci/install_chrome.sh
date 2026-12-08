#!/usr/bin/env bash
set -euo pipefail

: "${CHROME_VERSION:?CHROME_VERSION must be set}"
: "${CHROME_SHA256:?CHROME_SHA256 must be set}"

CHROME_PLAIN_VERSION="${CHROME_VERSION%-*}"
CHROME_URL="https://storage.googleapis.com/chrome-for-testing-public/${CHROME_PLAIN_VERSION}/linux64/chrome-linux64.zip"
INSTALL_DIR="/opt/chrome-for-testing"
WORK_DIR="$(mktemp -d)"
trap 'rm -rf "${WORK_DIR}"' EXIT
ARCHIVE="${WORK_DIR}/chrome-linux64.zip"

echo "Downloading ${CHROME_URL}"
wget --tries=3 --timeout=30 --waitretry=10 -O "${ARCHIVE}" "${CHROME_URL}"
echo "${CHROME_SHA256}  ${ARCHIVE}" | sha256sum --check --strict

sudo apt-get update
sudo apt-get install -y --no-install-recommends unzip fonts-liberation libcairo2 libdbus-1-3 libdrm2 \
    libgbm1 libnspr4 libnss3 libpango-1.0-0 libx11-6 libxcb1 libxcomposite1 \
    libxdamage1 libxext6 libxfixes3 libxkbcommon0 libxrandr2 xdg-utils

# These packages acquired the t64 suffix in newer Ubuntu releases.
for pkg in libasound2 libatk-bridge2.0-0 libatk1.0-0 libatspi2.0-0 libcups2 \
           libglib2.0-0 libgtk-3-0; do
    sudo apt-get install -y --no-install-recommends "${pkg}t64" ||
        sudo apt-get install -y --no-install-recommends "${pkg}"
done

if dpkg-query --show --showformat='${db:Status-Status}' google-chrome-stable 2>/dev/null | grep -qx installed; then
    sudo apt-mark unhold google-chrome-stable
    sudo apt-get purge -y google-chrome-stable
fi

rm -rf ~/.config/google-chrome ~/.cache/google-chrome
sudo rm -f /usr/bin/google-chrome /usr/bin/google-chrome-stable
sudo rm -rf "${INSTALL_DIR}"
sudo mkdir -p "${INSTALL_DIR}"
sudo unzip -q -o "${ARCHIVE}" -d "${INSTALL_DIR}"
sudo ln -sf "${INSTALL_DIR}/chrome-linux64/chrome" /usr/bin/google-chrome
sudo ln -sf "${INSTALL_DIR}/chrome-linux64/chrome" /usr/bin/google-chrome-stable

INSTALLED_VERSION="$(google-chrome --version)"
echo "Installed: ${INSTALLED_VERSION}"
if [[ "$(awk '{print $NF}' <<< "${INSTALLED_VERSION}")" != "${CHROME_PLAIN_VERSION}" ]]; then
    echo "ERROR: expected Chrome ${CHROME_PLAIN_VERSION} but got '${INSTALLED_VERSION}'" >&2
    exit 1
fi
