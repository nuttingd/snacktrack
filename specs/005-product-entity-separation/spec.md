# Feature Specification: Product/Item Entity Separation

**Feature Branch**: `005-product-entity-separation`
**Created**: 2026-02-04
**Status**: Draft
**Input**: User description: "Split FoodEntryEntity into ProductEntity and FoodItemEntity to separate reusable product data from consumption instances"

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Instant Re-logging of Known Products via Barcode (Priority: P1)

A user scans a barcode for a product they've previously logged. The system recognizes the product and instantly creates a new consumption entry referencing the existing product record, without re-running extraction or re-capturing images.

**Why this priority**: This is the core value proposition of the separation. Today, known products are copied field-by-field into a new flat row. With a shared product record, re-scanning is instant, and any future nutrition corrections to the product automatically apply to all past and future consumption entries.

**Independent Test**: Can be fully tested by scanning a barcode for a previously captured product and verifying the daily log shows the new entry immediately with correct nutrition data.

**Acceptance Scenarios**:

1. **Given** a product with UPC "049000042566" already exists with enriched nutrition data, **When** the user scans that barcode, **Then** a new consumption entry is created referencing the existing product without launching the capture flow.
2. **Given** a product with UPC "049000042566" exists, **When** the user scans it on a different date and meal, **Then** the new consumption entry uses the selected date and meal while referencing the same product.
3. **Given** a product exists but its extraction state is FAILED, **When** the user scans that UPC, **Then** the system treats it as a new product and launches the capture flow (only ENRICHED products qualify for instant re-logging).

---

### User Story 2 - New Product Capture and Consumption Logging (Priority: P1)

A user scans a new barcode (or skips barcode) and captures product and nutrition label images. The system creates a product record queued for extraction and a consumption entry referencing it. Extraction processes the product, and once enriched, the nutrition data appears in the daily log.

**Why this priority**: This is the primary onboarding flow for new products. Without it, no products enter the system.

**Independent Test**: Can be fully tested by scanning a new barcode, capturing images, and verifying the product is created, extraction runs, and the daily log updates with nutrition data.

**Acceptance Scenarios**:

1. **Given** the user is on the capture screen, **When** they scan a new UPC and capture product and nutrition images, **Then** a new product record is created with extraction state QUEUED and a consumption entry is created referencing it.
2. **Given** the user skips barcode scanning, **When** they capture product and nutrition images, **Then** a product is created without a UPC and a consumption entry references it.
3. **Given** extraction completes successfully for a product, **When** the daily log refreshes, **Then** the consumption entry shows the enriched product name and nutrition data.
4. **Given** extraction fails for a product, **When** the daily log refreshes, **Then** the consumption entry shows a failed state with the product's error message.

---

### User Story 3 - Daily Log Displays Product-Based Entries (Priority: P1)

The daily summary screen shows consumption entries grouped by meal. Each entry displays the product's name, image, and nutrition data multiplied by the entry's servings count.

**Why this priority**: The daily log is the most-viewed screen. It must correctly display data from the new two-entity structure.

**Independent Test**: Can be fully tested by navigating to a date with entries and verifying product names, images, macro totals, and extraction states display correctly.

**Acceptance Scenarios**:

1. **Given** the user has entries for today, **When** they view the daily summary, **Then** each entry shows the associated product's name, calories multiplied by servings, and macro breakdown.
2. **Given** a product has a product image, **When** the daily log displays its entries, **Then** the product image is shown as the thumbnail.
3. **Given** the user has multiple entries referencing the same product with different servings, **When** they view the daily summary, **Then** each entry shows its own serving-adjusted totals but the product name is the same.
4. **Given** the daily totals card is displayed, **When** the user views it, **Then** totals are the sum of each entry's (product calories * entry servings), (product protein * entry servings), etc.

---

### User Story 4 - Edit Product Nutrition, UPC, and Images (Priority: P2)

A user can view and edit a product's nutrition information, UPC barcode, and images. The product screen shows two image slots (product photo and nutrition label) that can be added, replaced, or removed via the device camera. Changes to a product are reflected in all consumption entries referencing that product.

**Why this priority**: Corrections to extraction results are common. Being able to fix a product once and have it propagate to all entries is a key benefit of the separation. Adding images and UPC to manual products makes them equivalent to captured products.

**Independent Test**: Can be fully tested by editing a product's calories, UPC, and images, then verifying all entries referencing that product show updated totals in the daily log and that the images and UPC persist after save.

