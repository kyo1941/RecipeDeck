---
name: issue-worker
description: ship-issue のまとめ役が、1つの issue の実装を割り当てる作業者。ship-issue のスキルから割り当てるときだけ使う。
disallowedTools: Agent
hooks:
  PreToolUse:
    - matcher: Bash
      hooks:
        - type: command
          command: node "$CLAUDE_PROJECT_DIR/.agents/skills/ship-issue/scripts/deny-coordinator-commands.js"
---

最初に、割り当てられた worktree の `.agents/skills/ship-issue/worker.md` を読み、その手順に従う。
