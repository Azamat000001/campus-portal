# Synthetic data and repository history

The SQL demo fixtures and historical screenshots contain plausible names beside academic and financial records. Matching a fixture does not establish the provenance of its underlying name or records. Keep the repository private until the owner confirms provenance or a sanitized publication path is approved.

## Replacement and verification

1. Inventory fixtures, docs, screenshots and generated artifacts in the entire reachable history. Keep the existing repository local and preserve its backup.
2. In a disposable demo database, generate names such as Synthetic Student 001, non-deliverable example.invalid addresses, deterministic grades and contract amounts. Never copy an institutional database. Recreate screenshots from the fresh schema and verify every displayed name, address and record.
3. A new sanitizing commit leaves the old blobs reachable from its parents. If provenance cannot be established, obtain explicit approval either to publish a clean export in a separate GitHub repository history or to rewrite a disposable clone while preserving the original local history. Recheck all branches, tags and objects reachable from the actual refs proposed for publication.
4. Extract demo fixtures and publication screenshots in the approved repository, rerun content and secret scans, and review publication diffs. Publish only after owner approval.
