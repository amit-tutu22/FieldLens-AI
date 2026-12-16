# Commenting Guide — code as study notes

FieldLens AI is a learning project: every file should teach the concept it implements.
Follow these conventions in every week.

## 1. File header (every Kotlin / C++ file)

```kotlin
/**
 * ── FieldLens AI · Module NN: <Module name> — <what this file is> ──
 *
 * WHAT: one or two sentences on what the code does.
 * CONCEPT: the underlying idea, explained from first principles (with numbers where possible).
 * WHY THIS DESIGN: the decisions a reader might question, and why they were made.
 * PITFALLS: what goes wrong in practice.
 * REFERENCES:
 *   [Rnn] Short title — full URL
 */
```

Gradle files, `AndroidManifest.xml`, `CMakeLists.txt` and `libs.versions.toml` get the same
treatment: explain why each dependency, permission, flag or native library is there.

## 2. Inline markers

| Marker | Use it for |
|--------|-----------|
| `📘 LEARN:` | A concept that appears exactly on this line (why `TensorBuffer` is reused, why `noBackupFilesDir`). |
| `⚠️ PITFALL:` | A mistake that is easy to make here, and its symptom. |
| `🔬 EXPERIMENT:` | A change for the learner to try, and what to observe. |
| `// TODO(verify-api):` | An alpha/preview API whose exact signature must be confirmed against the docs before use. |

## 3. References

- Cite with `[Rnn]` tags. Every tag must exist in [REFERENCES.md](REFERENCES.md) with a full URL.
- Put the full URL in the file header too, so a reader doesn't need to leave the file.
- Prefer official sources (developer.android.com, developers.google.com, ai.google.dev,
  source.android.com, perfetto.dev, firebase.google.com) over blog posts.

## 4. Kotlin comment gotcha

Kotlin block comments **nest**. A path such as `output/*-data.json` inside a KDoc opens
a new comment and the file fails with "Unclosed comment". Avoid `/*` inside comments.
