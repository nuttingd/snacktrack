# Feature Specification: Label-Scanning Nutrition Tracker

**Feature Branch**: `001-barcode-nutrition-tracker`
**Created**: 2026-02-03
**Status**: Draft
**Input**: User description: "Nutrition tracker that photographs nutrition labels, extracts data via LLM (local or OpenAI-compatible server), and logs macros — without gamification or diet culture"

## User Scenarios & Testing *(mandatory)*

### User Story 1 — Photograph a Nutrition Label to Log Food (Priority: P1)

A user picks up a packaged food item, opens Macros, and takes a photo of the nutrition facts panel. The app sends the image to a configured LLM server, which extracts the nutrition data (product name, serving size, calories, protein, carbs, fat). The user reviews the extracted values, selects a meal category, adjusts the number of servings if needed, and saves the entry to today's log.

**Why this priority**: This is the core value proposition — point the camera at a label and capture the facts. Without this, there is no app.

**Independent Test**: Can be fully tested by photographing any nutrition label and verifying the extracted data appears, is editable, and saves to the daily log.

**Acceptance Scenarios**:

1. **Given** the user is on the home screen, **When** they tap the capture button and photograph a nutrition label, **Then** the app sends the image to the configured LLM and displays the extracted nutrition facts.
2. **Given** the LLM has returned extracted nutrition data, **When** the user reviews the values and taps save after selecting a meal category, **Then** the entry is recorded in today's log with the confirmed values.
3. **Given** the LLM has returned extracted data, **When** the user notices an incorrect value (e.g., LLM misread "13g" as "130g"), **Then** the user can edit any field before saving.
4. **Given** the LLM has returned extracted data, **When** the user adjusts the serving count to 2 and saves, **Then** the entry is recorded with doubled macro values.
5. **Given** the user photographs a label, **When** the LLM cannot extract nutrition data (unreadable image, non-nutrition-label photo), **Then** the app displays a clear error message and offers manual entry as a fallback.
6. **Given** no LLM server is configured, **When** the user attempts to capture a label, **Then** the app directs the user to configure a server in settings.

---

### User Story 2 — View Daily Nutrition Summary (Priority: P1)

A user opens Macros and immediately sees today's totals: calories, protein, carbs, and fat. Entries are grouped by meal (breakfast, lunch, dinner, snack). They can tap any entry to view its details.

**Why this priority**: Seeing what you've eaten is the other half of the core loop. Logging without visibility is pointless.

**Independent Test**: Can be tested by logging two or more items and verifying the daily totals are correct, entries are grouped by meal, and individual entries are tappable.

**Acceptance Scenarios**:

1. **Given** the user has logged 3 items today across two meals, **When** they open the app, **Then** they see total calories, protein, carbs, and fat summed from all entries, with entries grouped under their meal headings.
2. **Given** the user is viewing the daily summary, **When** they tap an individual entry, **Then** they see the full nutrition breakdown for that item.
3. **Given** the user has logged nothing today, **When** they open the app, **Then** they see zeroed-out totals and an empty state that invites them to capture their first label.

---

### User Story 3 — Configure LLM Server (Priority: P1)

A user opens settings and configures their LLM server by entering a base URL (e.g., `http://192.168.1.100:11434` for a local Ollama instance, or an OpenAI-compatible endpoint). They optionally provide an API key. The app validates the connection and lets the user select a vision-capable model.

**Why this priority**: The app cannot extract nutrition data without a configured LLM. This is a prerequisite for the core flow.

**Independent Test**: Can be tested by entering a valid server URL, verifying the connection succeeds, and selecting a model from the fetched list.

**Acceptance Scenarios**:

1. **Given** the user opens settings, **When** they enter a valid server base URL and tap connect, **Then** the app fetches available models and displays them for selection.
2. **Given** a server requires an API key, **When** the user enters the key and connects, **Then** the key is stored securely and the connection succeeds.
3. **Given** the user enters an invalid or unreachable URL, **When** they tap connect, **Then** the app displays a clear connection error with the failure reason.
4. **Given** a server is configured, **When** the user selects a model, **Then** that model is used for all subsequent label extractions.

---

### User Story 4 — Manual Food Entry (Priority: P2)

