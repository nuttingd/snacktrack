package dev.nutting.snacktrack.domain

sealed class ExtractionException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class ParseFailure(cause: Throwable? = null) :
        ExtractionException("Could not read nutrition data. Retry or enter manually.", cause)

    class NoDataFound(message: String = "No nutrition data found in this image.") :
        ExtractionException(message)

    class InvalidApiKey :
        ExtractionException("API key is invalid. Check server settings.")

    class ServerBusy :
        ExtractionException("Server is busy. Try again in a moment.")

    class ServerUnreachable :
        ExtractionException("Cannot reach server. Check the URL in settings.")

    class Timeout :
        ExtractionException("Request timed out. Try again or enter manually.")

    class NoNetwork :
        ExtractionException("No internet connection.")
}
