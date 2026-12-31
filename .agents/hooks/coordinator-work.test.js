'use strict';

const { describe, it } = require('node:test');
const assert = require('node:assert/strict');
const path = require('node:path');
const { mkdtempSync, writeFileSync } = require('node:fs');
const os = require('node:os');

const { findDenial: check } = require('./check-command.js');

const findDenial = (script, directory = '/repo') => check({ script, directory, isWorker: true });

describe('作業者に拒む操作', () => {
  for (const command of [
    'git push --force',
    'git push -uf origin HEAD',
    'git push --force-with-lease origin HEAD',
    'git push origin +HEAD',
    'git push origin --delete feature/a',
    'git push origin :feature/a',
    'git push -d origin feature/a',
    'git push --forc origin feature/a',
    'git push --force-w origin feature/a',
    'git push --del origin feature/a',
    'git push origin feature/a +feature/b',
    'git -C ../other push --force',
    'cd a && git push -f',
    'GIT_TRACE=1 git push --force',
    'gh pr merge 1 --merge',
    '/opt/homebrew/bin/gh pr merge 1',
    'gh -R kyo1941/RecipeDeck pr ready 1',
    'gh pr edit 1 --add-label "blocked by human"',
    'gh pr edit 1 --remove-label=x',
    'gh pr create --base main --title x',
    "gh pr comment 1 --body '@codex review'",
    'gh pr comment 1 --body "@claude 見て"',
    'gh issue create --title x',
    'gh stack sync',
    'gh api -X PUT repos/a/b/pulls/1/merge',
    'node .agents/skills/merge-pr/scripts/merge-pr.js merge 1 abc',
    '.agents/skills/merge-pr/scripts/merge-pr.js merge 1 abc',
    'node .agents/skills/release-app/scripts/release-app.js publish v0.2.0 notes.md abc',
    '.agents/skills/release-app/scripts/release-app.js publish v0.2.0 notes.md abc',
    'cd /repo && node --no-warnings .agents/skills/release-app/scripts/release-app.js publish v0.2.0 notes.md abc',
    'x=$(gh pr ready 1)',
    'echo "$(gh pr merge 1)"',
    'git status # 確認\ngit push --force',
    "cat <<'E' > a.md\n本文\nE\ngh pr merge 1",
    'if true; then gh pr merge 1; fi',
    'for n in 1 2; do git push --force; done',
    'bash -c "gh pr merge 1"',
    'timeout 60 gh pr merge 1',
    "cat > q.graphql <<'EOF'\nmutation { mergePullRequest }\nEOF\ngh api graphql -F query=@q.graphql",
    'gh api graphql -f query="$(cat q.graphql)"',
    "cat > r.md <<'EOF'\n@claude 見て\nEOF\ngh api repos/a/b/pulls/1/comments/2/replies -F body=@r.md",
    "cat > b.json <<'EOF'\n@claude 見て\nEOF\ngh api repos/a/b/pulls/1/comments/2/replies --input=b.json",
    'echo "`gh pr merge 1`"',
    "gh api repos/a/b/pulls/1/comments/2/replies -F body=@- <<'EOF'\n@claude 見て\nEOF",
    'echo "@codex review" | gh api repos/a/b/pulls/1/comments/2/replies --input -',
    "gh api graphql -F query=@- <<'EOF'\nmutation { mergePullRequest }\nEOF",
    'timeout -s KILL 60 gh pr merge 1',
    '2>/dev/null gh pr merge 1',
    '2>&1 gh pr merge 1',
    '&>/dev/null gh pr merge 1',
    'gh 2> /dev/null pr merge 1',
    'gh pr view 1 > a.txt 2>&1; gh pr merge 1',
    'bash <<< "gh pr merge 1"',
    "bash 2>/dev/null <<'EOF'\ngh pr merge 1\nEOF",
    'echo 1 | xargs gh pr merge',
    'cat <<EOF\n$(gh pr merge 1)\nEOF',
    "bash <<'EOF'\ngh pr merge 1\nEOF",
    'gh api repos/a/b/pulls/1/comments/2/replies -f body="@claude 見て"',
    'eval "git push --force"',
    'gh pr create --draft --label "blocked by human" --title x',
    'gh pr edit 1 --add-reviewer someone',
    'gh api repos/a/b/issues/1/labels -f "labels[]=x"',
    "gh api graphql -f query='mutation { markPullRequestReadyForReview }'",
    "cat <<'E' > b.md\n@claude 見て\nE\ngh pr comment 1 --body-file b.md",
    'gh api repos/a/b/pulls/1/comments/2/replies -f body="$(cat r.md)"',
    'gh api repos/a/b/pulls/1/comments/2/replies -f body=$(cat r.md)',
    'gh api repos/a/b/pulls/1/comments/2/replies -f body="$BODY"',
    'gh api repos/a/b/pulls/1/comments/2/replies -F body=@- < missing.md',
    'gh api repos/a/b/pulls/1/comments/2/replies --input - < missing.json',
    'cat r.md | gh api repos/a/b/pulls/1/comments/2/replies -F body=@-',
    'gh api repos/a/b/pulls/1/comments/2/replies -F body=@missing.md',
    "gh api repos/a/b/pulls/1/comments/2/replies -F body=@- <<EOF\n$(cat r.md)\nEOF",
    'gh api repos/a/b/pulls/1/comments/2/replies -F body=@- <<< "@claude 見て"',
    'Q=$(cat q.graphql); gh api graphql -f query="$Q"',
    'gh api graphql -F query=@- < missing.graphql',
    'gh api graphql --input missing.json',
    'gh pr comment 1 --body "$(cat r.md)"',
    'gh pr comment 1 --body-file - < missing.md',
    'cat r.md | gh pr comment 1 -F -',
    "gh pr comment 1 --body \"$(cat <<'EOF'\n@claude 見て\nEOF\n)\"",
    "cat r.md > b.md; gh pr comment 1 --body-file b.md",
    "bash -e <<'EOF'\ngh pr merge 1\nEOF",
    "bash -euo pipefail <<'EOF'\ngh pr merge 1\nEOF",
    "bash -s 1 <<'EOF'\ngh pr merge 1\nEOF",
    "cat <<'EOF' | bash -e\ngh pr merge 1\nEOF",
    'gh api -XDELETE repos/a/b/git/refs/heads/x',
    'gh pr -R o/r merge 1',
    'gh pr --repo=o/r ready 1',
    'gh issue -R o/r create --title x',
    'gh label --repo o/r create x',
    'gh pr -R o/r comment 1 --body "@codex review"',
    'gh pr --body "@codex review" comment 1',
    'gh pr -R o/r create --title x',
    'gh api --silent -X PUT repos/a/b/pulls/1/merge',
    'gh secret set X --body y',
    'gh release create v0.2.0 --draft',
    'gh release edit v0.2.0 --draft=false',
    'gh release edit v0.2.0 --notes-file notes.md',
    'gh release -R o/r delete v0.2.0 --yes',
    'gh release delete-asset v0.1.0 mapping.txt',
    'gh release upload v0.1.0 a.apk --clobber',
    'gh api -X PATCH repos/a/b/releases/1 -F draft=false',
    'gh api -X DELETE repos/a/b/releases/assets/1',
    'gh api "https://uploads.github.com/repos/a/b/releases/1/assets?name=a.apk" --input a.apk',
    'git push origin v0.2.0',
  ]) {
    it(command, () => assert.notEqual(findDenial(command), undefined));
  }
});

