package io.github.kezlab.studytimer

import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject

// The repository checker reads only these aggregate values from the successful JUnit report.
internal fun observe(case: String, metrics: JsonObjectBuilder.() -> Unit) {
    println("STUDY_RESULT $case ${buildJsonObject(metrics)}")
}
