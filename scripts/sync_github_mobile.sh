#!/usr/bin/env sh
set -e

REPO_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$REPO_ROOT"

MSG="${1:-Mobile sync $(date '+%Y-%m-%d %H:%M:%S')}"

if [ -z "$(git status --porcelain)" ]; then
  echo "[mobile-sync] Khong co thay doi moi."
  exit 0
fi

git pull --rebase --autostash origin main
git add -A

if git diff --cached --quiet; then
  echo "[mobile-sync] Khong co file thay doi sau khi stage."
  exit 0
fi

SKIP_AUTO_PUSH=1 git commit -m "$MSG"
git push origin main
echo "[mobile-sync] Da day thanh cong len origin/main."
