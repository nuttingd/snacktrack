package dev.nutting.snacktrack.data.remote

sealed class ApiException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class NetworkUnavailable(cause: Throwable? = null) :
        ApiException("Network unavailable. Check your connection and try again.", cause)

    class ConnectionRefused(val host: String, cause: Throwable? = null) :
        ApiException("Could not connect to $host. Verify the server is running.", cause)

    class Unauthorized :
        ApiException("Authentication failed. Check your API key.")

    class RateLimited(val retryAfterSeconds: Long?) : ApiException(
        if (retryAfterSeconds != null) "Rate limited. Retrying in ${retryAfterSeconds}s..."
        else "Rate limited by server. Try again shortly."
    )

    class ServerError(val statusCode: Int, detail: String?) :
        ApiException("Server error ($statusCode)${detail?.let { ": $it" } ?: ". Try again later."}")

    class RequestTimeout(cause: Throwable? = null) :
        ApiException("Request timed out. The server may be busy — try again or increase the timeout.", cause)

    class EmptyResponse :
        ApiException("No response generated. Try again or rephrase your message.")
}
