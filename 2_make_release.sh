#!/usr/bin/env bash
#
# Publish the version that 1_build_and_sign.sh just built, committed and tagged:
# builds the release bundle (AAB), pushes the current branch and the vX.Y.Z tag,
# and creates the GitHub release with the signed APK attached. Release notes come
# from the F-Droid changelog for this versionCode, if there is one.
#
# Safe to rerun if it fails partway.

set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")"

die() {
    echo "$*" >&2
    exit 1
}

VERSION="$(tr -d '[:space:]' < VERSION)"
VERSION_CODE="$(tr -d '[:space:]' < VERSION_CODE)"
TAG="v${VERSION}"
APK_DIR="app/build/outputs/apk/release"
APK="${APK_DIR}/app-release.apk"
CHANGELOG="fastlane/metadata/android/en-US/changelogs/${VERSION_CODE}.txt"

# Check everything before publishing anything.
BRANCH="$(git symbolic-ref --short HEAD)" || die "Not on a branch."
git diff --quiet HEAD -- || die "There are uncommitted changes; commit them first."
git rev-parse -q --verify "refs/tags/${TAG}" >/dev/null || die "No tag ${TAG}; run 1_build_and_sign.sh first."
git merge-base --is-ancestor "$TAG" HEAD || die "${TAG} is not part of ${BRANCH}."
[[ -f "$APK" ]] || die "No APK at ${APK}; run 1_build_and_sign.sh first."
grep -Eq "\"versionCode\": *${VERSION_CODE}\b" "${APK_DIR}/output-metadata.json" ||
    die "${APK} is not version ${VERSION}; run 1_build_and_sign.sh first."
gh auth status >/dev/null || die "Not logged in to GitHub; run: gh auth login"
if gh release view "$TAG" >/dev/null 2>&1; then
    die "GitHub release ${TAG} already exists."
fi

echo "==> Building release bundle"
./gradlew bundleRelease

echo "==> Pushing ${BRANCH} and ${TAG}"
git push --atomic origin "refs/heads/${BRANCH}" "refs/tags/${TAG}"

echo "==> Creating GitHub release ${TAG}"
STAGING="$(mktemp -d)"
trap 'rm -rf "$STAGING"' EXIT
cp -f "$APK" "${STAGING}/Wiki-Say-It.-${TAG}.apk"
NOTES=()
[[ -f "$CHANGELOG" ]] && NOTES=(--notes-file "$CHANGELOG")
gh release create "$TAG" "${STAGING}/Wiki-Say-It.-${TAG}.apk" \
    --verify-tag --title "Wiki-Say-It! ${TAG}" --generate-notes "${NOTES[@]}"
