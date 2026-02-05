# Feature Specification: Async Capture Queue

**Feature Branch**: `003-async-capture-queue`
**Created**: 2026-02-03
**Status**: Draft
**Input**: User description: "Async capture queue — snap pictures into a queue, async extraction with per-item provider and retry"

## User Scenarios & Testing *(mandatory)*

### User Story 1 — Rapid Multi-Item Capture (Priority: P1)

A user is unpacking groceries and wants to log 8 items quickly. They open the app, tap the camera button, and the capture screen appears with a day/meal selector overlay at the top (defaulting to today and the nearest meal). They snap a photo of the first nutrition label. The moment they take the photo, a food log entry is durably created — saved to the database with the image, selected day, and meal. The camera stays open. They photograph the next label, and the next — each photo instantly creates another food log entry. If they switch the meal selector between snaps (e.g., from "Lunch" to "Dinner"), subsequent photos use the new meal. When they're done snapping, they return to the main screen and see all 8 entries inline in the daily summary under the correct day and meal, in various states: some still extracting, some already showing macros. The entries are real food log entries from the moment of capture — extraction just enriches them with macro data.

**Why this priority**: This is the core value proposition — eliminating the context-switch bottleneck of the current one-at-a-time capture → review → save flow. Without this, the rest of the feature has no purpose.

**Independent Test**: Can be fully tested by opening the camera, taking 3+ photos in succession, returning to the main screen, and verifying each photo appears as a food log entry that progresses through extraction states.

**Acceptance Scenarios**:

1. **Given** the user is on the capture screen with a day/meal selector defaulting to today and the nearest meal, **When** they take a photo, **Then** a food log entry is durably created (image, day, meal saved to database) with extraction status "Queued", and the camera remains active for the next shot.
2. **Given** the user has taken multiple photos, **When** they navigate back to the main screen, **Then** all entries appear inline in the daily summary under their assigned day and meal, showing their current extraction state.
3. **Given** the user is on the capture screen, **When** they change the day or meal selector between photos, **Then** subsequent photos are assigned to the newly selected day and meal.
4. **Given** a food log entry with status "Queued" exists, **When** the system begins extracting macros from it, **Then** its status changes to "Extracting" with a visual indicator.
5. **Given** extraction completes successfully, **When** the user views the main screen, **Then** the entry is enriched with extracted product name, calories, protein, carbs, and fat.
6. **Given** the user takes a photo, **When** they close the app and reopen it, **Then** the food log entry is still present (it was durably saved at capture time) and either extracting or enriched — no data is lost.

---

### User Story 2 — Retry Failed Extraction with Provider Selection (Priority: P1)

A user scanned a label, but the extraction failed (model error, bad image, etc.). The entry appears in the daily summary with a "Failed" state and an error message. The user taps a retry button. A dropdown appears letting them choose a different inference provider (e.g., switch from "On-Device Model" to "Remote Server" or "OCR + On-Device Model"). They select a provider and the entry is requeued for extraction with the new provider. The original image is always available because it was durably saved at capture time.

**Why this priority**: Failures are inevitable with on-device inference. Without retry + provider switching, a failed item is a dead end and the user must re-photograph the label. This is a critical path for usability.

