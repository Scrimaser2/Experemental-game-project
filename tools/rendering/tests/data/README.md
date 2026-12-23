# Test data provenance

Both files are byte-identical copies of the Phase 3B.4a.5.5 GL runtime qualification reports:

| File | Source | SHA-256 |
|---|---|---|
| `reference-report.json` | `research/reports/phase3b4a55/raw/gl/reference-report.json` | `cc161a7ed293df6f3a5ec55ad4d7ff4ec710c29913c5adfd8b255c4ce4bac63c` |
| `candidate-report.json` | `research/reports/phase3b4a55/raw/gl/candidate-report.json` | `0cafb11eca7838c408a4f75cca61444097624a17a4b710e5400443e08bf1e3ab` |

The pair comes from two runs of the real LWJGL3/GLFW harness on the same Apple M1 Pro
machine. It is used only as a valid schema/storyline sample; every negative test mutates
a fresh copy, and no test derives its expectations from these reports.
