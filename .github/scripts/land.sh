#!/bin/bash
# PR の CI が成功したらマージし、main の CI が新しい版を Releases に置くまで待つ。
# 使い方: .github/scripts/land.sh <PR の番号>
set -euo pipefail

pr=${1:?PR の番号を渡す}
cd "$(dirname "$0")"

# $1 (コミットかブランチ) の CI のうち、最後に始まったものの番号を出す。
# gh run list は、始まった CI を数分のあいだ返さないことがあるため、コミットからたどる。
# 同じ時刻に始まった CI は、並びが決まらないため、番号のいちばん大きいものを選ぶ。
# ただし、ラベルを付けて PR を作ると CI が 2 つ始まり、番号の大きい方を GitHub が取り消すことがある。
# そのため、取り消していない CI があれば、番号によらずにそれを選ぶ
latest_run() {
  # shellcheck disable=SC2016 # $ は GraphQL の変数である
  gh api graphql -F owner='{owner}' -F repo='{repo}' -f at="$1" -f query='
    query($owner: String!, $repo: String!, $at: String!) {
      repository(owner: $owner, name: $repo) {
        object(expression: $at) {
          ... on Commit {
            checkSuites(first: 100) { nodes { conclusion workflowRun { databaseId workflow { resourcePath } } } }
          }
        }
      }
    }' --jq '
      [.data.repository.object.checkSuites.nodes[]
        | select(.workflowRun.workflow.resourcePath // "" | endswith("/ci.yaml"))]
      | max_by([.conclusion != "CANCELLED", .workflowRun.databaseId]) | .workflowRun.databaseId // empty'
}

# コミットの CI を探し、その番号を出す
find_run() {
  local run=''
  # コンフリクトのある PR では CI が始まらないため、待つ時間に限りを付ける
  for _ in {1..30}; do
    run=$(latest_run "$1" || true)
    [[ -z $run ]] || { echo "$run"; return; }
    sleep 10
  done
  echo "$1 の CI が始まらない" >&2
  return 1
}

# CI が終わるまで待ち、結果を conclusion に入れる
wait_for() {
  local state=''
  # gh run watch は、通信が切れたときも失敗として終わる。そのため、CI の状態を読み直して判定する
  until [[ $state == completed* ]]; do
    sleep 20
    state=$(gh run view "$1" --json status,conclusion --jq '.status + " " + .conclusion' || true)
  done
  conclusion=${state#completed }
  echo "CI $1: $conclusion"
}

# CI が取り消されていれば、$1 (コミットかブランチ) の最新の CI を待つ
follow_cancelled() {
  local previous
  while [[ $conclusion == cancelled ]]; do
    previous=$run
    run=$(latest_run "$1")
    if [[ -z $run || $run == "$previous" ]]; then break; fi
    wait_for "$run"
  done
}

require_success() {
  if [[ $conclusion != success ]]; then
    echo 'CI が成功していないため、やめる' >&2
    exit 1
  fi
}

# bash はスクリプトを少しずつ読むため、待っている間に書き換えると、途中から別の行を実行する。
# 関数にして、終わりの exit と同じ行で呼ぶと、実行する前にすべて読み終える
land() {
  # push した直後は、PR がまだ前のコミットを指していることがある。
  # そのまま使うと、前のコミットの CI の結果でマージしようとするため、ブランチの先頭を読む
  branch=$(gh pr view "$pr" --json headRefName --jq .headRefName)
  head=$(gh api "repos/{owner}/{repo}/git/ref/heads/$branch" --jq .object.sha)
  run=$(find_run "$head")
  wait_for "$run"
  # ラベルを付けると、GitHub は前の CI を取り消し、同じコミットの CI を始め直す
  follow_cancelled "$head"
  require_success
  # ラベルを付けてから CI が始まるまでに、前の CI が成功していることがある
  smoke=$(gh run view "$run" --json jobs --jq '.jobs[] | select(.name == "smoke") | .conclusion')
  label=$(gh pr view "$pr" --json labels --jq '.labels[].name | select(. == "smoke")')
  if [[ -n $label && $smoke != success ]]; then
    echo "smoke ラベルがあるのに、エミュレータで確かめていない ($smoke)。CI が終わってから、もう一度実行する" >&2
    exit 1
  fi
  gh pr ready "$pr"
  gh pr merge "$pr" --merge --match-head-commit "$head"

  files=$(gh pr view "$pr" --json files --jq '.files[].path')
  if ! grep --quiet --invert-match '\.md$' <<<"$files"; then
    echo '文書だけの変更なので、main の CI は動かず、新しい版もできない'
    exit
  fi

  merged=''
  until [[ -n $merged ]]; do
    sleep 5
    merged=$(gh pr view "$pr" --json mergeCommit --jq '.mergeCommit.oid // empty' || true)
  done
  run=$(find_run "$merged")
  wait_for "$run"
  # マージが続くと、GitHub は組み立てている途中の古い CI を取り消し、最新のコミットの CI で、まとめて版を作る
  follow_cancelled main
  require_success
  gh release view --json tagName,assets --jq '.tagName, (.assets[].url | select(endswith(".apk")))'
}

land; exit
