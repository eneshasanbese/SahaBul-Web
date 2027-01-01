#!/usr/bin/env bash
# Ajanın geçen testlerini ve raporunu ayrı bir dala gönderir, pull request açar. main'e yazmaz.
set -euo pipefail

TESTS=backend/src/test/java/com/sahabul
REPORTS=backend/src/test/resources/agent/raporlar

new_files() {
  git ls-files --others --exclude-standard -- "$@"
}

tests=$(new_files "$TESTS/unit/agent" "$TESTS/integration/agent" "$TESTS/e2e/agent")
report=$(new_files "$REPORTS")
if [ -z "$tests" ]; then
  echo "Ajan yeni test eklemedi; pull request açılmıyor." | tee -a "$GITHUB_STEP_SUMMARY"
  exit 0
fi

name=$(basename "$report" .md)
branch="ajan/$name"
body=$(mktemp)
{
  echo "AI Agent eksik testleri yazdı; hepsi pipeline'da derlendi ve geçti."
  echo
  # agent-prepare.sh bu listeyi okur: kapatılan öneri bir daha yapılmaz
  while IFS= read -r file; do
    title=$(grep -oP '@DisplayName\("\K[^"]+' "$file" | head -1 || true)
    echo "- \`$(basename "$file" .java)\`: $title"
  done <<< "$tests"
  echo
  echo "Ayrıntılar: \`$report\`"
  echo
  echo "- Merge edilirse testler projeye girer, pipeline bir kez daha çalışır."
  echo "- Kapatılırsa proje değişmez, bu testler yeniden önerilmez."
} > "$body"

git config user.name "github-actions[bot]"
git config user.email "41898282+github-actions[bot]@users.noreply.github.com"
git switch --quiet --create "$branch"
xargs -d '\n' git add -- <<< "$tests"$'\n'"$report"
git commit --quiet -m "ajan: $(wc -l <<< "$tests") eksik test eklendi"
gh auth setup-git
git push --quiet origin "$branch"
if ! url=$(gh pr create --base main --head "$branch" --title "AI Agent: $(wc -l <<< "$tests") eksik test" --body-file "$body"); then
  echo "::error::Pull request açılamadı. GitHub: Settings > Actions > General > Allow GitHub Actions to create and approve pull requests açık olmalı"
  exit 1
fi
echo "Pull request açıldı: $url" | tee -a "$GITHUB_STEP_SUMMARY"
