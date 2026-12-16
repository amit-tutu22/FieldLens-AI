/*
 * ── FieldLens AI · :core:rag-store (Module 04: Semantic Search & RAG) ──
 *
 * Week 01 status: empty placeholder so the full module graph from the capstone
 * architecture exists from day one and builds green.
 * Week 04 adds MarkdownChunker, the ML Kit Embeddings provider, the AppSearch ManualDocument schema (EmbeddingVector + model signature) and ManualRagRepository.searchManuals(query, topK).
 */
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.fieldlens.core.ragstore"
    compileSdk = 37
    defaultConfig { minSdk = 26 }
}

dependencies {
    api(project(":core:common"))
}
