'use strict';

const { describe, it } = require('node:test');
const assert = require('node:assert/strict');
const { spawnSync } = require('node:child_process');
const { mkdtempSync, mkdirSync, writeFileSync } = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const { findDenial } = require('./check-command.js');

const findReason = (script) => findDenial({ script, directory: '/repo', isWorker: false });

function runHook(product, input) {
  const { stdout } = spawnSync(process.execPath, [path.join(__dirname, 'check-command.js'), product], {
    input: JSON.stringify(input), encoding: 'utf8',
  });
  return stdout ? JSON.parse(stdout) : undefined;
}

describe('拒む操作', () => {
  for (const command of [
    'cat ~/.gradle/gradle.properties',
    'cd a && head -5 "$HOME/.gradle/gradle.properties"',
    'grep -r password ~/.gradle',
    "bash -c 'cat ~/.gradle/gradle.properties'",
    'if true; then cat /a/release.jks; fi',
    'base64 release.keystore | pbcopy',
    './gradlew :androidApp:properties',
    './gradlew properties',
    'diff gradle.properties ~/.gradle/gradle.properties',
    'cat ~/.gradle/gradle.properties>x',
    'sudo cat /a/release.jks',
    'cd ~/.gradle && cat gradle.properties',
    'cat ~/.gradle/*.properties',
    'cat < ~/.gradle/gradle.properties',
    `cat ${os.homedir()}/.gradle/gradle.properties`,
    'cat ${HOME}/.gradle/gradle.properties',
    'cd ~ && cat .gradle/gradle.properties',
    `python3 -c 'print(open("${os.homedir()}/.gradle/gradle.properties").read())'`,
    "python3 -c 'print(open(os.path.expanduser(\"~/.gradle/gradle.properties\")).read())'",
    "python3 -c 'print(open(os.environ[\"HOME\"] + \"/.gradle/gradle.properties\").read())'",
    '2>/dev/null cat ~/.gradle/gradle.properties',
    '< ~/.gradle/gradle.properties cat',
    'echo "$(< ~/.gradle/gradle.properties)"',
    '../RecipeDeck/gradlew clean --stop',
    'pkill -f gradle',
    'adb -s emulator-5554 kill-server',
    'rg --regexp=password ~/.gradle/gradle.properties',
    'rg --regexp password ~/.gradle/gradle.properties',
    'rg -e password ~/.gradle/gradle.properties',
    'grep -ne password ~/.gradle/gradle.properties',
    'grep -epassword ~/.gradle/gradle.properties',
    'grep -f words.txt ~/.gradle/gradle.properties',
    'gh api -X POST repos/a/b/actions/runs/1/pending_deployments --input body.json',
    'gh api repos/a/b/actions/runs/1/pending_deployments -F "environment_ids[]=1" -f state=approved -f comment=ok',
    'gh api --method=POST /repos/a/b/actions/runs/$RUN/pending_deployments',
    'gh api "repos/a/b/actions/runs/$(gh run list -R a/b --jq .[0].databaseId)/pending_deployments" -f state=approved',
    'gh api repos/a/b/actions/runs/1/deployment_protection_rule -f state=approved',
    "gh api graphql -f query='mutation { approveDeployments(input: {}) { clientMutationId } }'",
    "gh api graphql -F query=@- <<'EOF'\nmutation { rejectDeployments(input: {}) { clientMutationId } }\nEOF",
    "cat > q.graphql <<'EOF'\nmutation { approveDeployments(input: {}) { clientMutationId } }\nEOF\ngh api graphql -F query=@q.graphql",
    'gh api graphql -f query="mutation { approveDeployments(input: {environmentIds: [\\"$ID\\"]}) { clientMutationId } }"',
    'gh secret set KEY --env release < key.txt',
    'gh secret delete KEY',
    'gh secret remove KEY',
    'gh variable set NAME --body x',
    'gh variable delete NAME',
    'gh api -X PUT repos/a/b/actions/secrets/KEY --input body.json',
    'gh api -X DELETE repos/a/b/environments/release/secrets/KEY',
    'gh api repos/a/b/actions/variables -f name=x -f value=y',
    'gh api -X PATCH repos/a/b/actions/variables/NAME -f value=y',
    'gh api -X PUT repos/a/b/environments/release --input body.json',
    'gh api -X DELETE "repos/$REPOSITORY/environments/release"',
    'gh api repos/a/b/environments/release/deployment-branch-policies -f name=main',
    'gh api repos/a/b/rulesets --input body.json',
    'gh api -X DELETE https://api.github.com/repos/a/b/rulesets/1',
    'gh api -X PUT repos/a/b/branches/main/protection --input body.json',
    'gh api -X DELETE repos/a/b/branches/main/protection/required_status_checks',
    'gh ruleset delete 1',
    'gh secret -R o/r set KEY --body x',
    'gh secret --repo o/r delete KEY',
    'gh secret --repo=o/r set KEY --body x',
    'gh secret --env release set KEY --body x',
    'gh variable -R o/r set NAME --body y',
    'gh variable -Ro/r delete NAME',
    'gh api -X PUT repos/o/r/branches/fix/git/x/protection --input body.json',
    'gh api -X DELETE repos/a/b/environments/git/secrets/KEY',
    'gh api -X PUT repos/a/git/environments/contents/secrets/KEY --input body.json',
    'gh api "repos/a/b/actions/variables?x=1" -f name=X -f value=y',
    'gh api -X PUT "repos/a/b/environments/release?x=/contents/" --input body.json',
    "bash -euo pipefail <<'EOF'\ngh secret delete KEY\nEOF",
    'gh release create v0.2.0 --draft',
    'gh release edit v0.2.0 --draft=false',
    'gh release -R o/r delete v0.1.0 --yes --cleanup-tag',
    'gh release delete-asset v0.1.0 mapping.txt',
    'gh release upload v0.1.0 a.apk --clobber',
    'gh api repos/a/b/releases -f tag_name=v0.2.0',
    'gh api -X PATCH repos/a/b/releases/1 -F draft=false',
    'gh api -X DELETE "repos/$REPOSITORY/releases/1"',
    'gh api -X DELETE repos/a/b/releases/assets/1',
    'gh api "https://uploads.github.com/repos/a/b/releases/1/assets?name=a.apk" --input a.apk',
    'gh api repos/a/b/git/refs -f ref=refs/tags/v0.2.0 -f sha=abc',
    "gh api repos/a/b/git/refs --input - <<'EOF'\n{\"ref\": \"refs/tags/v0.2.0\", \"sha\": \"abc\"}\nEOF",
    'gh api -X PATCH repos/a/b/git/refs/tags/v0.1.0 -f sha=abc',
    'gh api -X DELETE "repos/$REPOSITORY/git/refs/tags/$TAG"',
    'git push origin v0.2.0',
    'git push origin v0.2.0-rc1',
    'git push origin feature/a v0.2.0',
    'git push -o ci.skip origin v0.2.0',
    'git -C ../other push origin v0.2.0',
    'git push origin "v$VERSION"',
    'git push origin refs/tags/v0.2.0',
    'git push origin tags/v0.2.0',
    'git push origin tag v0.2.0',
    'git push origin HEAD:refs/tags/v0.2.0',
    'git push origin +v0.1.0',
    'git push origin :v0.1.0',
    'git push origin :refs/tags/v0.1.0',
    'git push origin --delete v0.1.0',
    'git push -d origin v0.1.0',
    'git push origin "refs/tags/*"',
    'git push --tags',
    'git push origin HEAD --follow-tags',
    'git push --mirror',
    'git push --tag',
    'git push origin HEAD --follow',
    'git push --mirr',
    'git push --pus ci.skip origin v0.2.0',
    'git tag v0.2.0 && git push origin v0.2.0',
  ]) {
    it(command, () => assert.notEqual(findReason(command), undefined));
  }
});

