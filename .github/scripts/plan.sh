#!/bin/bash
# この CI で動かすジョブを決め、GITHUB_OUTPUT に書く
set -euo pipefail

tree=$(git rev-parse 'HEAD^{tree}')
# 前のキャッシュに足して保存するため、使わなくなった部品がたまる。月が変わったら、空から作り直す
month=$(date +%Y-%m)
cache=$month-$DEPENDENCIES

# この中身の $1 (code か smoke) を PR の CI が確かめていれば、成功する。
# マージするまでに main が進んでいなければ、main の中身は、PR の CI が確かめた中身と同じになる
is_verified() {
  local found
  # fork からの PR の CI は、書き換えたワークフローで、同じ名前の成果物を作れる
  found=$(gh api "repos/$GITHUB_REPOSITORY/actions/artifacts?name=verified-$1-$tree" --jq '
    [.artifacts[] | select(.expired | not) | .workflow_run | select(.head_repository_id == .repository_id)] | length')
  if (( found == 0 )); then return 1; fi
}

# キャッシュは、main でだけ保存する。無ければ、確かめた中身でも、保存するために動かす
has_cache() {
  local found
  found=$(gh api "repos/$GITHUB_REPOSITORY/actions/caches?ref=refs/heads/main&key=gradle-test-$cache" --jq .total_count)
  if (( found == 0 )); then return 1; fi
}

code=true
smoke=true
if [[ $GITHUB_EVENT_NAME == push ]]; then
  if is_verified code && has_cache; then code=false; fi
  if is_verified smoke; then smoke=false; fi
else
  # 端末でしか分からない誤りを、マージした後に見つけると、版を作れなくなる。
  # ラベルを付けて PR を作ると、GitHub はラベルの無い時点の CI だけを残すことがあるため、ラベルは今のものを読む
  labels=$(gh pr view "$PULL" --json labels --jq '.labels[].name')
  changed=$(git diff --name-only HEAD^1)
  if ! grep --line-regexp smoke <<<"$labels" && ! grep -E "$NEEDS_SMOKE" <<<"$changed"; then smoke=false; fi
fi
printf '%s\n' "tree=$tree" "month=$month" "cache=$cache" "code=$code" "smoke=$smoke" | tee -a "$GITHUB_OUTPUT"
