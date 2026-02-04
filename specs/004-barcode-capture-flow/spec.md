# Feature Specification: Barcode-First Multi-Step Capture Flow

**Feature Branch**: `004-barcode-capture-flow`
**Created**: 2026-02-04
**Status**: Draft
**Input**: User description: "Add barcode scanning and document scanner pre-processing with a multi-step capture flow: barcode scan first (short-circuit if product exists), then product image capture (for name), then nutrition facts capture (for nutrition data). Three captures total per new product."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Barcode Scan with Known Product (Priority: P1)

A user wants to log a packaged food item they've scanned before. They tap the camera button, scan the barcode on the product, and the system recognizes the UPC from a previously logged entry. The system immediately creates a new entry pre-filled with the known product name and nutrition data, skipping the product image and nutrition facts captures entirely. The user is returned to the daily summary with the entry already populated.

**Why this priority**: Repeat purchases are the most common grocery scenario. Eliminating all photo captures for known products makes logging near-instant and removes LLM inference cost entirely.

**Independent Test**: Can be fully tested by scanning a barcode that matches an existing enriched entry. Delivers instant food logging without any image capture or extraction.

**Acceptance Scenarios**:

1. **Given** a previously enriched entry with UPC "012345678905" exists, **When** the user scans a barcode that decodes to "012345678905", **Then** a new entry is created for today with the same product name, serving size, and nutrition values, and the user is returned to the daily summary.
2. **Given** a previously enriched entry with UPC "012345678905" exists, **When** the user scans that barcode, **Then** the new entry's extraction state is set to ENRICHED immediately (no queuing or extraction needed).
3. **Given** multiple enriched entries share the same UPC, **When** the user scans that barcode, **Then** the most recently updated entry's nutrition data is used as the source.

---

### User Story 2 - Barcode Scan with New Product (Priority: P1)

A user scans a barcode for a product they haven't logged before. After the barcode is captured, the system prompts them to take a photo of the front of the product (for the product name), then a photo of the nutrition facts label (for nutrition data). The system stores the UPC and processes both images through the extraction pipeline — the product image provides the product name, the nutrition facts image provides calorie and macro data.

**Why this priority**: This is the core new-product flow and the primary feature being built. It establishes the three-step capture pattern.

**Independent Test**: Can be tested by scanning any barcode not previously logged, then capturing two photos. Delivers structured multi-image extraction with barcode association.

**Acceptance Scenarios**:

1. **Given** no existing entry has UPC "098765432101", **When** the user scans that barcode, **Then** the system stores the UPC and advances to the product image capture step.
2. **Given** the user has scanned a new barcode, **When** they capture the product front image, **Then** the system stores the image and advances to the nutrition facts capture step.
3. **Given** the user has captured both images, **When** processing completes, **Then** the entry has a product name (from the product image) and nutrition values (from the nutrition facts image), both associated with the scanned UPC.
4. **Given** the user is on the product image step, **When** they capture the photo, **Then** the document scanner pre-processes the image (perspective correction, edge detection) before saving.
5. **Given** the user is on the nutrition facts step, **When** they capture the photo, **Then** the document scanner pre-processes the image before saving.

---

### User Story 3 - Skip Barcode (No Barcode Available) (Priority: P2)

A user wants to log a food item that doesn't have a barcode (e.g., deli counter item, restaurant food, loose produce). They tap a "Skip" option on the barcode scanning step, which advances them directly to the product image capture, followed by the nutrition facts capture. The entry is created without a UPC.

**Why this priority**: Not all food has barcodes. Users must have a way to bypass barcode scanning and still use the two-image capture flow.

**Independent Test**: Can be tested by tapping Skip on the barcode step, then capturing two photos. Delivers the same two-image extraction without barcode association.

**Acceptance Scenarios**:

1. **Given** the user is on the barcode scanning step, **When** they tap Skip, **Then** the system advances to the product image capture step with no UPC stored.
2. **Given** the user skipped barcode scanning, **When** both images are captured and processed, **Then** the entry is enriched with product name and nutrition data but has no UPC.

---

### User Story 4 - Document Scanner Pre-Processing (Priority: P2)

When capturing the product image or nutrition facts label, the system applies document scanning pre-processing to improve image quality before sending to the extraction pipeline. This includes perspective correction (de-warping angled photos) and automatic edge detection to crop to the label boundaries.

**Why this priority**: Improves extraction accuracy for both local and remote LLM providers by normalizing image quality. Reduces noise, cropping irrelevant background, and correcting perspective distortion.

**Independent Test**: Can be tested by capturing a nutrition label at an angle and verifying the saved image is perspective-corrected and cropped to the label.