A user eats something without a label (home-cooked meal, restaurant, farmers market). They open Macros and manually enter the item name, calories, protein, carbs, fat, and select a meal category. The entry appears in today's log like any label-scanned item.

**Why this priority**: Not everything has a label. Without manual entry, the daily log has gaps that undermine trust in the totals.

**Independent Test**: Can be tested by creating a manual entry and verifying it appears in the daily summary with correct totals.

**Acceptance Scenarios**:

1. **Given** the user taps the manual entry option, **When** they enter "Chicken salad" with 450 cal, 35.0g protein, 20.0g carbs, 25.0g fat, select "Lunch", and save, **Then** the entry appears in today's log under the Lunch heading with those exact values.
2. **Given** the user is entering data manually, **When** they leave a required field empty (calories), **Then** the app indicates the field is required and does not save.
3. **Given** the user has both scanned and manual entries, **When** they view the daily summary, **Then** all entries are displayed together with correct combined totals.

---

### User Story 5 — View Past Days (Priority: P2)

A user wants to look back at what they ate yesterday or last week. They navigate to a previous date and see the same summary view — totals and entries grouped by meal.

**Why this priority**: Reviewing history gives the log its long-term value. Without it, the data disappears after midnight.

**Independent Test**: Can be tested by logging items on multiple days and navigating between dates to verify correct data per day.

**Acceptance Scenarios**:

1. **Given** the user is on the daily summary, **When** they navigate to a previous date, **Then** they see that day's totals and logged entries grouped by meal.
2. **Given** the user navigates to a date with no entries, **When** the view loads, **Then** they see zeroed-out totals and an empty state.
3. **Given** the user is viewing a past day, **When** they tap an entry, **Then** they see the full nutrition breakdown for that item.

---

### User Story 6 — Edit or Delete a Logged Entry (Priority: P3)

A user realizes they logged the wrong serving count or added an item by mistake. They tap the entry, edit the serving count (or any field) or delete it entirely, and the daily totals update immediately.

**Why this priority**: Mistakes happen — both human and LLM. If users can't correct errors, they stop trusting the totals.

**Independent Test**: Can be tested by editing an entry's serving count and verifying totals update, then deleting an entry and verifying it is removed from the log.

**Acceptance Scenarios**:

1. **Given** the user taps a logged entry, **When** they change the serving count from 1 to 3 and save, **Then** the entry's macro values update to reflect 3 servings and daily totals recalculate.
2. **Given** the user taps a logged entry, **When** they choose to delete it and confirm, **Then** the entry is removed and daily totals recalculate.

---

### Edge Cases

- What happens when the photo is blurry or poorly lit? The app shows a clear message that the image couldn't be read and offers to retake or enter manually.
- What happens when the label is partially obscured or the photo only captures part of it? The LLM extracts whatever fields it can; missing fields are marked "not available" and the user can fill them in before saving.
- What happens when the LLM returns obviously wrong values (e.g., 50,000 calories)? The user reviews and corrects all values before saving. The app does not auto-save LLM output.
- What happens when the LLM server is unreachable mid-request? The app displays a connection error and preserves the captured image so the user can retry without retaking the photo.
- What happens when the user photographs something that is not a nutrition label? The LLM returns an error or empty extraction; the app shows "could not find nutrition data in this image" and offers manual entry.
- What happens when the user's device does not have a camera? Hide the capture button and surface manual entry as the primary action.
- What happens when local storage is full and the app cannot save a new entry? Display an error explaining the issue rather than silently failing.
- What happens when the LLM request takes a long time? Show a loading indicator with the option to cancel and fall back to manual entry.
- What happens when the LLM returns malformed or non-JSON output? Treat it as an extraction failure — show an error and offer retry or manual entry. Preserve the captured image.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: System MUST capture a photo of a nutrition label using the device camera.
- **FR-002**: System MUST send the captured image to a user-configured LLM server (OpenAI-compatible API with vision support) with a system prompt requesting structured JSON output, and extract: product name, serving size, calories, protein, carbohydrates, and fat.
- **FR-003**: System MUST display extracted values for user review and allow editing of any field before saving.
- **FR-004**: System MUST allow users to adjust the number of servings before saving an entry, with macro values scaling proportionally.
- **FR-005**: System MUST require the user to select a meal category (breakfast, lunch, dinner, or snack) before saving any entry.
- **FR-006**: System MUST persist all logged entries locally on the device, organized by date and grouped by meal.
- **FR-007**: System MUST display a daily summary showing total calories, protein, carbohydrates, and fat for the selected date, with entries grouped by meal.
- **FR-008**: System MUST support manual entry of food items with name, serving size, calories, protein, carbohydrates, and fat fields.
- **FR-009**: System MUST allow users to navigate between dates to view past daily summaries and entries.
- **FR-010**: System MUST allow users to edit any field of a logged entry and recalculate totals.
- **FR-011**: System MUST allow users to delete a logged entry with confirmation and recalculate totals.
- **FR-012**: System MUST provide a settings screen where the user can configure an LLM server (base URL, optional API key, model selection).
- **FR-013**: System MUST securely store API keys on-device (encrypted).
- **FR-014**: System MUST fetch and display available models from the configured server's `/v1/models` endpoint.
- **FR-015**: System MUST display a clear error when the LLM cannot extract nutrition data, with a fallback path to manual entry.
- **FR-016**: System MUST preserve the captured image when the LLM request fails so the user can retry without retaking the photo.
- **FR-017**: System MUST NOT include any gamification elements — no streaks, points, badges, goals, or social comparison features.