**Acceptance Scenarios**:

1. **Given** a user navigates to a product detail screen, **When** they update the product name and calories and save, **Then** the product record is updated.
2. **Given** a product has been updated, **When** the user views any consumption entry referencing that product, **Then** the entry reflects the updated nutrition data.
3. **Given** a user views the product detail screen, **When** they look at the extraction metadata section, **Then** they see provider, model, OCR status, and can trigger reprocessing.
4. **Given** a user views the product detail screen, **When** they enter or edit the UPC field and save, **Then** the UPC is persisted on the product record.
5. **Given** a product has no product photo, **When** the user taps the product photo slot, **Then** the device camera opens and the captured image is saved as the product photo.
6. **Given** a product already has a nutrition label image, **When** the user taps the nutrition label slot, **Then** the device camera opens, the new image replaces the old one, and the old image file is deleted from disk.
7. **Given** a product has a product photo, **When** the user taps the remove button on the product photo slot, **Then** the image is cleared from the product and the file is deleted from disk.

---

### User Story 5 - Item Detail with Editable Consumption Fields (Priority: P2)

A user taps an entry in the daily log and sees a detail screen where they can edit consumption-specific fields (date, meal, servings) while viewing the associated product's nutrition data as read-only.

**Why this priority**: Users need to adjust servings and fix meal assignments without accidentally modifying the shared product data.

**Independent Test**: Can be fully tested by tapping an entry, changing servings from 1 to 2, saving, and verifying the daily log shows doubled nutrition values for that entry.

**Acceptance Scenarios**:

1. **Given** a user taps an entry in the daily log, **When** the item detail screen opens, **Then** the date, meal, and servings fields are editable and the product name and nutrition are displayed read-only.
2. **Given** a user changes servings from 1 to 2 and saves, **When** they return to the daily log, **Then** the entry shows doubled calorie and macro values.
3. **Given** a user is on the item detail screen, **When** they tap "View Product", **Then** they navigate to the product detail screen.

---

### User Story 6 - Manual Entry via Product Picker (Priority: P3)

A user can manually create a consumption entry by searching existing products or creating a new product. Selecting an existing product creates a consumption entry referencing it; creating a new product opens a product creation form.

**Why this priority**: Manual entry is a secondary flow. Most users use camera capture. This story adds convenience for repeat logging without a barcode.

**Independent Test**: Can be fully tested by tapping the manual entry button, searching for an existing product by name, selecting it, choosing meal and servings, and verifying the entry appears in the daily log.

**Acceptance Scenarios**:

1. **Given** the user taps the manual entry button, **When** the product picker screen opens, **Then** they see a searchable list of existing products.
2. **Given** the user types a search query, **When** results update, **Then** products matching by name are displayed.
3. **Given** the user selects an existing product, **When** they choose a meal and servings and confirm, **Then** a consumption entry is created referencing that product.
4. **Given** no matching product exists, **When** the user taps "Create New Product", **Then** a product creation form opens where they can enter nutrition data manually.
5. **Given** a user is creating a new product, **When** they tap the product photo or nutrition label image slot, **Then** the device camera opens and the captured image is saved to the new product.

---

### User Story 7 - Data Migration Preserves Existing Entries (Priority: P1)

When the app updates, all existing food entries are migrated to the new two-entity structure. Products are deduplicated by UPC (keeping the most recently enriched version). Entries without a UPC each become their own product. No data is lost.

**Why this priority**: Existing users must not lose data. Migration correctness is non-negotiable.

**Independent Test**: Can be fully tested by creating a database with known entries (some with shared UPCs, some without), running the migration, and verifying all entries are preserved with correct product references.

**Acceptance Scenarios**:

1. **Given** multiple entries share the same UPC with one ENRICHED and one FAILED, **When** migration runs, **Then** a single product is created using the ENRICHED entry's data, and both entries reference it.
2. **Given** entries have no UPC, **When** migration runs, **Then** each entry gets its own product record.
3. **Given** an entry has extraction metadata (provider, model, OCR flag, GPU offload, resolution), **When** migration runs, **Then** that metadata is preserved on the product record.
4. **Given** an entry has image paths, **When** migration runs, **Then** the product record has the correct nutrition image path and product image path.
5. **Given** the migration completes, **When** the user opens the daily log, **Then** all previously visible entries appear with the same nutrition data as before.

---

### Edge Cases

