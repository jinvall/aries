package com.example.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.db.entities.AddressIdentityEntity
import com.example.data.db.entities.CorrelationEvidenceEntity
import com.example.data.db.entities.DeviceCandidateEntity
import com.example.data.db.entities.DeviceClassificationEntity
import com.example.data.db.entities.DeviceCorrelationEntity
import com.example.data.db.entities.DeviceObservationEntity
import com.example.data.db.entities.ExtractedStringEntity
import com.example.data.db.entities.RawMetadataEntity
import com.example.data.db.entities.RfMeasurementEntity
import com.example.data.db.entities.UserQuestionAnswerEntity
import com.example.domain.model.RadioTechnology
import kotlinx.coroutines.flow.Flow

@Dao
interface DeviceDao {
    @Query("SELECT * FROM device_candidates WHERE environmentId = :envId ORDER BY lastObservedMs DESC")
    fun observeCandidates(envId: Long): Flow<List<DeviceCandidateEntity>>

    @Query("SELECT * FROM device_candidates WHERE environmentId = :envId ORDER BY lastObservedMs DESC")
    suspend fun getCandidatesOnce(envId: Long): List<DeviceCandidateEntity>

    @Query("SELECT * FROM device_candidates WHERE id = :id")
    suspend fun getCandidateById(id: Long): DeviceCandidateEntity?

    @Query("SELECT * FROM device_candidates WHERE id = :id")
    fun observeCandidateById(id: Long): Flow<DeviceCandidateEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCandidate(candidate: DeviceCandidateEntity): Long

    @Update
    suspend fun updateCandidate(candidate: DeviceCandidateEntity)

    @Delete
    suspend fun deleteCandidate(candidate: DeviceCandidateEntity)

    @Query("SELECT * FROM address_identities WHERE environmentId = :envId ORDER BY lastObservedMs DESC")
    fun observeAddressIdentities(envId: Long): Flow<List<AddressIdentityEntity>>

    @Query("SELECT * FROM address_identities WHERE candidateId = :candidateId ORDER BY firstObservedMs ASC")
    fun observeAddressesForCandidate(candidateId: Long): Flow<List<AddressIdentityEntity>>

    @Query("SELECT * FROM address_identities WHERE candidateId = :candidateId ORDER BY firstObservedMs ASC")
    suspend fun getAddressesForCandidateOnce(candidateId: Long): List<AddressIdentityEntity>

    @Query("SELECT * FROM address_identities WHERE environmentId = :envId AND macAddress = :mac AND technology = :tech LIMIT 1")
    suspend fun findAddressIdentity(envId: Long, mac: String, tech: RadioTechnology): AddressIdentityEntity?

    @Query("SELECT * FROM address_identities WHERE environmentId = :envId")
    suspend fun getAllAddressIdentitiesOnce(envId: Long): List<AddressIdentityEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAddressIdentity(identity: AddressIdentityEntity): Long

    @Update
    suspend fun updateAddressIdentity(identity: AddressIdentityEntity)

    @Query("SELECT * FROM device_observations WHERE environmentId = :envId ORDER BY timestampMs DESC LIMIT 2000")
    fun observeObservations(envId: Long): Flow<List<DeviceObservationEntity>>

    @Query("SELECT * FROM device_observations WHERE environmentId = :envId ORDER BY timestampMs ASC")
    suspend fun getAllObservationsOnce(envId: Long): List<DeviceObservationEntity>

    @Query("SELECT * FROM device_observations WHERE candidateId = :candidateId ORDER BY timestampMs DESC")
    fun observeObservationsForCandidate(candidateId: Long): Flow<List<DeviceObservationEntity>>

    @Query("SELECT * FROM device_observations WHERE candidateId = :candidateId ORDER BY timestampMs ASC")
    suspend fun getObservationsForCandidateOnce(candidateId: Long): List<DeviceObservationEntity>

