# FieldLens AI

An **offline-first hardware diagnostics and field-service copilot for Android**, built
step by step as the capstone of an 8-week *Android AI Engineering* curriculum.
A field technician points the camera at industrial equipment, asks a question, searches
private local repair manuals, triggers device or database actions, and gets interactive
Material 3 troubleshooting cards. Thermal throttling, human-in-the-loop permissions and
cloud fallback keep it running safely.

The project is meant for **learning**: every file explains the concept it implements, with
`📘 LEARN`, `⚠️ PITFALL` and `🔬 EXPERIMENT` comments and `[Rnn]` references. See
[docs/COMMENTING_GUIDE.md](docs/COMMENTING_GUIDE.md) and [docs/REFERENCES.md](docs/REFERENCES.md).

## Curriculum → code map

| Week | Module | Lab | Where | Status |
|------|--------|-----|-------|--------|
| 01 | AI hardware fundamentals | Tensor & memory-bandwidth micro-benchmark | `core/ai-router/.../hardware`, `benchmark/`, Hardware Lab screen | ✅ [notes](docs/weeks/week-01.md) |
| 02 | Managed on-device AI (Gemini Nano / AICore) | Zero-bloat summarizer & prompt streamer | `core/ai-router/.../nano` | ⏳ |
| 03 | Custom inference runtimes (LiteRT, LiteRT-LM) | Quantized Gemma runner | `core/ai-router/.../litert` | ⏳ |
| 04 | Semantic search & RAG | Local private notes QA engine | `core/rag-store` | ⏳ |
| 05 | Agentic Android | Tool calling, AppFunctions, Decisions gating | `core/agent-tools` | ⏳ |
| 06 | Multimodal | CameraX + MediaPipe + A2UI inspector | `app/` | ⏳ |
| 07 | AI performance engineering | Perfetto trace & ADPF thermal throttler | `core/ai-router/.../thermal`, `benchmark/` | ⏳ |
| 08 | Production AI architecture | Hybrid router, Play AI packs, golden eval | `core/ai-router/.../router`, `benchmark/` | ⏳ |

Each week is developed on its own branch (Week 01: `AI-hardware-fundamentals`).

## Architecture

```mermaid
flowchart LR
  subgraph app[":app — Compose UI, CameraX, MediaPipe, A2UI, App Check"]
  end
  subgraph router[":core:ai-router"]
    HW[hardware kernels · W01]
    NANO[Gemini Nano · W02]
    LRT[LiteRT / LiteRT-LM · W03]
    THERM[ADPF ThermalController · W07]
    HYB[FieldLensRouter + Firebase hybrid · W08]
  end
  RAG[":core:rag-store — embeddings + AppSearch · W04"]
  TOOLS[":core:agent-tools — AppFunctions, HITL, Decisions · W05"]
  COMMON[":core:common — Trace helpers"]
  BENCH[":benchmark — microbench, Perfetto, golden eval · W01/07/08"]

  app --> router & RAG & TOOLS
  router & RAG & TOOLS --> COMMON
  BENCH --> router
```

### End-to-end request flow (target, Week 08)

1. **Bootstrap:** App Check starts. The router probes AICore and Decisions API status. If Gemini Nano is missing, it fetches the on-demand `.litertlm` AI pack and starts a LiteRT-LM `Engine`.
2. **Perception and thermal loop:** CameraX frames go to the MediaPipe `ObjectDetector` and a `CompiledModel` defect classifier. The `ThermalController` lowers the workload when thermal headroom reaches 0.85 or more.
3. **Gating and RAG:** One Decisions API prefill checks for safety hazards and picks a route (`LOCAL_RAG`, `DEVICE_TOOL` or `CLOUD_ESCALATION`). The AppSearch semantic search returns the top-3 manual chunks.
4. **Agent and UI:** `AgentRunner` calls tools. Write tools need human-in-the-loop confirmation. The agent emits A2UI JSON, which `A2uiSurface` renders as Material 3 cards.

## Build

Requirements: JDK 17+, Android SDK platform 37.2, NDK 28.2.13676358, CMake 3.22.1.

```bash
./gradlew assembleDebug testDebugUnitTest
```

Device-only labs (physical arm64 phone):

```bash
./gradlew :benchmark:connectedReleaseAndroidTest
```

## Note on preview APIs

Several curriculum artifacts are alpha or developer-preview: ML Kit GenAI Decisions/Agent
APIs, A2UI Compose, `firebase-ai-ondevice`, AppFunctions and Play AI packs. Each week checks
the exact Maven coordinates first. If an artifact doesn't resolve yet, the code keeps the
interface plus a `Fake…` implementation and marks the real call with `TODO(verify-api)`.
