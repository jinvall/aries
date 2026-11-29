package com.example.domain.model

/**
 * Mandatory epistemic provenance classification.
 * The application must never represent an algorithmic inference or user assertion
 * as a directly observed technical fact.
 */
enum class DataProvenance(val label: String, val shortTag: String) {
    OBSERVED_TECHNICAL("Directly Observed Technical", "OBSERVED"),
    DECODED_METADATA("Decoded Metadata", "DECODED"),
    ALGORITHMIC_INFERENCE("Algorithmic Inference", "INFERRED"),
    USER_ENTERED("User-Entered Assertion", "USER"),
    USER_CONFIRMED("User-Confirmed Fact", "CONFIRMED")
}
