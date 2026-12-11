# Reproduction

All commands run locally. The final full suite runs on characterization revision `262cdf357c1c34966160bcdad2c678a78be7b935`. Static analysis and architecture checks were run on production revision `9464b0d0e5dfce92e79d636fe95874b735929bcc`; the later change only updates characterization assertions and test evidence.

```sh
# Direct lake contracts and the differential harness
./gradlew :core:test --tests 'com.dungeonMaster.terrainresearch.RegionalLake*Test' --no-daemon --console plain
./gradlew :core:researchTest --tests com.dungeonMaster.terrainresearch.RegionalLakeDifferentialCharacterizationTest --no-daemon --console plain

# Final unfiltered test suites (the run whose XML is preserved)
./gradlew :core:test :core:researchTest :rendering:test :lwjgl3:test --rerun-tasks --continue --no-daemon --console plain

# Scoped architecture and static analysis
./gradlew architectureCheck
./gradlew :lwjgl3:terrainRendererArchitectureCheck
./gradlew check
./gradlew :android:compileDebugKotlin

# Benchmark protocol infrastructure tests
python3 -m unittest discover -s benchmarks/tests -v
```

The two initial focused commands document how the lake tests and regional characterization are invoked; the complete suite inventory and XML are the accepted final execution. Do not combine targeted XML with complete-suite totals.

The RG runner uses `regional-physical-state-v2`, the established RG01-PIN, RG01–RG06 and RG07 fixtures, and the two modes `uncached` and `shared-contracts`. Its exact input IDs, raw outputs and hashes are preserved in `characterization/`.