describe('作業者に通す操作', () => {
  for (const command of [
    'git push -u origin feature/a',
    'git push origin HEAD',
    'git push --no-force origin feature/a',
    'git push --dry-run origin feature/a',
    'git push --dry origin feature/a',
    'git push --set-upstream origin feature/a',
    'git merge origin/main',
    'git rebase -i HEAD~2',
    'git pull --rebase origin main',
    'gh pr create --draft --base main --title x --body-file b.md',
    'gh pr edit 1 --body-file b.md',
    'gh pr view 1 --json labels',
    'gh pr checks 1',
    'gh pr list --label x',
    "gh api repos/a/b/pulls/1/comments/2/replies -F body=@- <<'EOF'\n直しました\nEOF",
    'timeout 60 gh pr checks 1',
    '2>/dev/null gh pr checks 1 > a.txt 2>&1',
    'env',
    'gh pr create --draft=true --title x',
    'gh pr comment 1 --body "直しました"',
    'gh api repos/a/b/pulls/1/comments',
    "gh api graphql -f query='query { viewer { login } }'",
    'for n in 1 2; do gh pr view $n; done',
    'bash scripts/a.sh',
    'gh issue view 1 --comments',
    'gh api repos/a/b/pulls/1/comments/2/replies -f body="直しました"',
    'node .agents/skills/merge-pr/scripts/merge-pr.js check 1 abc',
    '.agents/skills/release-app/scripts/release-app.js status',
    'node .agents/skills/release-app/scripts/release-app.js facts',
    '.agents/skills/release-app/scripts/release-app.js propose publish notes.md',
    'git commit -m "docs: git rebase と gh pr merge を使わない理由を書く"',
    "git commit -m 'fix: x; gh pr merge 1'",
    "cat <<'E' > a.md\ngit rebase main\ngh pr merge 1\nE",
    'grep -rn "git push --force" docs # gh pr merge',
    "gh api repos/a/b/pulls/1/comments/2/replies -F body=@- <<'EOF'\n`a` と $B を直しました\nEOF",
    "gh pr comment 1 --body-file - <<'EOF'\n`a` を直しました\nEOF",
    "gh pr comment 1 --body \"$(cat <<'EOF'\n`a` と $B を直しました\nEOF\n)\"",
    "cat > b.md <<'EOF'\n直しました\nEOF\ngh pr comment 1 --body-file b.md",
    "cat > b.md <<'EOF'\n直しました\nEOF\ngh api repos/a/b/pulls/1/comments/2/replies -F body=@b.md",
    "gh api graphql -f query='query($n: Int!) { node(id: $n) { id } }' -F n=\"$N\"",
    'gh api -X GET search/issues -f q="$Q"',
    "bash scripts/a.sh <<'EOF'\ngh pr merge 1\nEOF",
    'gh secret list',
    'gh pr -R o/r view 1',
    'gh pr --repo o/r comment 1 --body "直しました"',
    'gh pr -R o/r create --draft --title x',
    'gh issue -R o/r view 1',
    'gh label -R o/r list',
    'gh api --paginate repos/a/b/pulls/1/comments',
    'gh release list',
    'gh release -R o/r view v0.1.0',
    'gh release download v0.1.0 --pattern "*.apk"',
    'gh release verify v0.1.0',
    'gh release verify-asset v0.1.0 a.apk',
    'gh api repos/a/b/releases/tags/v0.1.0 --jq .id',
  ]) {
    it(command, () => assert.equal(findDenial(command), undefined));
  }
});

