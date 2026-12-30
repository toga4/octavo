#!/bin/bash
# このジョブ (PART) を動かすかどうかを決め、キャッシュの名前と一緒に GITHUB_OUTPUT に書く。
# 決めるだけのジョブを分けると、ほかのジョブが、それを待つ分だけ遅く始まる
set -euo pipefail

tree=$(git rev-parse 'HEAD^{tree}')
# main は、前のキャッシュに足して保存するため、使わなくなった部品がたまる。月が変わったら、空から作り直す
month=$(date +%Y-%m)
cache=$month-$DEPENDENCIES
# 同じ依存のキャッシュが無いときに読む、キャッシュの名前の初め。
# PR は保存しないため、部品がたまらない。月が変わっても遅くならないように、前の月のキャッシュも読む
fallback=''
if [[ $GITHUB_EVENT_NAME == push ]]; then fallback=$month-; fi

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
  found=$(gh api "repos/$GITHUB_REPOSITORY/actions/caches?ref=refs/heads/main&key=gradle-$PART-$cache" --jq .total_count)
  if (( found == 0 )); then return 1; fi
}

run=true
smoke=''
# エミュレータで確かめるかどうかを、smoke に入れる
plan_smoke() {
  local labels changed
  smoke=true
  if [[ $GITHUB_EVENT_NAME == push ]]; then
    if is_verified smoke; then smoke=false; fi
    return
  fi
  # 端末でしか分からない誤りを、マージした後に見つけると、版を作れなくなる。
  # PR を作ったときのイベントにも、CI をやり直したときのイベントにも、後から付けたラベルは無いため、今のものを読む
  labels=$(gh pr view "$PULL" --json labels --jq '.labels[].name')
  changed=$(git diff --name-only HEAD^1)
  if ! grep --line-regexp smoke <<<"$labels" && ! grep -E "$NEEDS_SMOKE" <<<"$changed"; then smoke=false; fi
}

case $PART in
  package) plan_smoke ;;
  device-tests)
    plan_smoke
    run=$smoke
    ;;
  *) if [[ $GITHUB_EVENT_NAME == push ]] && is_verified code && has_cache; then run=false; fi ;;
esac
printf '%s\n' "run=$run" "smoke=$smoke" "tree=$tree" "cache=$cache" "fallback=$fallback" | tee -a "$GITHUB_OUTPUT"
