# Architecture tests

- `./gradlew architectureCheck`: PASS. Existing gate reported 74 spatial, 36 streaming, 2 regional provider and 21 canonical terrain compiled classes and scanned core/framework classpaths; root layout and project dependency checks passed.
- The new `RegionalElevationFieldBuilder` is not currently in a geography/hydrology auto-discovered architecture scope. New automatic class discovery for geography and hydrology was NOT implemented.
- No new negative fixture for forbidden computational-stage dependencies was added or executed.
- Existing architectureCheck success is repository gate evidence, not proof that the new computational-stage architecture rules are enforced.
