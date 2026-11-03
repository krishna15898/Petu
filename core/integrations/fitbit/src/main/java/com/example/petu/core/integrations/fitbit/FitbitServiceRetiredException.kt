package com.example.petu.core.integrations.fitbit

/** HTTP 410 from the retired Fitbit API is not an expired token or missing JSON. */
class FitbitServiceRetiredException : Exception(
    "Fitbit has retired this connection. Petu needs an update to connect through Google Health.",
)
