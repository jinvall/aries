package com.example.engine.intelligence

import com.example.data.db.dao.DeviceDao
import com.example.data.db.dao.SurveyDao
import com.example.data.db.entities.AuditHistoryEntity
import com.example.data.db.entities.UserQuestionAnswerEntity
import com.example.domain.model.DataProvenance
import com.example.domain.model.DeviceCategory

data class IdentificationQuestion(
    val key: String,
    val prompt: String,
    val options: List<String>
)

/**
 * User-Assisted Device Identification Q&A Engine (Section 13).
 * Stores answers strictly as USER_ENTERED evidence and never promotes assertions
 * to verified technical facts automatically.
 */
class UserIdentificationEngine(
    private val deviceDao: DeviceDao,
    private val surveyDao: SurveyDao
) {

    val standardQuestions: List<IdentificationQuestion> = listOf(
        IdentificationQuestion("is_known_device", "Is this a known device?", listOf("Yes", "No", "Unsure")),
        IdentificationQuestion("is_stationary", "Is it stationary?", listOf("Stationary", "Mobile", "Unsure")),
        IdentificationQuestion("inside_environment", "Is it believed to be inside this environment?", listOf("Inside", "Adjacent / Neighbor", "Unsure")),
        IdentificationQuestion("belongs_to_user_network", "Does it belong to the user's network?", listOf("Yes", "No", "N/A")),
        IdentificationQuestion("physically_identified", "Has it been physically located and seen?", listOf("Yes", "No")),
        IdentificationQuestion("signal_direction_verified", "Does its signal increase consistently in a specific direction?", listOf("Yes", "No", "Not tested")),
        IdentificationQuestion("disappears_outside_room", "Does it drop sharply when leaving the room?", listOf("Yes", "No", "Not tested")),
        IdentificationQuestion("multi_floor_visibility", "Is it observable across multiple floors?", listOf("Single floor", "Multiple floors", "Not tested")),
        IdentificationQuestion("known_appliance", "Does it correspond to a known appliance or fixture?", listOf("Router / AP", "Smart Home / IoT", "Computer / Phone", "Camera / Sensor", "Unknown"))
    )

    suspend fun saveAnswer(
        environmentId: Long,
        candidateId: Long,
        question: IdentificationQuestion,
        answerValue: String
    ) {
        deviceDao.insertUserAnswer(
            UserQuestionAnswerEntity(
                candidateId = candidateId,
                questionKey = question.key,
                questionPrompt = question.prompt,
                answerValue = answerValue,
                provenance = DataProvenance.USER_ENTERED,
                updatedAtMs = System.currentTimeMillis()
            )
        )

        // Optionally refine inferred category hint if user selects known_appliance, keeping USER_ENTERED provenance
        if (question.key == "known_appliance") {
            val cand = deviceDao.getCandidateById(candidateId)
            val suggested = when (answerValue) {
                "Router / AP" -> DeviceCategory.ROUTER
                "Smart Home / IoT" -> DeviceCategory.SMART_HOME_EQUIPMENT
                "Computer / Phone" -> DeviceCategory.COMPUTER
                "Camera / Sensor" -> DeviceCategory.CAMERA
                else -> null
            }
            if (cand != null && suggested != null && !cand.isUserConfirmed) {
                deviceDao.updateCandidate(
                    cand.copy(
                        category = suggested,
                        categoryProvenance = DataProvenance.USER_ENTERED
                    )
                )
            }
        }

        surveyDao.insertAuditEntry(
            AuditHistoryEntity(
                environmentId = environmentId,
                candidateId = candidateId,
                actionType = "USER_QA_ANSWER",
                actor = "USER",
                provenance = DataProvenance.USER_ENTERED,
                details = "Q: '${question.prompt}' -> A: '$answerValue'"
            )
        )
    }
}
