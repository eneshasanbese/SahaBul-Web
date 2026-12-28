#!/usr/bin/env bash
# Testleri geçen commit'i Render'da yayınlar ve sonucunu bekler.
# Yayın başarısız olursa hata koduyla biter; pipeline kırmızı olur.
set -euo pipefail

RENDER_API="${RENDER_API:-https://api.render.com/v1}"
CHECK_INTERVAL="${CHECK_INTERVAL:-10}"   # iki kontrol arası, saniye
MAX_CHECKS="${MAX_CHECKS:-180}"          # 180 x 10 saniye = 30 dakika

for name in RENDER_API_KEY RENDER_SERVICE_ID BACKEND_URL COMMIT; do
  if [ -z "${!name:-}" ]; then
    echo "::error::$name tanımlı değil (GitHub: Settings > Secrets and variables > Actions)"
    exit 1
  fi
done

render() {
  curl --silent --show-error --fail-with-body --max-time 60 \
    --header "Authorization: Bearer $RENDER_API_KEY" \
    --header "Content-Type: application/json" "$@"
}

# 1. Yayını başlat
deploys="$RENDER_API/services/$RENDER_SERVICE_ID/deploys"
if ! answer=$(render --request POST --data "{\"commitId\": \"$COMMIT\"}" "$deploys"); then
  echo "::error::Render yayını başlatmadı: $answer"
  exit 1
fi
deploy_id=$(jq -r '.id // empty' <<< "$answer")
if [ -z "$deploy_id" ]; then
  echo "::error::Render yayın numarası vermedi; başka bir yayın sürüyor olabilir"
  exit 1
fi
echo "Yayın başladı: $deploy_id"

# 2. Yayının bitmesini bekle
status=""
for ((check = 1; check <= MAX_CHECKS; check++)); do
  sleep "$CHECK_INTERVAL"
  # Tek bir bağlantı hatası yayını başarısız saydırmaz; sonraki turda yeniden sorulur
  answer=$(render "$deploys/$deploy_id") || continue
  new_status=$(jq -r '.status' <<< "$answer")
  if [ "$new_status" != "$status" ]; then
    status="$new_status"
    echo "Durum: $status"
  fi
  case "$status" in
    live) break ;;
    build_failed | update_failed | pre_deploy_failed | canceled | deactivated)
      echo "::error::Yayın başarısız ($status); nedeni Render'daki logda"
      exit 1 ;;
  esac
done
if [ "$status" != "live" ]; then
  echo "::error::Yayın süresinde bitmedi (son durum: ${status:-alınamadı})"
  exit 1
fi

# 3. Yayındaki backend cevap veriyor mu
if ! health=$(curl --silent --show-error --fail --max-time 180 "$BACKEND_URL/api/health"); then
  echo "::error::$BACKEND_URL/api/health cevap vermedi"
  exit 1
fi
if [ "$(jq -r '.status' <<< "$health")" != "UP" ]; then
  echo "::error::Beklenmeyen cevap: $health"
  exit 1
fi
echo "Yayında: $BACKEND_URL"
