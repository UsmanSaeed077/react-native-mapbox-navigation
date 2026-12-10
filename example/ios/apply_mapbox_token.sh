#!/bin/sh

set -e

token="$(cat ~/.mapbox 2>/dev/null || cat ~/mapbox 2>/dev/null)"

if [ -z "$token" ]; then
  echo 'warning: Missing Mapbox access token'
  echo "warning: Get an access token from <https://www.mapbox.com/account/access-tokens/>, then create a new file at ~/.mapbox that contains the access token."
  exit 1
fi

# Info.plist reads this build setting. Xcode rewrites the built plist after
# script phases, so the setting has to exist before that step.
script_dir="$(CDPATH= cd -- "$(dirname "$0")" && pwd)"
token_config="${SRCROOT:-$script_dir}/MapboxToken.xcconfig"
printf 'MAPBOX_ACCESS_TOKEN = %s\n' "$token" > "$token_config"

if [ -n "${TARGET_BUILD_DIR}" ] && [ -n "${INFOPLIST_PATH}" ] && [ -f "${TARGET_BUILD_DIR}/${INFOPLIST_PATH}" ]; then
  echo "Updating ${TARGET_BUILD_DIR}/${INFOPLIST_PATH} with Mapbox token"
  plutil -replace 'MBXAccessToken' -string "$token" "${TARGET_BUILD_DIR}/${INFOPLIST_PATH}"
fi