it('コメントの本文のファイルに書いた、レビューの依頼も拒む', () => {
  const directory = mkdtempSync(path.join(os.tmpdir(), 'coordinator-work-'));
  writeFileSync(path.join(directory, 'body.md'), '@codex review');
  assert.notEqual(findDenial('gh pr comment 1 --body-file body.md', directory), undefined);
});

describe('先に作ったファイルで渡す返信', () => {
  const directory = mkdtempSync(path.join(os.tmpdir(), 'coordinator-work-'));
  writeFileSync(path.join(directory, 'reply.md'), '`a` と $B を直しました');
  writeFileSync(path.join(directory, 'request.md'), '@claude 見て');
  for (const [prefix, suffix] of [
    ['gh api repos/a/b/pulls/1/comments/2/replies -F body=@', ''],
    ['gh api repos/a/b/pulls/1/comments/2/replies -F body=@- < ', ''],
    ['gh pr comment 1 --body-file ', ''],
    ['gh pr comment 1 -F - < ', ' 2>&1'],
  ]) {
    it(`通す：${prefix}reply.md${suffix}`, () => assert.equal(findDenial(`${prefix}reply.md${suffix}`, directory), undefined));
    it(`拒む：${prefix}request.md${suffix}`, () => assert.notEqual(findDenial(`${prefix}request.md${suffix}`, directory), undefined));
  }

  it('同じコマンドの中で書き直すときは、書き直した後の中身で見る', () => {
    assert.notEqual(findDenial("cat > reply.md <<'EOF'\n@claude 見て\nEOF\ngh pr comment 1 --body-file reply.md", directory), undefined);
  });
});

it('ファイルに書いた GraphQL の変更も拒む', () => {
  const directory = mkdtempSync(path.join(os.tmpdir(), 'coordinator-work-'));
  writeFileSync(path.join(directory, 'q.graphql'), 'mutation { mergePullRequest }');
  assert.notEqual(findDenial('gh api graphql -F query=@q.graphql', directory), undefined);
});
