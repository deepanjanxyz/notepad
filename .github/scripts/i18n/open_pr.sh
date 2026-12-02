#!/usr/bin/env bash
# Commit whatever translate.py wrote and open (or refresh) the pull request.
#
# Called from i18n-translate.yml, from the repository root. Never commits to an
# existing branch: the bot owns a single long-lived branch, i18n/auto-translate,
# which is rebuilt from the base branch on every run so the pull request always
# shows the current delta.

set -euo pipefail

BRANCH="${I18N_BRANCH:-i18n/auto-translate}"
BASE="${BASE:-dev}"
TMP="${RUNNER_TEMP:-/tmp}"
RESULT="${TMP}/result.json"

# The scripts live in .github/scripts, but this runs from the repo root.
export PYTHONPATH="${PWD}/.github/scripts${PYTHONPATH:+:${PYTHONPATH}}"

if [ ! -f "${RESULT}" ]; then
  echo "No translation result; nothing to do."
  exit 0
fi

changed="$(python3 -c 'import json,sys;print(json.load(open(sys.argv[1])).get("changed", False))' "${RESULT}")"
if [ "${changed}" != "True" ]; then
  echo "Nothing to translate."
  exit 0
fi

# Regenerate the coverage page and badge so they travel with the translation.
python3 -m i18n status --markdown docs/i18n-status.md --badge docs/badges/i18n.svg

git config user.name "github-actions[bot]"
git config user.email "41898282+github-actions[bot]@users.noreply.github.com"

git checkout -B "${BRANCH}"
git add -A app/src/main/res fastlane/metadata docs/i18n-status.md docs/badges/i18n.svg

if git diff --cached --quiet; then
  echo "No file changed; nothing to do."
  exit 0
fi

count="$(python3 -c 'import json,sys;d=json.load(open(sys.argv[1]));print(sum(d.get("written",{}).values()))' "${RESULT}")"
langs="$(python3 -c 'import json,sys;d=json.load(open(sys.argv[1]));print(", ".join(d.get("languages",[])))' "${RESULT}")"

git commit --quiet -m "i18n: translate ${count} missing strings (${langs})"
git push --force origin "${BRANCH}"

body_file="${TMP}/pr-body.md"
python3 -m i18n scan --markdown "${TMP}/coverage.md" >/dev/null

{
  echo "Automated translation of the strings that were missing on \`${BASE}\`."
  echo
  echo "**${count}** unit(s) across **${langs}**."
  echo
  cat "${TMP}/coverage.md"
  echo
  echo "Review the wording before merging. Machine translation is checked"
  echo "structurally (placeholders, XML well-formedness, empty output) but it is"
  echo "not proofread."
} > "${body_file}"

url="$(gh pr list --repo "${REPO}" --head "${BRANCH}" --state open --json url --jq '.[0].url // empty')"

if [ -n "${url}" ]; then
  number="${url##*/}"
  gh api --method PATCH "repos/${REPO}/pulls/${number}" -F body="@${body_file}" >/dev/null
else
  url="$(gh pr create --repo "${REPO}" --base "${BASE}" --head "${BRANCH}" \
        --title "i18n: translate missing strings" \
        --body-file "${body_file}")"
fi

echo "${url}" > "${TMP}/pr-url.txt"
echo "Pull request: ${url}"
