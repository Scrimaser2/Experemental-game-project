# Headless runtime verification

Fresh `:core:headlessRuntimeQualification` executed as a distinct JVM within the final
root check:

- Default headless fingerprint: `7d4dcedbc90b5e9fb93fc73d9a5e648178438aead4ca159631f0ded1d49367b1`
  (matches the protected pin).
- Classpath isolation retained: the headless classpath contains only the headless test
  classes, Kotlin stdlib, SquidGrid/SquidCore and the Core main classes; no graphics,
  research or test archives.
- Six previous negative controls plus the permitted neutral archive control are part of
  the task implementation and passed in the same execution (wrong fingerprint;
  forbidden graphics; neutral-named Android archive; research archive; test archive;
  unreadable archive).
- No pin was changed; no universal numerical claim.
