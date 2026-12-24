#!/bin/bash
# PR の CI が成功したらマージし、main の CI が新しい版を Releases に置くまで待つ。
# 使い方: .github/scripts/land.sh <PR の番号>
set -euo pipefail

pr=${1:?PR の番号を渡す}
cd "$(dirname "$0")"

# コミットの CI が終わるまで待ち、失敗していたら 1 を返す
wait_for_ci() {
  local commit=$1 run='' state=''
  # コンフリクトのある PR では CI が始まらないため、待つ時間に限りを付ける
  for _ in {1..30}; do
    run=$(gh run list --commit "$commit" --workflow ci.yaml --limit 1 --json databaseId --jq '.[].databaseId' || true)
    [[ -z $run ]] || break
    sleep 10
  done
  [[ -n $run ]] || { echo "$commit の CI が始まらない" >&2; return 1; }
  # gh run watch は、通信が切れたときも失敗として終わる。そのため、CI の状態を読み直して判定する
  until [[ $state == completed* ]]; do
    sleep 20
    state=$(gh run view "$run" --json status,conclusion --jq '.status + " " + .conclusion' || true)
  done
  echo "$commit の CI ($run): ${state#completed }"
  [[ $state == 'completed success' ]]
}

head=$(gh pr view "$pr" --json headRefOid --jq .headRefOid)
wait_for_ci "$head"
gh pr ready "$pr"
gh pr merge "$pr" --merge --match-head-commit "$head"
merged=''
until [[ -n $merged ]]; do
  sleep 5
  merged=$(gh pr view "$pr" --json mergeCommit --jq '.mergeCommit.oid // empty' || true)
done
wait_for_ci "$merged"
gh release view --json tagName,assets --jq '.tagName, (.assets[].url | select(endswith(".apk")))'
