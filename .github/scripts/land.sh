#!/bin/bash
# PR に auto-merge を予約し、main の CI が新しい版を Releases に置くまで待つ。
# CI が成功したら GitHub がマージするため、途中でこのスクリプトが止まっても、マージは進む。
# 止まったら、マージの前でも後でも、同じ PR の番号でもう一度動かせば、続きから待つ。
# 使い方: .github/scripts/land.sh <PR の番号>
set -euo pipefail

pr=${1:?PR の番号を渡す}
cd "$(dirname "$0")"

# $1 (コミットかブランチ) の CI のうち、最後に始まったものの番号を出す。
# gh run list は、始まった CI を数分のあいだ返さないことがあるため、コミットからたどる。
# 同じ時刻に始まった CI は、並びが決まらないため、番号のいちばん大きいものを選ぶ。
# ただし、ラベルを付けて PR を作ると CI が 2 つ始まり、番号の大きい方を GitHub が取り消すことがある。
# そのため、取り消していない CI があれば、番号によらずにそれを選ぶ。取り消すと status-check が失敗し、CI の結果も失敗になることがある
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
      | max_by([(.conclusion | IN("CANCELLED", "FAILURE") | not), .workflowRun.databaseId]) | .workflowRun.databaseId // empty'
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

# GitHub が PR をマージするまで待つ。CI の失敗かコンフリクトでマージが進まなければ、失敗する
wait_for_merge() {
  local state merge head run conclusion url passed=''
  url=$(gh pr view "$pr" --json url --jq .url)
  while true; do
    read -r state merge head < <(
      gh pr view "$pr" --json state,mergeStateStatus,headRefOid --jq '"\(.state) \(.mergeStateStatus) \(.headRefOid)"' || echo
    ) || true
    case $state in
      MERGED) return ;;
      CLOSED) echo 'マージせずに閉じている' >&2; return 1 ;;
    esac
    if [[ $merge == DIRTY ]]; then
      echo 'コンフリクトがある' >&2
      return 1
    fi
    run=$(latest_run "${head:-HEAD}" || true)
    conclusion=''
    [[ -z $run ]] || conclusion=$(gh run view "$run" --json conclusion --jq .conclusion || true)
    if [[ -n $conclusion && $conclusion != success ]]; then
      echo "CI $run: $conclusion" >&2
      return 1
    fi
    if [[ $conclusion == success ]]; then
      # GitHub は、CI の成功からすぐにマージする
      if [[ $passed == "$run" ]]; then
        echo "CI $run は成功したのに、マージが進まない ($merge)" >&2
        return 1
      fi
      passed=$run
    fi
    # 購読を始める前の出来事は届かない。取りこぼしても進むように、時間を区切って状態を読み直す
    gh event listen --resource "$url" --timeout 3m \
      --event com.github.pull_request.state.changed.v1 \
      --event com.github.pull_request.check_suite.status.changed.v1 >/dev/null ||
      # 8 は時間切れである。購読できなかったときに、続けて何度も試さない
      [[ $? == 8 ]] || sleep 60
  done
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

# 最新の版が $1 (コミット) を含むことを確かめ、版の名前と APK の URL を出す
show_release() {
  local tag relation
  tag=$(gh release view --json tagName --jq .tagName)
  relation=$(gh api "repos/{owner}/{repo}/compare/$1...$tag" --jq .status)
  if [[ $relation != ahead && $relation != identical ]]; then
    echo "最新の版 $tag に、この PR の変更が入っていない" >&2
    return 1
  fi
  gh release view "$tag" --json tagName,assets --jq '.tagName, (.assets[].url | select(endswith(".apk")))'
}

require_success() {
  if [[ $conclusion != success ]]; then
    echo 'CI が成功していないため、やめる' >&2
    exit 1
  fi
}

# auto-merge を予約し、マージするまで待つ。head に、マージしたコミットを入れる
merge() {
  local branch run results smoke label
  # push した直後は、PR がまだ前のコミットを指していることがある。
  # そのまま使うと、前のコミットの CI の結果でマージすることがあるため、ブランチの先頭を読む
  branch=$(gh pr view "$pr" --json headRefName --jq .headRefName)
  head=$(gh api "repos/{owner}/{repo}/git/ref/heads/$branch" --jq .object.sha)
  run=$(find_run "$head")
  # status-check は、ほかのジョブが終わるまで始まらない。
  # 同じコミットの 2 回目の CI では、それまでの間、前の結果でマージできてしまうため、終わるまで待ってから予約する
  results=$(gh api "repos/{owner}/{repo}/commits/$head/check-runs?check_name=status-check" --jq .total_count)
  if (( results > 0 )); then wait_for "$run"; fi
  # 飛ばした smoke を、GitHub は成功とみなす。
  # ラベルを付けてから CI が始まり直すまでの間に、前の CI の結果でマージしないようにする
  smoke=$(gh run view "$run" --json jobs --jq '.jobs[] | select(.name | startswith("checks / smoke")) | .conclusion')
  label=$(gh pr view "$pr" --json labels --jq '.labels[].name | select(. == "smoke")')
  if [[ -n $label && $smoke == skipped ]]; then
    echo 'smoke ラベルがあるのに、エミュレータで確かめていない。CI が始まり直してから、もう一度実行する' >&2
    exit 1
  fi
  gh pr ready "$pr"
  gh pr merge "$pr" --auto --merge --match-head-commit "$head"
  wait_for_merge
}

# bash はスクリプトを少しずつ読むため、待っている間に書き換えると、途中から別の行を実行する。
# 関数にして、終わりの exit と同じ行で呼ぶと、実行する前にすべて読み終える
land() {
  # マージするとブランチが消える。マージした後に待ち直すときは、版だけを待つ
  head=$(gh pr view "$pr" --json state,headRefOid --jq 'select(.state == "MERGED") | .headRefOid')
  if [[ -z $head ]]; then merge; fi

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
  # この PR のコミットを含む別の PR をマージすると、GitHub はこの PR もマージ済みにし、mergeCommit をどちらかの PR の先頭にする。
  # そのコミットの CI は PR のもので、版を作らないため、main の CI を待つ
  if [[ $(gh run view "$run" --json event --jq .event) != push ]]; then
    run=$(find_run main)
  fi
  wait_for "$run"
  # マージが続くと、GitHub は組み立てている途中の古い CI を取り消し、最新のコミットの CI で、まとめて版を作る
  follow_cancelled main
  require_success
  show_release "$head"
}

land; exit