**Acceptance Scenarios**:

1. **Given** the user captures a nutrition label photo at an angle, **When** the document scanner processes it, **Then** the saved image is perspective-corrected to a rectangular view.
2. **Given** the document scanner cannot detect clear document edges, **When** the capture is taken, **Then** the system saves the original uncropped image as a fallback and proceeds normally.

---

### Edge Cases

- What happens when the barcode is unreadable or damaged? The scanner continues attempting; the user can tap Skip to bypass.
- What happens when the user cancels mid-flow (e.g., after barcode but before product image)? Any partially created entry is discarded; no orphaned data remains.
- What happens when two different products share the same UPC? The system uses the most recently updated enriched entry. Users can edit nutrition values if incorrect.
- What happens when the camera permission is denied? The app follows its existing permission request flow; barcode scanning and image capture both require camera access.
- What happens if the document scanner fails? The system falls back to saving the raw captured image without pre-processing.
- What happens when the user rotates the device mid-capture flow? The current step is preserved; the flow does not restart.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: System MUST scan and decode UPC/EAN barcodes using the device camera in real-time.
- **FR-002**: System MUST look up scanned barcodes against previously enriched entries stored locally to determine if the product is known.
- **FR-003**: When a known product is found via barcode, system MUST create a new entry pre-filled with the matched product's name, serving size, and nutrition data without requiring additional captures.
- **FR-004**: When a barcode is not found locally, system MUST store the UPC and guide the user through a two-step image capture: product front image, then nutrition facts label.
- **FR-005**: System MUST apply document scanner pre-processing (perspective correction, edge cropping) to captured product and nutrition label images before saving.
- **FR-006**: System MUST fall back to saving the raw image when document scanner pre-processing cannot detect clear edges.
- **FR-007**: System MUST provide a Skip option on the barcode scanning step for products without barcodes.
- **FR-008**: System MUST extract the product name from the product front image and nutrition data from the nutrition facts image as separate extraction steps.
- **FR-009**: System MUST associate the scanned UPC with the created entry so future scans of the same barcode can short-circuit.
- **FR-010**: System MUST discard partially created entries if the user cancels the capture flow before completing all steps.
- **FR-011**: System MUST display clear step indicators showing the user which capture step they are on (barcode → product image → nutrition facts).
- **FR-012**: System MUST allow users to go back to a previous step in the capture flow to re-take a photo or re-scan.
- **FR-013**: The new three-step capture flow MUST fully replace the existing single-capture flow. The camera button always launches the barcode → product image → nutrition facts flow. Users who want to skip barcode scanning use the Skip button within the flow.

### Key Entities

- **Product (via UPC)**: A unique product identified by its UPC barcode. Associated with one or more food entries. Key attributes: UPC code, product name, serving size, nutrition values (calories, protein, carbs, fat). Acts as a local cache for barcode lookups.
- **Food Entry**: An individual logged food item for a specific date and meal. Now includes an optional UPC reference, an optional product front image path (in addition to the existing nutrition label image path), and a capture step indicator.
- **Capture Session**: A transient multi-step workflow that tracks progress through barcode scan → product image → nutrition facts image. Not persisted to the database — exists only in-memory during the capture flow.

## Assumptions

- Barcode lookup is local-only (against previously logged entries). No external product database (Open Food Facts, USDA, etc.) is queried in this feature. External lookups may be added in a future feature.
- The document scanner pre-processing runs on-device and does not require network access.
- The existing provider/model/OCR settings are still configured before starting the capture flow.
- A "known product" match requires at least one previously ENRICHED entry with the same UPC. Entries in QUEUED, EXTRACTING, or FAILED states are not used for short-circuit matching.
- When short-circuiting from a known barcode, the new entry copies nutrition data but does not store an image (no photo was taken).
- The product front image and nutrition facts image are stored as separate image files, both associated with the same entry.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Users can log a previously scanned product in under 5 seconds (barcode scan → entry created).
- **SC-002**: The three-step capture flow (barcode → product image → nutrition facts) completes in under 30 seconds for a new product, excluding extraction processing time.
- **SC-003**: Document scanner pre-processing produces a cropped, perspective-corrected image for at least 80% of clearly bordered nutrition labels.
- **SC-004**: Barcode scanning detects and decodes standard UPC-A, UPC-E, EAN-8, and EAN-13 barcodes within 2 seconds when the barcode is clearly visible.
- **SC-005**: Known-product short-circuit eliminates all LLM extraction cost for repeat products, reducing per-entry processing to zero for previously scanned items.
- **SC-006**: Users can skip barcode scanning and still complete the two-image capture flow without confusion or dead ends.
