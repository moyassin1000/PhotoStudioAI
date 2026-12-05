# Photo Studio AI — V1.7 Build 8
Permanent release-signing configuration; pinned certificate verification for APK and AAB. Owner must configure four Actions secrets before signed artifacts are produced. Video Composition import conflict repaired. CI pending. See docs/SIGNING.md.

# Photo Studio AI — V1.6 Build 7
Build 6 CI passed. Build 7 adds local video tools, subscription integration and configurable AdMob. Debug uses test ads; release ads disabled without valid IDs. No products created, no real ads or purchases activated. Client-side Play entitlement requires server validation before production. Build/device validation pending.

# Photo Studio AI — V1.5 Build 6
Build 5 CI succeeded. Build 6 unifies button styling, adds navigation history, automatically commits pending intensity before leaving an adjustment, saves a recovery draft before returning home, and retains the active editing session in memory. Back during processing is intercepted. Navigation and draft device verification pending. Undo is separate. No paid services.

# Photo Studio AI — V1.4 Build 5
Build 4 CI verified. Build 5 redesigns navigation, keeps photo visible, groups existing tools and adds live 0–100% adjustment preview with full working-image apply. Advanced AI still requires configured self-hosted backend. Device and Build 5 CI verification pending.

# Photo Studio AI — V1.3 Build 4
Build 3 CI succeeded (APK, unsigned AAB, lint and unit tests). Build 4 adds source for preview-quality camera, ordered multi-page PDF, grayscale document cleanup, local automatic recovery draft (up to two bounded history snapshots), custom margin crop, circle crop, tilt, flattenable image overlay, four social/product templates, palette extraction and HEX copy. Previous features retained. No paid services or production ads. Advanced AI requires a compatible self-hosted server, model weights and configuration; not deployed. Build 4 and device behavior pending validation. Draft is bounded, not full history; overlay is flattened, not a full layer stack; camera uses preview resolution; document tool has no automatic perspective correction. See server/README.md and docs/FEATURE_STATUS.md.
# Photo Studio AI — V1.2 Build 3
Commercial Android editor; public development repository. No production ads, paid API, or credentials.
Added source: private saved project snapshots (original + edited), collage up to 9 images, batch enhancement/portrait cutout/resize/JPEG export, test rewarded and interstitial ads, explicit opt-in HTTPS AI gateway and optional self-hosted Python prototype for neural upscale/inpainting/generative restoration/colorization/text editing/generation/Arabic OCR. Advanced tools disabled without endpoint and token; no model weights or running server included. Test reward credits are demonstration only; no production monetization. Existing local tools retained.
Build 2 failed before Gradle because sdkmanager was not on PATH; CI now finds SDK manager directly and skips installation if SDK present. Compilation, tests and device behavior pending. Input 2048px cap remains. Saved snapshots retain original and edited bitmaps, not full edit history. No complete cloud admin dashboard; status endpoint only. No publish-ready signed AAB.
See server/README.md and docs/FEATURE_STATUS.md.