- What happens when a product is deleted? All consumption entries referencing it are cascade-deleted.
- What happens when the user scans a UPC that exists but has never been enriched (e.g., stuck in QUEUED or EXTRACTING)? The system treats it as a new product and starts a fresh capture flow.
- What happens when two entries share a UPC but have different nutrition data (e.g., both ENRICHED from different extractions)? Migration picks the most recently updated one as the canonical product.
- What happens when the app crashes during migration? The migration runs in a transaction; it either completes fully or rolls back entirely.
- What happens when a user creates a manual product with the same name as an existing product? Both products coexist — deduplication is by UPC only, not by name.
- What happens when the user takes a photo but the camera returns failure? The image slot remains unchanged (no image is added or replaced).
- What happens when the user removes an image that was used by extraction? The image is deleted and the path is cleared. The extraction metadata remains but the image is no longer viewable.
- What happens when a UPC is entered as blank? It is treated as null (no UPC) and does not trigger uniqueness constraints.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: System MUST separate product data (name, nutrition, UPC, images, extraction state) from consumption data (date, meal, servings) into distinct records.
- **FR-002**: System MUST link each consumption entry to exactly one product via a foreign key relationship.
- **FR-003**: System MUST cascade-delete all consumption entries when their referenced product is deleted.
- **FR-004**: System MUST enforce UPC uniqueness across products — no two products may share the same UPC.
- **FR-005**: System MUST recognize previously enriched products by UPC during barcode scanning and allow instant re-logging without re-capturing images.
- **FR-006**: System MUST migrate all existing entries to the new structure without data loss, deduplicating products by UPC.
- **FR-007**: System MUST display consumption entries in the daily log with nutrition values multiplied by the entry's servings count.
- **FR-008**: System MUST provide a product detail screen where users can view and edit product nutrition data, UPC barcode, product photo, and nutrition label image.
- **FR-009**: System MUST provide an item detail screen where users can edit date, meal, and servings while viewing product data as read-only.
- **FR-010**: System MUST provide a product picker for manual entry, allowing users to search existing products by name.
- **FR-011**: System MUST compute daily totals by joining consumption entries with their products and summing (nutrition * servings).
- **FR-012**: System MUST process extraction (queuing, extracting, enriching, failing) at the product level, not the consumption entry level.
- **FR-013**: System MUST allow reprocessing (re-queuing for extraction) of a product from the product detail screen.
- **FR-014**: System MUST display product images as the primary thumbnail in the daily log entry rows.
- **FR-015**: System MUST support creating new products via manual entry, optionally with product photos and nutrition label images captured via the device camera.
- **FR-016**: System MUST allow users to add, replace, or remove product photos and nutrition label images from the product detail screen using the device camera.
- **FR-017**: System MUST delete old image files from disk when a product image is replaced or removed.

### Key Entities

- **Product**: A reusable record representing a food product. Attributes include name, serving size, calories, protein, carbs, fat, UPC (optional, unique when present), product image path, nutrition label image path, extraction state and metadata, and timestamps.
- **Food Item (FoodItemEntity)**: An instance of consuming a product. Attributes include a reference to a product, date, meal, number of servings, and timestamps.
- **FoodItemWithProduct (read model)**: A combined view joining a food item with its associated product, used for daily log display and totals computation.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Scanning a known product's barcode creates a new food item and returns to the daily log within 1 second from barcode detection to daily log display (no extraction delay).
- **SC-002**: All existing entries are preserved through migration — the daily log shows identical nutrition data and entry counts before and after upgrade.
- **SC-003**: Editing a product's nutrition on the product detail screen is reflected in the daily log for all entries referencing that product on the next view.
- **SC-004**: Daily totals (calories, protein, carbs, fat) match the sum of each entry's (product nutrition * servings) within rounding tolerance.
- **SC-005**: Users can find and select an existing product from the product picker within 3 taps from the daily summary screen.
- **SC-006**: The app builds successfully and all unit tests pass after migration and refactor.

## Assumptions

- UPC deduplication during migration uses the most recently updated ENRICHED entry per UPC as the canonical product. If no ENRICHED entry exists for a UPC, the most recently updated entry of any state is used.
- Products without a UPC are always treated as unique, even if they have the same name.
- The product picker search is a simple substring match on product name (no fuzzy search required).
- Cascade delete is the correct behavior for product deletion — users accept that deleting a product removes all associated consumption history.
- Manual product creation does not require images or extraction — users can enter nutrition data directly, but may optionally add images via camera.
- The servings field on consumption entries defaults to 1.0 for new entries.
