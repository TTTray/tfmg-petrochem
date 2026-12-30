# TFMG Petrochemical Works

Start with DEVELOPMENT.md and the shared local coordination file at ../development/SESSION.md. Read the relevant numbered entries in ../development/playtests/petro-fix-list.md before changing behavior. Older notes in ../development/claude describe past releases and old locations. Use the current checkout for edits.

## Working together

- Read docs/handoff/README.md and the page of your area. Bring that page up to date with every piece of work, and push your branch to GitHub when you stop.
- Check git status -sb, git worktree list and the current HEAD. Record the task numbers, files and branch in SESSION.md before editing. Pick disjoint tasks. Keep generated assets under one editor at a time.
- Codex integrates in tfmg-petrochem on development/playtest-3. Claude works in tfmg-claude on claude/playtest-3. Both share one Git database. Commit focused changes on your own branch. Hand off commit IDs, tests and remaining risks. Merge reviewed commits on the integration branch, then fast-forward the clean secondary branch before the next assignment.
- Keep local evidence, worlds and dependency JARs outside source control. Keep Ports & Freight independent. Preserve optional compatibility. Do not deploy to clients, servers or existing worlds without Trey's approval.
- Use the existing tools to generate assets. Modify generators and language fragments, then inspect the diff. Do not import assets from other mods. Preserve IDs, old saves and existing pipeline behavior. Test real placement and click order in both directions.
