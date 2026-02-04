# Research: Product/Item Entity Separation

**Feature Branch**: `005-product-entity-separation`
**Date**: 2026-02-04

## R-001: Room Migration Strategy for Table Split

**Decision**: Use a single `MIGRATION_7_8` with raw SQL executing within Room's migration framework. Create new tables, populate via INSERT...SELECT with dedup logic, drop old table.

**Rationale**: Room migrations run inside a database transaction automatically. Raw SQL gives full control over the dedup logic (GROUP BY + correlated subquery) which Room's annotation processor cannot express. The existing codebase already uses this pattern (see `MIGRATION_1_2` through `MIGRATION_6_7`).

**Alternatives considered**:
- Destructive migration (fallback): Rejected — users lose all data.
- Multi-step migration (7→8→9): Rejected — unnecessary complexity, single migration is atomic and cleaner.
- AutoMigration: Rejected — Room AutoMigration cannot handle table splits or data transformations.

## R-002: UPC Deduplication During Migration

**Decision**: For entries sharing a UPC, select the most recently updated ENRICHED entry as the canonical product. If no ENRICHED entry exists for a UPC, use the most recently updated entry of any state. Entries without UPC each become their own product.

**Rationale**: ENRICHED entries have verified nutrition data. Preferring the most recent ensures corrections are captured. Non-UPC entries cannot be reliably deduplicated by name (different products may share names).

**Alternatives considered**:
- Deduplicate by name: Rejected — product names from extraction are noisy and can collide across different products.
- Keep all entries as separate products even with matching UPC: Rejected — defeats the purpose of the separation.

## R-003: Room @Relation for Joined Queries

**Decision**: Use Room's `@Embedded` + `@Relation` for `FoodItemWithProduct` read model. Use `@Transaction` on DAO queries returning this type.

**Rationale**: Room's `@Relation` annotation handles the JOIN automatically and is the idiomatic approach. `@Transaction` ensures the two queries (items + products) are consistent. This pattern is well-documented and stable in Room.

**Alternatives considered**:
- Manual JOIN queries returning a flat DTO: Rejected — more boilerplate, harder to maintain.
- DatabaseView: Rejected — more rigid, doesn't work as cleanly with @Relation.

## R-004: Foreign Key CASCADE Delete Behavior

**Decision**: Use `onDelete = ForeignKey.CASCADE` so deleting a product automatically deletes all associated food items.

**Rationale**: A food item has no meaning without its product. The spec explicitly calls for cascade delete. SQLite enforces this at the database level, which is more reliable than application-level cleanup.

**Alternatives considered**:
- SET NULL on delete: Rejected — food items with null productId would be orphaned and meaningless.
- Application-level delete: Rejected — error-prone, race conditions possible.

## R-005: Daily Totals Query with JOIN

**Decision**: Compute daily totals via a SQL JOIN between `food_items` and `products` with `SUM(p.calories * i.servings)`.

**Rationale**: Pushes computation to SQLite which is efficient for aggregation. Avoids loading all entities into memory. Room supports this via `@Query` with raw SQL.

**Alternatives considered**:
- Compute in ViewModel from loaded list: Rejected — inefficient for large datasets, duplicate logic.
- Denormalize totals on food_items: Rejected — stale when product is edited.

## R-006: ExtractionProcessor Refactor Scope

**Decision**: ExtractionProcessor changes from operating on `FoodEntryEntity` to `ProductEntity`. The `currentEntryId` StateFlow becomes `currentProductId`. Queue observation moves from `getQueuedEntries()` to `getQueuedProducts()`.

**Rationale**: Extraction produces product-level data (name, nutrition, images). Processing at the product level means a product is extracted once and all items referencing it benefit. The processor's interface barely changes — just the entity type.

**Alternatives considered**:
- Keep extraction at entry level and sync to product: Rejected — adds complexity, defeats purpose.
- Create a separate ProductExtractionProcessor: Rejected — would duplicate most of the existing processor logic.
