# LLM Extraction Contract

**Date**: 2026-02-03
**Protocol**: OpenAI Chat Completions API (vision)

## Endpoint

```
POST {base_url}/v1/chat/completions
```

## Request

```json
{
  "model": "{selected_model}",
  "messages": [
    {
      "role": "system",
      "content": "You are a nutrition label reader. Extract nutrition facts from the image. Return ONLY a JSON object with these fields: productName (string), servingSize (string or null), calories (integer), proteinGrams (number, one decimal), carbsGrams (number, one decimal), fatGrams (number, one decimal). If a field cannot be determined, use null. Do not include any text outside the JSON object."
    },
    {
      "role": "user",
      "content": [
        {
          "type": "image_url",
          "image_url": {
            "url": "data:image/jpeg;base64,{base64_encoded_image}"
          }
        },
        {
          "type": "text",
          "text": "Extract the nutrition facts from this label."
        }
      ]
    }
  ],
  "temperature": 0.0,
  "max_tokens": 256
}
```

## Expected Response (success)

The LLM returns a chat completion. The `content` field of the assistant message contains a JSON string:

```json
{
  "productName": "Cheerios",
  "servingSize": "1 cup (28g)",
  "calories": 100,
  "proteinGrams": 3.0,
  "carbsGrams": 20.0,
  "fatGrams": 2.0
}
```

## Kotlin Data Class

```kotlin
@Serializable
data class NutritionExtraction(
    val productName: String?,
    val servingSize: String?,
    val calories: Int?,
    val proteinGrams: Double?,
    val carbsGrams: Double?,
    val fatGrams: Double?,
)
```

All fields nullable to handle partial extraction. The review screen pre-fills available fields and marks missing ones for user input.

## Parsing Strategy

1. Extract `choices[0].message.content` from the chat completion response.
2. Strip any markdown code fences (` ```json ... ``` `) if present — some models wrap JSON.
3. Deserialize with `Json { ignoreUnknownKeys = true; isLenient = true }`.
4. If deserialization fails → treat as extraction failure (FR-015).

## Error Cases

| Condition | Detection | User-Facing Behavior |
|-----------|-----------|---------------------|
| LLM returns non-JSON | JSON parse exception | "Could not read nutrition data. Retry or enter manually." |
| LLM returns empty/null content | Null or blank content string | Same as above |
| LLM returns all-null fields | All extraction fields are null | "No nutrition data found in this image." |
| HTTP 401 | ApiException.Unauthorized | "API key is invalid. Check server settings." |
| HTTP 429 | ApiException.RateLimited | "Server is busy. Try again in a moment." |
| Connection refused | ApiException.ConnectionRefused | "Cannot reach server. Check the URL in settings." |
| Timeout | ApiException.RequestTimeout | "Request timed out. Try again or enter manually." |
| Network unavailable | ApiException.NetworkUnavailable | "No internet connection." |

## Models Endpoint

```
GET {base_url}/v1/models
```

Returns list of available models. App displays all models for selection — no automatic filtering for vision capability (user is responsible for selecting a vision-capable model).