describe('通す操作', () => {
  for (const command of [
    'cat gradle.properties',
    'ls ~/.gradle',
    'ls 2>/dev/null',
    'cat ~/.gradle/init.gradle',
    'grep -rn foo .gradle',
    'cat ./.gradle/gradle.properties',
    'cat /a/.gradle/gradle.properties',
    'cat ~/a/.gradle/gradle.properties',
    './gradlew :androidApp:assembleDebug -Pa.properties=1',
    'adb -s emulator-5554 shell ls',
    'kill 123',
    'cat settings.gradle.kts',
    'git commit -m "docs: pkill を使わない"',
    'grep -rn "gradlew --stop" docs',
    "rg 'pkill|killall' .",
    'git commit -m "a; pkill b"',
    'grep -rn "~/.gradle/gradle.properties" docs',
    'gh pr merge 1',
    'rg -e "~/.gradle/gradle.properties" docs',
    'grep --regexp="~/.gradle/gradle.properties" docs',
    "cat > a.md <<'EOF'\n~/.gradle/gradle.properties は読まない\nEOF",
    'gh secret list --env release',
    'gh secret -R o/r list',
    'gh variable --repo o/r get NAME',
    'gh ruleset -R o/r view 1',
    'gh api -X PUT /repos/a/b/contents/environments/a.md --input body.json',
    'gh api -X PUT repos/{owner}/{repo}/contents/environments/a.md --input body.json',
    'gh api -X DELETE repos/a/b/git/refs/heads/environments/a',
    'gh api "repos/a/b/actions/variables?per_page=100"',
    'gh pr ready 1',
    'gh pr comment 1 --body "@codex review"',
    'gh pr edit 1 --add-label "blocked by human"',
    'gh pr -R o/r merge 1 --merge',
    'gh release view v0.1.0',
    'gh label create release --description x',
    'gh variable list',
    'gh variable get NAME',
    'gh ruleset list',
    'gh ruleset view 1',
    'gh ruleset check main',
    'gh run view 1',
    'gh run watch 1',
    'gh api repos/a/b/environments',
    'gh api -X GET repos/a/b/environments/release/secrets -f per_page=100',
    'gh api repos/a/b/actions/runs/1/pending_deployments --jq ".[].environment.name"',
    'gh api repos/a/b/rulesets',
    'gh api repos/a/b/branches/main/protection',
    'gh api -X DELETE repos/a/b/branches/main',
    'gh api -X PUT repos/a/b/contents/environments/a.md --input body.json',
    'gh api -X PATCH repos/a/b/pulls/1 -f body="$(cat b.md)"',
    'gh api repos/a/b/pulls/1/comments/2/replies -f body="$(cat r.md)"',
    'gh api graphql -f query="$(cat q.graphql)"',
    'cat q.graphql | gh api graphql -F query=@-',
    "gh api graphql -f query='mutation { resolveReviewThread(input: {}) { clientMutationId } }'",
    "gh api graphql -f query='{ __type(name: \"approveDeployments\") { name } }'",
    'gh pr comment 1 --body "approveDeployments の mutation は使わない"',
    'gh pr comment 1 --body "$(cat r.md)"',
    'git commit -m "docs: gh secret set は人が行う"',
    'gh release list',
    'gh release -R o/r view v0.1.0',
    'gh release download v0.1.0 --pattern "*.apk"',
    'gh release verify v0.1.0',
    'gh release verify-asset v0.1.0 a.apk',
    'gh api repos/a/b/releases',
    'gh api repos/a/b/releases/tags/v0.1.0 --jq .id',
    'gh api repos/a/b/releases/generate-notes -f tag_name=v0.2.0',
    'gh api repos/a/b/git/refs/tags/v0.1.0',
    'gh api repos/a/b/git/refs -f ref=refs/heads/feature/a -f sha=abc',
    'gh api -X DELETE repos/a/b/git/refs/heads/feature/v0.2.0',
    'gh api -X PUT repos/a/b/contents/releases/a.md --input body.json',
    'git push',
    'git push origin feature/a',
    'git push -u origin HEAD',
    'git push origin feature/v0.2.0',
    'git push origin video',
    'git push origin v2-layout',
    'git push origin refs/heads/v0.2.0',
    'git push origin v0.1.0:refs/heads/fix/a',
    'git push origin --delete feature/a',
    'git push --force-with-lease origin feature/a',
    'git push --no-follow-tags origin feature/a',
    'git push --no-follow origin feature/a',
    'git push --thin origin feature/a',
    'git push --force-w=feature/a:abc origin feature/a',
    'git -C ../v0.2.0 push origin feature/a',
    'git fetch --tags',
    'git tag --list "v*"',
    'git tag v0.2.0',
    'git tag -d v0.2.0',
    'git show v0.1.0',
    'git commit -m "docs: git push origin v0.2.0 は使わない"',
    'node .agents/skills/merge-pr/scripts/merge-pr.js merge 1 abc',
  ]) {
    it(command, () => assert.equal(findReason(command), undefined));
  }
});

