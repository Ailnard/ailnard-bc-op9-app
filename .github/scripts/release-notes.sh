#!/usr/bin/env bash
# Erzeugt die Beschreibung eines GitHub-Releases als Markdown auf stdout.
# Aufruf: release-notes.sh <neue Version, z. B. 1.0.33>
# Braucht die volle Git-Historie mit Tags (actions/checkout mit fetch-depth: 0).
set -euo pipefail

VERSION="$1"
REPO="${GITHUB_REPOSITORY:-Ailnard/ailnard-bc-op9-app}"
PREV="$(git describe --tags --abbrev=0 --match 'v*' HEAD^ 2>/dev/null || true)"

if [ -n "$PREV" ]; then
  RANGE="$PREV..HEAD"
else
  RANGE="HEAD~20..HEAD"
fi

# Eine Zeile je Commit, ältester zuerst. Merge-Commits stehen unten bei den PRs.
code=()
docs=()
while read -r sha; do
  [ -z "$sha" ] && continue
  subject="$(git log -1 --format=%s "$sha")"
  line="- ${subject} (\`${sha:0:7}\`)"
  if git diff-tree --no-commit-id --name-only -r "$sha" | grep -qv '\.md$'; then
    code+=("$line")
  else
    docs+=("$line")
  fi
done < <(git rev-list --reverse --no-merges "$RANGE")

prs=()
while read -r sha; do
  [ -z "$sha" ] && continue
  subject="$(git log -1 --format=%s "$sha")"
  num="$(sed -n 's/^Merge pull request #\([0-9]\+\).*/\1/p' <<<"$subject")"
  [ -z "$num" ] && continue
  title="$(git log -1 --format=%b "$sha" | sed '/^$/d' | head -n1)"
  prs+=("- #${num} ${title}")
done < <(git rev-list --reverse --merges --first-parent "$RANGE")

if [ -n "$PREV" ]; then
  echo "Änderungen seit ${PREV}."
else
  echo "Erstes Release mit Beschreibung, letzte Commits."
fi
echo

echo "### App"
if [ ${#code[@]} -gt 0 ]; then
  printf '%s\n' "${code[@]}"
else
  echo "- Keine Änderung am Code, gleiche Funktion wie ${PREV:-vorher}."
fi
echo

if [ ${#docs[@]} -gt 0 ]; then
  echo "### Planung und Dokumentation"
  printf '%s\n' "${docs[@]}"
  echo
fi

if [ ${#prs[@]} -gt 0 ]; then
  echo "### Pull Requests"
  printf '%s\n' "${prs[@]}"
  echo
fi

echo "### Dateien"
echo "- \`ailnard-bikecomputer.apk\`: Flavor github zum Seitenladen, mit eigenem Updater"
echo "- \`ailnard-bikecomputer-play-${VERSION}.aab\`: Flavor play, geht in den Play-Track interner Test"

if [ -n "$PREV" ]; then
  echo
  echo "Alle Änderungen: https://github.com/${REPO}/compare/${PREV}...v${VERSION}"
fi
