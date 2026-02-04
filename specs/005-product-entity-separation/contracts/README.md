# Contracts: Product/Item Entity Separation

This feature is a local Android app with no external API. There are no REST/GraphQL contracts.

The internal contracts are defined by the Room DAO interfaces:

## ProductDao Contract

| Operation | Input | Output | Notes |
|-----------|-------|--------|-------|
| insertProduct | ProductEntity | Long (product ID) | Suspend, returns auto-generated ID |
| updateProduct | ProductEntity | Unit | Suspend |
| deleteProduct | id: Long | Unit | Suspend, cascades to food_items |
| getProductById | id: Long | ProductEntity? | Suspend |
| getProductByIdFlow | id: Long | Flow<ProductEntity?> | Reactive |
| getProductByUpc | upc: String | ProductEntity? | Suspend, for barcode lookup |
| searchProducts | query: String | Flow<List<ProductEntity>> | LIKE match on productName |
| getAllProducts | — | Flow<List<ProductEntity>> | Reactive |
| getQueuedProducts | — | Flow<List<ProductEntity>> | extractionState = 'QUEUED' |
| markExtracting | id, provider, model, updatedAt | Unit | Suspend |
| enrichProduct | id, name, servingSize, cal, protein, carbs, fat, updatedAt | Unit | Suspend |
| failProduct | id, error, updatedAt | Unit | Suspend |
| requeueProduct | id, provider, model, updatedAt | Unit | Suspend |
| resetStuckExtractions | — | Unit | Suspend, EXTRACTING → QUEUED |
| getExtractingCount | — | Int | Suspend |

## FoodItemDao Contract

| Operation | Input | Output | Notes |
|-----------|-------|--------|-------|
| insertItem | FoodItemEntity | Long (item ID) | Suspend |
| updateItem | FoodItemEntity | Unit | Suspend |
| deleteItem | id: Long | Unit | Suspend |
| getItemById | id: Long | FoodItemEntity? | Suspend |
| getItemsWithProductByDate | date: String | Flow<List<FoodItemWithProduct>> | Reactive, @Transaction |
| getDailyTotals | date: String | Flow<DailyTotals> | Reactive, JOIN query |
| deleteItemsByProductId | productId: Long | Unit | Suspend |