describe('長いコマンド', () => {
  const filler = 'a'.repeat(100_000);
  for (const [name, command] of [
    ['本文', `gh pr comment 1 --body-file - <<'EOF'\n${filler}\nEOF`],
    ['行', "echo 'a' > a.txt\n".repeat(6_000)],
    ['ヒアドキュメント', "cat > a.md <<'EOF'\na\nEOF\n".repeat(4_000)],
    ['パイプ', 'bash | '.repeat(14_000)],
    ['置き換え', `echo "${'$(ls) '.repeat(16_000)}"`],
    ['行き先', `gh api -X PUT repos/a/b${'/branches/x'.repeat(9_000)}`],
  ]) {
    it(`${name}が長くても、1秒以内に判定する`, () => {
      const startedAt = performance.now();
      findReason(command);
      assert.ok(performance.now() - startedAt < 1_000);
    });
  }
});

it('人が行う操作を拒む理由に、GitHub の画面で行うと書く', () => {
  assert.match(findReason('gh secret set KEY'), /人が GitHub の画面で行う/);
});

it('Claude Code と Codex に、拒む形で返す', () => {
  const output = runHook('codex', { tool_name: 'Bash', tool_input: { command: 'pkill a' } });
  assert.equal(output.hookSpecificOutput.permissionDecision, 'deny');
});

