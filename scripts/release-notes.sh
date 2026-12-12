#!/usr/bin/env bash
# Prints the GitHub release notes for a tag:
#   1. the matching `## [<version>]` section of CHANGELOG.md;
#   2. a Contributors list built from the pull requests merged since the previous tag,
#      grouped by author (the maintainer included);
#   3. a Full Changelog compare link.
#
# Usage: scripts/release-notes.sh v1.4.0 [previous-tag]
# Needs git history with tags and an authenticated `gh` (GH_TOKEN in CI).
set -euo pipefail

tag="${1:?usage: scripts/release-notes.sh <tag> [previous-tag]}"
version="${tag#v}"
prev="${2:-$(git describe --tags --abbrev=0 "${tag}^" 2>/dev/null || true)}"
repo="$(gh repo view --json nameWithOwner --jq .nameWithOwner)"

section="$(awk -v v="$version" '
  index($0, "## [" v "]") == 1 { on = 1; next }
  on && (/^## \[/ || /^---$/) { exit }
  on { print }
' CHANGELOG.md | sed -e '/./,$!d')"
if [[ -z "${section//[[:space:]]/}" ]]; then
  echo "No '## [$version]' section in CHANGELOG.md" >&2
  exit 1
fi
printf '%s\n' "$section" | sed -e :a -e '/^\n*$/{$d;N;ba' -e '}'

if [[ -n "$prev" ]]; then
  range="$prev..$tag"
else
  range="$tag"
fi

# Squash merges end with "(#N)", merge commits start with "Merge pull request #N".
prs="$(git log --format=%s "$range" \
  | sed -nE 's/.*\(#([0-9]+)\)$/\1/p; s/^Merge pull request #([0-9]+).*/\1/p' \
  | sort -n -u)"

if [[ -n "$prs" ]]; then
  lines=""
  for n in $prs; do
    row="$(gh pr view "$n" --repo "$repo" --json author,title --jq '.author.login + "\t" + .title')"
    author="${row%%$'\t'*}"
    title="${row#*$'\t'}"
    # Release bookkeeping is not a contribution worth listing.
    if [[ "$title" =~ ^(Bump\ version|docs\(release\)) ]]; then
      continue
    fi
    # Drop the conventional-commit prefix ("feat(theme): ") for readability.
    title="$(sed -E 's/^[a-z]+(\([^)]*\))?!?: //' <<<"$title")"
    title="$(tr '[:lower:]' '[:upper:]' <<<"${title:0:1}")${title:1}"
    lines+="$author"$'\t'"$title (#$n)"$'\n'
  done
  if [[ -n "$lines" ]]; then
    printf '\n## Contributors\n'
    printf '%s' "$lines" | awk -F'\t' '
      !($1 in seen) { seen[$1] = 1; order[++count] = $1 }
      { items[$1] = ($1 in items) ? items[$1] "; " $2 : $2 }
      END { for (i = 1; i <= count; i++) print "* @" order[i] ": " items[order[i]] }
    '
  fi
fi

if [[ -n "$prev" ]]; then
  printf '\n**Full Changelog**: https://github.com/%s/compare/%s...%s\n' "$repo" "$prev" "$tag"
fi
