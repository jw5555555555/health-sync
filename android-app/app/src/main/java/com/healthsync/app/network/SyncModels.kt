package com.healthsync.app.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class DeviceInfoDto(
    @SerialName("device_id") val deviceId: String,
    val manufacturer: String,
    val model: String,
    @SerialName("android_version") val androidVersion: String,
    @SerialName("sdk_int") val sdkInt: Int,
    @SerialName("app_version") val appVersion: String,
)

@Serializable
data class RawRecordDto(
    @SerialName("record_type") val recordType: String,
    val uid: String,
    @SerialName("data_origin") val dataOrigin: String,
    @SerialName("last_modified_time") val lastModifiedTime: String,
    @SerialName("start_time") val startTime: String? = null,
    @SerialName("end_time") val endTime: String? = null,
    @SerialName("start_zone_offset") val startZoneOffset: String? = null,
    @SerialName("end_zone_offset") val endZoneOffset: String? = null,
    val payload: JsonObject,
    val metadata: JsonObject,
)

@Serializable
data class DeletionDto(
    val uid: String,
    @SerialName("detected_at") val detectedAt: String,
)

@Serializable
data class SyncBatchRequestDto(
    @SerialName("schema_version") val schemaVersion: Int = 1,
    @SerialName("batch_id") val batchId: String,
    val device: DeviceInfoDto,
    @SerialName("sent_at") val sentAt: String,
    @SerialName("sync_mode") val syncMode: String,
    val upserts: List<RawRecordDto>,
    val deletions: List<DeletionDto>,
)

@Serializable
data class SyncBatchResponseDto(
    val status: String = "",
    @SerialName("batch_id") val batchId: String = "",
    val upserted: Int = 0,
    val deleted: Int = 0,
    @SerialName("server_time") val serverTime: String = "",
)

@Serializable
data class ServerHealthResponseDto(
    val status: String = "",
    @SerialName("server_time") val serverTime: String = "",
    @SerialName("total_records") val totalRecords: Long = 0,
    @SerialName("active_records") val activeRecords: Long = 0,
    @SerialName("deleted_records") val deletedRecords: Long = 0,
)