### Key Entities

- **Food Entry**: A single logged item for a specific date. Includes product name, serving size, number of servings, calories (whole number), protein (one decimal), carbohydrates (one decimal), fat (one decimal), meal (breakfast, lunch, dinner, or snack), source (label-scan or manual), and timestamp.
- **Server Configuration**: Single LLM server configuration (not multi-profile). Includes base URL, whether an API key is set, selected model, and request timeout.
- **Daily Log**: A collection of food entries for a single calendar date, grouped by meal (breakfast, lunch, dinner, snack), with computed totals for calories, protein, carbohydrates, and fat (per-meal and per-day).

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Users can photograph a label and see extracted nutrition facts within 10 seconds (from capture to data displayed), dependent on LLM server response time.
- **SC-002**: Users can log a food item (label-scan or manual) in under 30 seconds from opening the app.
- **SC-003**: Daily summary totals are always arithmetically correct — the sum of all entry values equals the displayed totals with zero discrepancy.
- **SC-004**: Users can review and correct every LLM-extracted value before it is saved — no auto-saving of unconfirmed data.
- **SC-005**: The app gracefully handles LLM server unavailability, always offering manual entry as a fallback.

## Clarifications

### Session 2026-02-03

- Q: What numeric precision for macro values? → A: Whole numbers for calories, one decimal place for grams (e.g., 250 cal, 12.5g protein).
- Q: Should entries be grouped by meal within a day? → A: Required meal selection (breakfast, lunch, dinner, snack) before saving an entry.
- Q: Data retention and bulk deletion? → A: Data persists indefinitely. Individual entry deletion only (no bulk clear in MVP).
- Q: Single or multiple LLM server profiles? → A: Single server profile only — one base URL, one API key, one model at a time.
- Q: How should LLM extraction output be structured? → A: Structured JSON response — app requests JSON via system prompt, parses the returned JSON object.

## Assumptions

- The app communicates with an OpenAI-compatible API that supports vision/image inputs. The user is responsible for running or having access to a suitable server (e.g., Ollama with a vision model, OpenAI API, or any compatible endpoint). The app does not bundle or manage the LLM itself.
- Reusable patterns from Pocket LLM (same developer) are available: Ktor+OkHttp networking, OpenAI API models, image compression, server profile management, encrypted API key storage.
- Nutrition data focuses on the four core macros: calories, protein, carbohydrates, and fat. Micronutrients (vitamins, minerals, sodium, fiber, sugar) are out of scope for this initial feature but the data model should not preclude adding them later.
- All data is stored locally on-device. There is no user account, cloud sync, or multi-device support in this scope. Data persists indefinitely; no bulk clear or auto-deletion in MVP.
- The app does not set or track nutritional goals or targets. It records reality.
- Serving size is displayed as-is from the label (e.g., "1 cup", "28g"). The app does not convert between units.
- There is no third-party food database. All nutrition data comes from the label image via LLM extraction.
