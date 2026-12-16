/*
 * ── FieldLens AI · :core:agent-tools (Module 05: Agentic Android Development) ──
 *
 * Week 01 status: empty placeholder so the full module graph from the capstone
 * architecture exists from day one and builds green.
 * Week 05 adds AppFunctions (lookupManualSpec, logMaintenanceTicket, toggleTorch), the HITL confirmation gate, the Decisions API safety/route gate and the AgentRunner orchestrator.
 */
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.fieldlens.core.agenttools"
    compileSdk = 37
    defaultConfig { minSdk = 26 }
}

dependencies {
    api(project(":core:common"))
}
