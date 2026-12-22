#!/usr/bin/env bash
# Brings the HTTP working group's tests of RFC 9651 into .structured-field-tests/: the JSON files of
# httpwg/structured-field-tests at the commit STRUCTURED_FIELD_TESTS_PIN names, its serialisation-tests/ among
# them, its LICENSE.md, and that commit as .structured-field-tests/PIN, which the reader
# (WorkingGroupTestsTest, through StructuredFieldTests) holds to STRUCTURED_FIELD_TESTS_PIN.
#
# The files are fetched from GitHub, with no token, and are not committed: they are the IETF Trust's, under the
# BSD-style terms of their LICENSE.md. A .structured-field-tests/ already at the pin is left alone; any other is
# replaced whole. On failure the one there was stays as it was, and nothing half-fetched is left.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TESTS="$ROOT/.structured-field-tests"

fail() {
  echo "fetch-structured-field-tests: $*" >&2
  exit 1
}

pin="$(cat "$ROOT/STRUCTURED_FIELD_TESTS_PIN")"
[[ "$pin" =~ ^[0-9a-f]{40}$ ]] || fail "STRUCTURED_FIELD_TESTS_PIN does not hold one commit: '$pin'"

if [ -f "$TESTS/PIN" ] && [ "$(cat "$TESTS/PIN")" = "$pin" ]; then
  echo "fetch-structured-field-tests: .structured-field-tests/ is already at $pin"
  exit 0
fi

# Staged beside the directory, on the same file system, so that the new tests take its place by a rename.
stage="$(mktemp -d "$ROOT/.structured-field-tests.XXXXXX")"
trap 'rm -rf "$stage"' EXIT
mkdir "$stage/tree"

# The archive is written to a file and unpacked from it. In a pipe, macOS's tar stops reading at the end of the
# archive, and a writer that is not done with its padding is then ended by SIGPIPE.
archive="$stage/archive"
url="https://codeload.github.com/httpwg/structured-field-tests/tar.gz/$pin"
echo "fetch-structured-field-tests: taking $pin from $url"
curl --fail --silent --show-error --location --retry 3 --output "$archive" "$url" \
  || fail "could not fetch $pin from GitHub"
# macOS's tar unpacks an archive that lacks its last few octets, and gzip refuses it.
gzip -t "$archive" && tar -xzf "$archive" -C "$stage/tree" \
  || fail "the archive of $pin from GitHub is cut short"
top="$stage/tree/structured-field-tests-$pin"

shopt -s nullglob
files=("$top"/*.json)
serialisation=("$top"/serialisation-tests/*.json)
[ "${#files[@]}" -gt 0 ] && [ "${#serialisation[@]}" -gt 0 ] && [ -f "$top/LICENSE.md" ] \
  || fail "the archive of $pin holds no tests, no serialisation-tests/ or no LICENSE.md"

mkdir "$stage/tests" "$stage/tests/serialisation-tests"
cp "${files[@]}" "$top/LICENSE.md" "$stage/tests/"
cp "${serialisation[@]}" "$stage/tests/serialisation-tests/"
rm -rf "$stage/tree" "$archive"
printf '%s\n' "$pin" > "$stage/tests/PIN"
chmod 755 "$stage/tests"

rm -rf "$TESTS"
mv "$stage/tests" "$TESTS"
echo "fetch-structured-field-tests: .structured-field-tests/ is at $pin, $((${#files[@]} + ${#serialisation[@]})) files"
