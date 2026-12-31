## Summary

<!-- Describe what this PR changes and why. -->

## Related Issue

<!-- e.g. Fixes #123 or Refs #123 -->

## Verification

<!-- List the commands and checks you ran locally. -->

- [ ] `./gradlew jar -PskipHandbook=1` (or `sh gradlew jar -PskipHandbook=1`)
- [ ] Relevant unit tests (`sh gradlew test --tests "..." -PskipHandbook=1`)

## Checklist

- [ ] Changes are scoped to this issue/feature (no unrelated formatting sweeps)
- [ ] Regression tests added or updated where applicable
- [ ] No local runtime files committed (`config.json`, `resources/`, `logs/`, `grasscutter-*.jar`)
