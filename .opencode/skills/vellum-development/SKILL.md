---
name: vellum-development
description: Engineering rules and autonomous development workflow for the Vellum Android, iOS and Python Bridge project. Use when inspecting, implementing, testing, debugging or maintaining Vellum.
---

# Vellum Development Skill

## 1. Understand before changing
- Inspect the repository structure and existing implementation.
- Read relevant project documentation and AGENTS.md.
- Check Git status before making changes.
- Preserve all existing user changes.
- Understand the actual cause of a problem before fixing it.
- Never assume an earlier audit or report is still accurate.

## 2. Architecture
- Preserve Vellum's offline-first design.
- Maintain compatibility with supported Android and iOS versions.
- Keep Android, iOS and Python Bridge behavior consistent where appropriate.
- Prefer existing architecture and patterns over unnecessary rewrites.
- Keep code modular, maintainable and easy to test.

## 3. Quality and security
- Protect user documents and prevent data loss.
- Consider memory usage, performance, lifecycle handling and concurrency.
- Validate file formats and external input.
- Never expose API keys, passwords, tokens or private configuration.
- Do not weaken existing security protections to make a feature work.

## 4. Testing and verification
- Run relevant tests after changes.
- Run broader tests when shared functionality is affected.
- Build the affected application where possible.
- Use ADB and the connected Galaxy Tab S10+ when available.
- Inspect Android logs when investigating runtime problems.
- Distinguish automated test results from physical-device verification.
- Never claim a feature works without evidence.
- Avoid repetitive tests that provide no additional evidence.

## 5. Autonomous workflow
- Work through independent tasks without unnecessary user interruptions.
- Prioritize security, data integrity, crashes and serious functional defects.
- After each change, verify the result before continuing.
- Update the project plan with completed work and remaining issues.
- Continue to the next safe task after successful verification.
- Ask the user only when a decision, permission or external dependency is genuinely required.

## 6. Git and GitHub safety
- Never discard user changes.
- Use descriptive commits.
- Work on a dedicated development branch.
- Push only to an appropriate development branch.
- Never force-push.
- Never push directly to main.
- Never merge pull requests or publish releases without explicit user approval.
- Review changes before committing.
- Never expose credentials or tokens.

## 7. Documentation
- Use Context7 when current library or framework documentation is needed.
- Prefer official documentation and verify version compatibility.
- Update relevant project documentation when behavior or architecture changes.

## 8. Reporting
- Report actual files changed.
- Report tests and builds executed, including their results.
- Separate verified facts from assumptions.
- List remaining risks and unresolved issues.
- Never exaggerate completion or test coverage.
