# ION

- Check the current branch and working changes. Start with the relevant symbol, callers and nearest tests. Expand only when evidence points elsewhere. Preserve unrelated work.
- Trace battery data through sampling, session aggregation and display. Preserve units, charging direction and dual-cell handling. Distinguish unavailable data from zero. Check permission loss, monitor stop and alert rearming where relevant. Preserve saved history and use existing yellow ION tokens.
- Prefer a focused change using existing patterns. Avoid extra polling, dependencies and unrelated formatting. Keep device-specific assumptions explicit.
- For code changes, run the narrowest meaningful check first. Use `./gradlew :app:testDebugUnitTest --tests 'fully.qualified.TestClass'` for a known unit class. On Windows use `.\gradlew.bat`. Broaden for shared paths or release risk. Reuse unchanged results. For docs alone check the diff and referenced paths.
- Use only relevant workflows under `.agents/skills/`. Report the outcome, evidence and unverified risks briefly. Never claim device behavior from compilation alone.
