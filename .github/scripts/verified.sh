#!/bin/bash
# PR の CI が確かめた中身を覚え、main で同じ中身をもう一度確かめないようにする。
# マージするまでに main が進んでいなければ、main の中身は、PR の CI が確かめた中身と同じになる。
# 使い方: .github/scripts/verified.sh <mark か check> <ジョブの名前>
#   mark: 今の中身を確かめたことを表す成果物の、名前と中身を作る
#   check: 今の中身を PR の CI が確かめていれば、成功する
set -euo pipefail

name="verified-$2-$(git rev-parse 'HEAD^{tree}')"
case $1 in
  mark)
    echo "$name" > verified.txt
    echo "name=$name" >> "$GITHUB_OUTPUT"
    ;;
  check)
    # fork からの PR の CI は、書き換えたワークフローで、同じ名前の成果物を作れる
    found=$(gh api "repos/$GITHUB_REPOSITORY/actions/artifacts?name=$name" --jq '
      [.artifacts[] | select(.expired | not) | .workflow_run | select(.head_repository_id == .repository_id)] | length')
    if (( found == 0 )); then exit 1; fi
    echo "PR の CI が、同じ中身を確かめている ($name)"
    ;;
  *) exit 2 ;;
esac