    @Query("SELECT * FROM device_observations WHERE sessionId = :sessionId ORDER BY timestampMs ASC")
    suspend fun getObservationsForSessionOnce(sessionId: Long): List<DeviceObservationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertObservation(observation: DeviceObservationEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRfMeasurement(measurement: RfMeasurementEntity): Long

    @Query("SELECT * FROM rf_measurements WHERE candidateId = :candidateId ORDER BY timestampMs ASC")
    suspend fun getRfMeasurementsForCandidateOnce(candidateId: Long): List<RfMeasurementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRawMetadata(raw: RawMetadataEntity): Long

    @Query("SELECT * FROM raw_metadata WHERE candidateId = :candidateId ORDER BY capturedAtMs DESC")
    fun observeRawMetadataForCandidate(candidateId: Long): Flow<List<RawMetadataEntity>>

    @Query("SELECT * FROM raw_metadata WHERE candidateId = :candidateId ORDER BY capturedAtMs DESC")
    suspend fun getRawMetadataForCandidateOnce(candidateId: Long): List<RawMetadataEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExtractedStrings(strings: List<ExtractedStringEntity>)

    @Query("SELECT * FROM extracted_strings WHERE candidateId = :candidateId ORDER BY id ASC")
    fun observeExtractedStringsForCandidate(candidateId: Long): Flow<List<ExtractedStringEntity>>

    @Query("SELECT * FROM extracted_strings WHERE decodedText LIKE '%' || :query || '%' ORDER BY id DESC LIMIT 200")
    suspend fun searchExtractedStrings(query: String): List<ExtractedStringEntity>

    @Query("SELECT * FROM extracted_strings WHERE candidateId IN (SELECT id FROM device_candidates WHERE environmentId = :envId)")
    suspend fun getAllExtractedStringsForEnvOnce(envId: Long): List<ExtractedStringEntity>

    @Query("SELECT * FROM device_correlations WHERE environmentId = :envId ORDER BY compositeScore DESC")
    fun observeCorrelations(envId: Long): Flow<List<DeviceCorrelationEntity>>

    @Query("SELECT * FROM device_correlations WHERE environmentId = :envId")
    suspend fun getCorrelationsOnce(envId: Long): List<DeviceCorrelationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCorrelation(correlation: DeviceCorrelationEntity): Long

    @Update
    suspend fun updateCorrelation(correlation: DeviceCorrelationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCorrelationEvidence(evidence: List<CorrelationEvidenceEntity>)

    @Query("SELECT * FROM correlation_evidence WHERE correlationId = :correlationId")
    suspend fun getEvidenceForCorrelationOnce(correlationId: Long): List<CorrelationEvidenceEntity>

    @Query("SELECT * FROM correlation_evidence WHERE correlationId IN (SELECT id FROM device_correlations WHERE environmentId = :envId)")
    fun observeAllCorrelationEvidenceForEnv(envId: Long): Flow<List<CorrelationEvidenceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClassification(classification: DeviceClassificationEntity): Long

    @Query("SELECT * FROM device_classifications WHERE candidateId = :candidateId ORDER BY createdAtMs DESC")
    fun observeClassifications(candidateId: Long): Flow<List<DeviceClassificationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUserAnswer(answer: UserQuestionAnswerEntity): Long

    @Query("SELECT * FROM user_question_answers WHERE candidateId = :candidateId ORDER BY updatedAtMs DESC")
    fun observeUserAnswers(candidateId: Long): Flow<List<UserQuestionAnswerEntity>>

    @Query("SELECT * FROM user_question_answers WHERE candidateId = :candidateId")
    suspend fun getUserAnswersOnce(candidateId: Long): List<UserQuestionAnswerEntity>

    /**
     * Non-destructive candidate merge: moves address identities & observations from secondary
     * to primary without deleting or altering any historical address/observation records.
     */
    @Transaction
    suspend fun reassignAddressesAndObservations(fromCandidateId: Long, toCandidateId: Long) {
        val addresses = getAddressesForCandidateOnce(fromCandidateId)
        for (addr in addresses) {
            updateAddressIdentity(addr.copy(candidateId = toCandidateId))
        }
        val obs = getObservationsForCandidateOnce(fromCandidateId)
        for (o in obs) {
            insertObservation(o.copy(candidateId = toCandidateId))
        }
        reassignRawMetadataCandidate(fromCandidateId, toCandidateId)
        reassignExtractedStringsCandidate(fromCandidateId, toCandidateId)
        val target = getCandidateById(toCandidateId)
        val source = getCandidateById(fromCandidateId)
        if (target != null && source != null) {
            updateCandidate(
                target.copy(
                    totalObservations = target.totalObservations + source.totalObservations,
                    firstObservedMs = minOf(target.firstObservedMs, source.firstObservedMs),
                    lastObservedMs = maxOf(target.lastObservedMs, source.lastObservedMs)
                )
            )
            updateCandidate(
                source.copy(
                    markerHidden = true,
                    markerRemovedFromPlot = true,
                    totalObservations = 0
                )
            )
        }
    }

    @Query("UPDATE raw_metadata SET candidateId = :toCandidateId WHERE candidateId = :fromCandidateId")
    suspend fun reassignRawMetadataCandidate(fromCandidateId: Long, toCandidateId: Long)

    @Query("UPDATE extracted_strings SET candidateId = :toCandidateId WHERE candidateId = :fromCandidateId")
    suspend fun reassignExtractedStringsCandidate(fromCandidateId: Long, toCandidateId: Long)
}
