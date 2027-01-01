#!/usr/bin/env bash
# AI Agent'ın bu turda çalışıp çalışmayacağına karar verir ve daha önce önerilen testleri toplar.
# needed=true/false değerini GITHUB_OUTPUT'a, REJECTED_TESTS değerini GITHUB_ENV'e yazar.
set -euo pipefail

# Ajanın yazabildiği klasörler
AGENT_FILES='^backend/src/test/(java/com/sahabul/(unit|integration|e2e)/agent|resources/agent/raporlar)/'

# 1. Son başarılı pipeline'dan beri yalnız ajanın dosyaları değiştiyse yeni test yazılmaz.
#    Böylece ajanın pull request'i merge edilince yeni bir pull request açılmaz.
needed=true
last=$(gh run list --workflow pipeline.yml --branch main --status success --limit 1 --json headSha --jq '.[0].headSha // empty' || true)
if [ -n "$last" ] && git cat-file -e "$last^{commit}" 2> /dev/null; then
  changed=$(git diff --name-only "$last" HEAD)
  if [ -n "$changed" ] && ! grep -qvE "$AGENT_FILES" <<< "$changed"; then
    needed=false
    echo "Son değişiklik yalnız ajanın testleri; ajan bu turda yeni test yazmayacak." | tee -a "$GITHUB_STEP_SUMMARY"
  fi
fi
echo "needed=$needed" >> "$GITHUB_OUTPUT"

# 2. Kapatılan veya cevap bekleyen önerilerdeki testler yeniden önerilmez.
#    Başka depolardan (fork) açılan pull request'ler sayılmaz.
rejected=$(gh pr list --state all --limit 200 --json headRefName,state,isCrossRepository,body --jq '
  .[] | select((.headRefName | startswith("ajan/")) and .state != "MERGED" and (.isCrossRepository | not)) | .body' \
  | tr -d '\r' | grep -E '^- `[A-Za-z0-9]+`' | sort -u || true)
end="SON_$(date +%s)_$RANDOM"
{
  echo "REJECTED_TESTS<<$end"
  echo "$rejected"
  echo "$end"
} >> "$GITHUB_ENV"