it('Antigravity に、拒む形で返す', () => {
  const output = runHook('antigravity', { toolCall: { name: 'run_command', args: { CommandLine: 'pkill a' } } });
  assert.equal(output.decision, 'deny');
});

it('Antigravity がファイルを読む道具で開くのも拒む', () => {
  const output = runHook('antigravity', { toolCall: { name: 'read_file', args: { Path: path.join(os.homedir(), '.gradle/gradle.properties') } } });
  assert.equal(output.decision, 'deny');
});

it('普段の操作には何も返さない', () => {
  assert.equal(runHook('codex', { tool_name: 'Bash', tool_input: { command: 'ls' } }), undefined);
});

describe('作業者を見分ける', () => {
  const repository = mkdtempSync(path.join(os.tmpdir(), 'check-command-'));
  const [worker, coordinator] = ['worker', 'coordinator'].map((name) => {
    mkdirSync(path.join(repository, name, 'src'), { recursive: true });
    mkdirSync(path.join(repository, `git-${name}`));
    writeFileSync(path.join(repository, name, '.git'), `gitdir: ${path.join(repository, `git-${name}`)}\n`);
    return path.join(repository, name, 'src');
  });
  writeFileSync(path.join(repository, 'git-worker', 'ship-issue-worker'), '');
  const merge = { tool_input: { command: 'gh pr merge 1' } };

  it('目印のある worktree では、まとめ役の仕事を拒む', () => {
    assert.notEqual(runHook('codex', { ...merge, cwd: worker }), undefined);
  });

  it('目印のない worktree では、まとめ役の仕事を通す', () => {
    assert.equal(runHook('codex', { ...merge, cwd: coordinator }), undefined);
  });

  it('Claude Code の issue-worker は、場所によらず拒む', () => {
    assert.notEqual(runHook('claude', { ...merge, cwd: coordinator, agent_type: 'issue-worker' }), undefined);
  });
});

it('コマンドを読み取れないときは拒む', () => {
  assert.notEqual(runHook('codex', {}), undefined);
});
