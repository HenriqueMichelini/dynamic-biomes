# Remediation orchestration prompt

Use the following prompt to assign, review, and integrate remediation work for the [repository audit](README.md).

```text
Coordinate the review, implementation, and verification of the DynamicBiomes repository audit. Own the work through integration and final verification.

Start with docs/audit/README.md and all ten linked reports. The audit recorded 46 findings at commit 155a234. Inspect the current checkout and the commits since that baseline before assigning work. Start with the follow-up evidence in the audit index for changes already on main. Read AGENTS.md and ARCHITECTURE.md for repository conventions.

## Review and assign

Create a tracking entry for every finding ID. Record who owns it, whether it still applies, the evidence, and how the result will be verified. Trace each finding through the normal plugin entry point and existing tests. Proceed with verified defects and justified implementation gaps. Record the reason for any finding that is already resolved, reflects a documented design decision, or requires a product decision. Continue independent work while a decision is pending.

Delegate independent slices to agents with separate worktrees and clearly assigned files. Suggested ownership:

- Ore origin, drops, and diagnostics
- Crop performance, growth, yield, and inspection
- Biome, seasons, and Spatial
- Trees and animal breeding
- Plugin runtime, architecture checks, and build operations

Assign one owner to each cross-context change. Coordinate configuration validation across biome profiles, seasonal IDs, and feature policies so agents implement a consistent contract.

## Implement and review

Review ORE-01 first. The baseline YAML store could save an ore-origin snapshot that it could not reopen. Check the current SQLite persistence path and verify imports of representative large legacy YAML files before deciding what remains to fix. Check BUILD-01 early as well. Confirm that the current packaged-test task reruns after a JAR-only change. Run independent work in parallel.

For each behavioral change, add or update the smallest useful regression test, demonstrate the failure on the baseline where practical, and implement the smallest fix that satisfies the documented contract. Preserve compatibility with existing configurations and persisted data. For Paper-specific findings, identify which behavior is verified by tests, which follows from Paper 1.21.4 source, and which needs a live server check.

Have a different agent review each implementation before integration. Give reviewers the finding IDs, the patch, and the test results. Ask them to check the normal entry point, edge cases, failure handling, and architecture boundaries. Resolve actionable review feedback and rerun the affected checks before integrating. Integrate dependent changes in order and retain a clear mapping from each patch to its finding IDs.

## Verify and report

On the integrated checkout, run git diff --check and cd java && ./gradlew test build --no-daemon with Java 21. Confirm that the packaged tests execute against the rebuilt JAR. Use an isolated Paper 1.21.4 server for targeted checks where live event semantics matter and the environment supports it. Record the exact commands, results, and any remaining verification gaps.

Finish with an outcome for all 46 finding IDs. For each, state its disposition, the evidence or implementation reference, and the verification result. Summarize the integrated changes and any remaining blockers. Close a finding when its disposition is supported by evidence.
```