**Independent Test**: Can be tested by triggering a failed extraction (e.g., photograph something that isn't a nutrition label), then using the retry button with a different provider to successfully extract data.

**Acceptance Scenarios**:

1. **Given** a food log entry has failed extraction, **When** the user views it, **Then** the entry shows a "Failed" state with a brief error message and a retry button.
2. **Given** a failed entry, **When** the user taps retry without changing the provider, **Then** extraction is retried using the same provider, reading from the durably stored image.
3. **Given** a failed entry, **When** the user taps the provider dropdown on the retry button, **Then** they see all available providers (Remote Server, On-Device Model, OCR + On-Device Model) and can select one.
4. **Given** the user selects a different provider and confirms retry, **When** the entry is reprocessed, **Then** it uses the newly selected provider for this attempt.
5. **Given** a retry succeeds, **When** the user views the entry, **Then** it is enriched with the extracted macros — the entry that existed since capture is now complete.

---

### User Story 3 — Reprocess Successful Items (Priority: P2)

A user notices that the extracted calories for an entry seem wrong (e.g., 1200 calories for a granola bar). They want to try again — maybe with a different provider or just to see if a second attempt produces better results. They tap a "Reprocess" button on the entry, optionally choose a different provider, and the entry is sent back through extraction using the original image (durably stored since capture). The previous macros remain visible until the new result replaces them.

**Why this priority**: Extraction accuracy isn't guaranteed. Letting users reprocess without re-photographing saves time and gives them control. Depends on the core queue (Story 1) and retry mechanism (Story 2) already existing.

**Independent Test**: Can be tested by successfully extracting an item, tapping reprocess, and verifying the item goes back to "Processing" then returns with new (potentially different) results.

**Acceptance Scenarios**:

1. **Given** a successfully extracted entry, **When** the user views it, **Then** a reprocess button is available alongside the macro display.
2. **Given** the user taps reprocess, **When** a provider dropdown is shown, **Then** they can keep the current provider or switch to a different one.
3. **Given** reprocessing is in progress, **When** the user views the entry, **Then** the previous macros are still visible but the entry shows a "Reprocessing" indicator.
4. **Given** reprocessing completes, **When** the user views the entry, **Then** the macros are updated in-place with the new extraction result.

---

### User Story 4 — View and Manage Captured Image (Priority: P2)

A user wants to see the original photo they took for an entry — maybe to verify it's the right label, or because the extraction failed and they want to check image quality. They tap on the entry's image thumbnail or an expand button and see the full captured photo. They can also delete an entry they no longer want.

**Why this priority**: The image is the source of truth, durably saved since capture. Users need to verify what was captured, especially when extraction fails. Deletion keeps the log tidy.

**Independent Test**: Can be tested by capturing a photo, tapping on the entry to view the full image, and verifying it matches what was photographed. Can also test deleting entries.

**Acceptance Scenarios**:

1. **Given** a food log entry with a captured image exists (any extraction state), **When** the user taps on it, **Then** the full captured image is displayed.
2. **Given** a food log entry exists, **When** the user chooses to delete it, **Then** the entry and its associated image file are removed from the database and storage.
3. **Given** the user views an image for a failed entry, **When** they see the image is blurry or incorrect, **Then** they can delete the entry and re-capture.

---

### User Story 5 — Edit Extracted Items (Priority: P1)

A user has captured several photos. Each entry was saved to the food log the moment the picture was taken. As extraction completes, entries are enriched with macro data. If the user notices incorrect data (e.g., wrong calories), they tap "Edit" to open the review screen, make corrections, and save. The entry has existed since capture — editing just modifies it.

**Why this priority**: Extraction accuracy isn't guaranteed. Without an edit path, inaccurate extractions can't be corrected. This completes the capture → enrich → correct workflow.

**Independent Test**: Can be tested by capturing a photo, waiting for extraction to complete, tapping Edit, adjusting a macro value, saving, and verifying the entry reflects the corrected data.

**Acceptance Scenarios**:

1. **Given** a food log entry has been enriched with extracted macros, **When** the user taps edit, **Then** the review screen opens prefilled with the extracted data, day, meal, and the captured image visible.
2. **Given** the user is on the review screen, **When** they adjust values and tap save, **Then** the food log entry is updated with the corrected data.
3. **Given** an entry is still extracting, **When** the user taps edit, **Then** they can edit the day, meal, or other metadata while extraction continues in the background.

---

### Edge Cases

- What happens when the device runs out of storage while capturing photos? The capture fails with a clear error message. Previously saved entries are unaffected.
- What happens when multiple entries are pending extraction but the on-device model isn't loaded yet? The first entry triggers model loading. Subsequent entries wait in "Queued" state until the model is ready, then extract sequentially.
- What happens when the user switches providers in global settings while entries are extracting? Entries already extracting continue with their assigned provider. New entries and retries use the new default.
- What happens when the app is killed while entries are extracting? On next launch, entries in "Extracting" state revert to "Queued" and are reprocessed automatically. The image and entry were durably saved at capture time, so nothing is lost.
- What happens when the user deletes an entry that is currently extracting? The extraction is cancelled and the entry and its image are removed.
- What happens when there are 50+ entries pending extraction? The daily summary scrolls normally. Oldest entries appear at the bottom. No hard limit.
- What happens when the user deletes an enriched entry? The entry and its image are permanently removed. Since the entry was the food log entry from the start, deletion removes it from the log.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: System MUST allow users to capture multiple photos in succession without leaving the camera screen, with each photo durably creating a new food log entry (image, day, meal saved to database) at the moment of capture.
- **FR-002**: System MUST persist each captured image to device storage as part of the food log entry so it survives app restarts and can be viewed or used for reprocessing at any time.
- **FR-003**: System MUST track extraction state on each food log entry: Queued → Extracting → Enriched/Failed. The entry exists from capture; extraction enriches it with macro data.
- **FR-004**: System MUST process entries with pending extraction asynchronously in the background. On success, the entry is enriched in-place with the extracted data.
- **FR-005**: System MUST display food log entries inline in the daily summary on the main screen with a visual indicator showing extraction state (Queued, Extracting, Failed) for entries not yet enriched. Enriched entries appear as normal food log entries. The main screen layout is not fundamentally changed.
- **FR-006**: System MUST display extracted macro data (product name, calories, protein, carbs, fat) directly in the entry row once extraction completes.
- **FR-007**: System MUST provide a retry action for failed entries that requeues the entry for extraction using the durably stored image.
- **FR-008**: System MUST allow the user to select a different inference provider when retrying or reprocessing an entry, via a dropdown on the retry/reprocess action.
- **FR-009**: System MUST present a combined provider+model selector on the capture screen so the user chooses both provider and model before capturing. The selection is persisted across capture sessions. Unconfigured providers (no remote server connected, no local models downloaded) appear as disabled options.
- **FR-010**: System MUST provide a reprocess action for enriched entries, sending them back through extraction (with optional provider change) using the original image. The previous macros remain visible until the new result replaces them in-place.
- **FR-011**: System MUST allow users to view the full captured image for any food log entry (any extraction state).
- **FR-012**: System MUST allow users to delete any food log entry, cancelling in-progress extraction and removing the image from storage.
- **FR-013**: System MUST provide an "Edit" action on enriched entries that opens the review screen prefilled with the extracted data, day, meal, and captured image, allowing the user to correct values.
- **FR-014**: System MUST recover gracefully from app termination: entries in "Extracting" state revert to "Queued" on next launch and are reprocessed automatically. The entry and image were durably saved at capture time, so no data is lost.
- **FR-015**: System MUST process entries sequentially when using on-device inference (only one model inference at a time), but MAY process remote server entries concurrently.
- **FR-016**: System MUST display a day and meal selector overlay on the capture screen, defaulting to today's date and the nearest meal.
- **FR-017**: System MUST assign the selected day and meal to each food log entry at the moment of capture. The user can change the selection between snaps.
- **FR-018**: System MUST display entries in the daily summary under the day and meal assigned at capture time.
- **FR-019**: System MUST store the selected model name on each food log entry at capture time (`extractionModel` column) so the processor uses the correct model for extraction, even if the global default changes later.
- **FR-020**: System MUST persist the remote model list (fetched on Settings → Connect) so the capture screen can offer remote models without requiring a live connection.
- **FR-021**: System MUST show extraction metadata (provider, model, OCR status) as read-only information on the entry detail/editor screen.
- **FR-022**: Settings screen MUST show only remote server configuration and local model management. Provider/model/OCR selection is handled on the capture screen, not in settings.
- **FR-023**: System MUST provide a configurable capture resolution setting (512, 768, or 1024 pixels) on the capture screen, persisted across sessions. Images are saved at full camera resolution; the setting controls the max dimension used to downscale the image on-the-fly at extraction time before sending to the LLM. The resolution is stored per-entry and displayed as metadata on the review screen.
- **FR-024**: System MUST provide a configurable GPU offload percentage setting on the capture screen (visible when a local provider is selected), persisted across sessions. The setting is stored per-entry and used by the extraction processor when loading the local model. Displayed as metadata on the review screen.

### Key Entities

- **Food Log Entry** (extended): The existing food log entry entity, extended with: captured image reference (durably stored at full camera resolution at capture time), extraction state (Queued, Extracting, Enriched, Failed), assigned provider, assigned model name, OCR flag, GPU offload percentage (for local inference), capture resolution (max dimension for LLM input downscaling), extraction result (product name, serving size, calories, protein, carbs, fat — null until enriched), error message (if failed), number of extraction attempts. The entry is created at photo capture with day, meal, provider, model, resolution, and image. Extraction enriches it with macro data. There is no separate "queue item" entity — the food log entry IS the item from the moment of capture.
- **Captured Image**: The photo taken by the user, stored on device as part of the food log entry. Persisted durably at capture time. Survives app restarts. Available for reprocessing at any time. Deleted when its food log entry is deleted.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Users can capture 5 nutrition labels in under 30 seconds (less than 6 seconds per capture including shutter and save confirmation).
- **SC-002**: All captured entries are visible in the daily summary within 1 second of returning from the camera.
- **SC-003**: Users can retry a failed entry and switch providers in 2 taps or fewer.
- **SC-004**: Enriched entries display all macro values (calories, protein, carbs, fat) directly in the entry row without navigating to a detail screen.
- **SC-005**: No captured photos or entries are lost due to app termination — entries and images are durably saved at capture time and persist until explicitly deleted.
- **SC-006**: From photo capture to enriched food log entry requires zero user interaction — the entry exists from capture and extraction enriches it automatically.

## Assumptions

- The existing review screen and food log (daily summary) continue to work as-is. This feature extends the food log entry entity with an image and extraction state. Entries are created at capture time and enriched asynchronously. The main screen layout is minimally changed — entries pending extraction show status indicators.
- On-device inference is single-threaded (one model inference at a time). Entries using on-device providers are extracted sequentially. Remote server entries may be processed in parallel since they don't share the local model.
- The provider and model for new entries are selected via a combined provider+model dropdown on the capture screen (not in Settings). The selection is sticky across sessions. Per-entry provider/model override also happens on retry/reprocess. Settings only configures server connection and manages local model downloads.
- Entries are date- and meal-scoped at capture time. The capture screen defaults to today and the nearest meal. Entries appear under their assigned day/meal in the daily summary immediately. The user can adjust date and meal via Edit.
- The new flow replaces the current "capture → immediate processing → review" flow. The camera FAB on the main screen now opens the rapid-capture camera. Each photo creates a durable food log entry immediately — there is no separate "queue" entity, only food log entries in various stages of enrichment.
- Images are stored at full camera resolution as JPEG files (rotation-corrected) on the device's app-specific storage. Downscaling to the configured capture resolution happens on-the-fly at extraction time. No cloud backup or sync.

## Clarifications

### Session 2026-02-03

- **Q: How does the queue coexist with the daily food log on the main screen?** A: The queue should not be presented as a separate section. The main screen remains largely unchanged — each captured item appears inline as an entry in the daily summary. A queue item IS the entry itself, shown with status indicators (Queued, Processing, Success, Failed) until the user confirms/saves it. The goal is minimal disruption to the existing main screen layout.
- **Q: Which day's summary should unconfirmed queue items appear under?** A: Date and meal are assigned at capture time. The camera screen has an overlay at the top to select the day and meal. It defaults to today and the nearest meal. Each photo gets that day/meal assignment when the picture is taken. The user can change the selection between snaps.
- **Q: When does the food log entry get "saved"?** A: The food log entry is durably saved the moment the picture is captured — it includes the image, day, and meal from that point. Extraction enriches the existing entry with macro data. There is no separate confirm/save step. The user can tap "Edit" to make corrections if needed.
- **Q: What happens to old unconfirmed queue items?** A: Items persist indefinitely — no automatic cleanup. The app shows a single day at a time so visual clutter isn't an issue. Previous extraction results should be preserved (not deleted) so the user can review them later.
- **Q: Should retry/reprocess also auto-save? How does reprocess interact with the existing food log entry?** A: There is no separate "save" step. The food log entry is durably created at capture time (with image, day, meal). Extraction enriches the existing entry. Retry and reprocess both modify the same entry in-place. The image is always available because it was saved at capture. This means reprocessing from any state (Failed, Enriched) always has the original photo to work from.
