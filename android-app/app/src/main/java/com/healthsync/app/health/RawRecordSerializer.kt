package com.healthsync.app.health

import androidx.health.connect.client.feature.ExperimentalMindfulnessSessionApi
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BasalBodyTemperatureRecord
import androidx.health.connect.client.records.BasalMetabolicRateRecord
import androidx.health.connect.client.records.BloodGlucoseRecord
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.BodyTemperatureRecord
import androidx.health.connect.client.records.BodyWaterMassRecord
import androidx.health.connect.client.records.BoneMassRecord
import androidx.health.connect.client.records.CervicalMucusRecord
import androidx.health.connect.client.records.CyclingPedalingCadenceRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ElevationGainedRecord
import androidx.health.connect.client.records.ExerciseRouteResult
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.FloorsClimbedRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.IntermenstrualBleedingRecord
import androidx.health.connect.client.records.LeanBodyMassRecord
import androidx.health.connect.client.records.MenstruationFlowRecord
import androidx.health.connect.client.records.MenstruationPeriodRecord
import androidx.health.connect.client.records.MindfulnessSessionRecord
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.OvulationTestRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.PowerRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RespiratoryRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SexualActivityRecord
import androidx.health.connect.client.records.SkinTemperatureRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.SpeedRecord
import androidx.health.connect.client.records.StepsCadenceRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.Vo2MaxRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.WheelchairPushesRecord
import com.healthsync.app.network.RawRecordDto
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@OptIn(ExperimentalMindfulnessSessionApi::class)
object RawRecordSerializer {

    private data class TimeBounds(
        val startTime: String? = null,
        val endTime: String? = null,
        val startZoneOffset: String? = null,
        val endZoneOffset: String? = null,
    )

    private fun intervalBounds(
        startTime: java.time.Instant,
        endTime: java.time.Instant,
        startZoneOffset: java.time.ZoneOffset?,
        endZoneOffset: java.time.ZoneOffset?,
    ) = TimeBounds(
        startTime = startTime.toString(),
        endTime = endTime.toString(),
        startZoneOffset = startZoneOffset?.id,
        endZoneOffset = endZoneOffset?.id,
    )

    private fun instantBounds(
        time: java.time.Instant,
        zoneOffset: java.time.ZoneOffset?,
    ): TimeBounds {
        val t = time.toString()
        val z = zoneOffset?.id
        return TimeBounds(startTime = t, endTime = t, startZoneOffset = z, endZoneOffset = z)
    }

    private fun extractTimeBounds(record: Record): TimeBounds = when (record) {
        is StepsRecord -> intervalBounds(record.startTime, record.endTime, record.startZoneOffset, record.endZoneOffset)
        is StepsCadenceRecord -> intervalBounds(record.startTime, record.endTime, record.startZoneOffset, record.endZoneOffset)
        is DistanceRecord -> intervalBounds(record.startTime, record.endTime, record.startZoneOffset, record.endZoneOffset)
        is ActiveCaloriesBurnedRecord -> intervalBounds(record.startTime, record.endTime, record.startZoneOffset, record.endZoneOffset)
        is TotalCaloriesBurnedRecord -> intervalBounds(record.startTime, record.endTime, record.startZoneOffset, record.endZoneOffset)
        is ExerciseSessionRecord -> intervalBounds(record.startTime, record.endTime, record.startZoneOffset, record.endZoneOffset)
        is SpeedRecord -> intervalBounds(record.startTime, record.endTime, record.startZoneOffset, record.endZoneOffset)
        is PowerRecord -> intervalBounds(record.startTime, record.endTime, record.startZoneOffset, record.endZoneOffset)
        is ElevationGainedRecord -> intervalBounds(record.startTime, record.endTime, record.startZoneOffset, record.endZoneOffset)
        is FloorsClimbedRecord -> intervalBounds(record.startTime, record.endTime, record.startZoneOffset, record.endZoneOffset)
        is CyclingPedalingCadenceRecord -> intervalBounds(record.startTime, record.endTime, record.startZoneOffset, record.endZoneOffset)
        is WheelchairPushesRecord -> intervalBounds(record.startTime, record.endTime, record.startZoneOffset, record.endZoneOffset)
        is SleepSessionRecord -> intervalBounds(record.startTime, record.endTime, record.startZoneOffset, record.endZoneOffset)
        is HeartRateRecord -> intervalBounds(record.startTime, record.endTime, record.startZoneOffset, record.endZoneOffset)
        is SkinTemperatureRecord -> intervalBounds(record.startTime, record.endTime, record.startZoneOffset, record.endZoneOffset)
        is HydrationRecord -> intervalBounds(record.startTime, record.endTime, record.startZoneOffset, record.endZoneOffset)
        is NutritionRecord -> intervalBounds(record.startTime, record.endTime, record.startZoneOffset, record.endZoneOffset)
        is MenstruationPeriodRecord -> intervalBounds(record.startTime, record.endTime, record.startZoneOffset, record.endZoneOffset)
        is MindfulnessSessionRecord -> intervalBounds(record.startTime, record.endTime, record.startZoneOffset, record.endZoneOffset)

        is Vo2MaxRecord -> instantBounds(record.time, record.zoneOffset)
        is RestingHeartRateRecord -> instantBounds(record.time, record.zoneOffset)
        is HeartRateVariabilityRmssdRecord -> instantBounds(record.time, record.zoneOffset)
        is OxygenSaturationRecord -> instantBounds(record.time, record.zoneOffset)
        is RespiratoryRateRecord -> instantBounds(record.time, record.zoneOffset)
        is BloodPressureRecord -> instantBounds(record.time, record.zoneOffset)
        is BloodGlucoseRecord -> instantBounds(record.time, record.zoneOffset)
        is BodyTemperatureRecord -> instantBounds(record.time, record.zoneOffset)
        is BasalBodyTemperatureRecord -> instantBounds(record.time, record.zoneOffset)
        is WeightRecord -> instantBounds(record.time, record.zoneOffset)
        is HeightRecord -> instantBounds(record.time, record.zoneOffset)
        is BodyFatRecord -> instantBounds(record.time, record.zoneOffset)
        is BoneMassRecord -> instantBounds(record.time, record.zoneOffset)
        is LeanBodyMassRecord -> instantBounds(record.time, record.zoneOffset)
        is BodyWaterMassRecord -> instantBounds(record.time, record.zoneOffset)
        is BasalMetabolicRateRecord -> instantBounds(record.time, record.zoneOffset)
        is MenstruationFlowRecord -> instantBounds(record.time, record.zoneOffset)
        is IntermenstrualBleedingRecord -> instantBounds(record.time, record.zoneOffset)
        is CervicalMucusRecord -> instantBounds(record.time, record.zoneOffset)
        is OvulationTestRecord -> instantBounds(record.time, record.zoneOffset)
        is SexualActivityRecord -> instantBounds(record.time, record.zoneOffset)
        else -> TimeBounds()
    }

    fun serialize(record: Record, fallbackTypeKey: String? = null): RawRecordDto {
        val typeKey = fallbackTypeKey
            ?: HealthDataCatalog.specFor(record)?.key
            ?: record::class.simpleName.orEmpty().lowercase()

        val bounds = extractTimeBounds(record)
        val startTime = bounds.startTime
        val endTime = bounds.endTime
        val startZoneOffset = bounds.startZoneOffset
        val endZoneOffset = bounds.endZoneOffset

        val meta = record.metadata
        val metadataJson = buildJsonObject {
            put("recording_method", meta.recordingMethod)
            meta.clientRecordId?.let { put("client_record_id", it) }
            put("client_record_version", meta.clientRecordVersion)
            meta.device?.let { dev ->
                put("device", buildJsonObject {
                    dev.manufacturer?.let { put("manufacturer", it) }
                    dev.model?.let { put("model", it) }
                    put("type", dev.type)
                })
            }
        }

        val payloadJson = buildPayload(record)

        return RawRecordDto(
            recordType = typeKey,
            uid = meta.id,
            dataOrigin = meta.dataOrigin.packageName,
            lastModifiedTime = meta.lastModifiedTime.toString(),
            startTime = startTime,
            endTime = endTime,
            startZoneOffset = startZoneOffset,
            endZoneOffset = endZoneOffset,
            payload = payloadJson,
            metadata = metadataJson,
        )
    }

    private fun buildPayload(record: Record): JsonObject = buildJsonObject {
        when (record) {
            is StepsRecord -> put("count", record.count)

            is StepsCadenceRecord -> put("samples", buildJsonArray {
                record.samples.forEach { s ->
                    add(buildJsonObject {
                        put("time", s.time.toString())
                        put("rate_steps_per_min", s.rate)
                    })
                }
            })

            is DistanceRecord -> put("distance_meters", record.distance.inMeters)

            is ActiveCaloriesBurnedRecord -> put("energy_kcal", record.energy.inKilocalories)

            is TotalCaloriesBurnedRecord -> put("energy_kcal", record.energy.inKilocalories)

            is ExerciseSessionRecord -> {
                put("exercise_type", record.exerciseType)
                record.title?.let { put("title", it) }
                record.notes?.let { put("notes", it) }
                if (record.laps.isNotEmpty()) {
                    put("laps", buildJsonArray {
                        record.laps.forEach { lap ->
                            add(buildJsonObject {
                                put("start_time", lap.startTime.toString())
                                put("end_time", lap.endTime.toString())
                                lap.length?.let { put("length_meters", it.inMeters) }
                            })
                        }
                    })
                }
                if (record.segments.isNotEmpty()) {
                    put("segments", buildJsonArray {
                        record.segments.forEach { seg ->
                            add(buildJsonObject {
                                put("start_time", seg.startTime.toString())
                                put("end_time", seg.endTime.toString())
                                put("segment_type", seg.segmentType)
                                put("repetitions", seg.repetitions)
                            })
                        }
                    })
                }
                when (val routeResult = record.exerciseRouteResult) {
                    is ExerciseRouteResult.Data -> {
                        put("route_status", "data")
                        put("route", buildJsonArray {
                            routeResult.exerciseRoute.route.forEach { loc ->
                                add(buildJsonObject {
                                    put("time", loc.time.toString())
                                    put("latitude", loc.latitude)
                                    put("longitude", loc.longitude)
                                    loc.altitude?.let { put("altitude_meters", it.inMeters) }
                                    loc.horizontalAccuracy?.let { put("horizontal_accuracy_meters", it.inMeters) }
                                    loc.verticalAccuracy?.let { put("vertical_accuracy_meters", it.inMeters) }
                                })
                            }
                        })
                    }
                    is ExerciseRouteResult.ConsentRequired -> put("route_status", "consent_required")
                    is ExerciseRouteResult.NoData -> put("route_status", "no_data")
                    else -> put("route_status", "unknown")
                }
            }

            is SpeedRecord -> put("samples", buildJsonArray {
                record.samples.forEach { s ->
                    add(buildJsonObject {
                        put("time", s.time.toString())
                        put("speed_mps", s.speed.inMetersPerSecond)
                    })
                }
            })

            is PowerRecord -> put("samples", buildJsonArray {
                record.samples.forEach { s ->
                    add(buildJsonObject {
                        put("time", s.time.toString())
                        put("power_watts", s.power.inWatts)
                    })
                }
            })

            is ElevationGainedRecord -> put("elevation_meters", record.elevation.inMeters)

            is FloorsClimbedRecord -> put("floors", record.floors)

            is Vo2MaxRecord -> {
                put("vo2_ml_per_min_kg", record.vo2MillilitersPerMinuteKilogram)
                put("measurement_method", record.measurementMethod)
            }

            is CyclingPedalingCadenceRecord -> put("samples", buildJsonArray {
                record.samples.forEach { s ->
                    add(buildJsonObject {
                        put("time", s.time.toString())
                        put("rpm", s.revolutionsPerMinute)
                    })
                }
            })

            is WheelchairPushesRecord -> put("count", record.count)

            is SleepSessionRecord -> {
                record.title?.let { put("title", it) }
                record.notes?.let { put("notes", it) }
                put("stages", buildJsonArray {
                    record.stages.forEach { stage ->
                        add(buildJsonObject {
                            put("start_time", stage.startTime.toString())
                            put("end_time", stage.endTime.toString())
                            put("stage", stage.stage)
                        })
                    }
                })
            }

            is HeartRateRecord -> put("samples", buildJsonArray {
                record.samples.forEach { s ->
                    add(buildJsonObject {
                        put("time", s.time.toString())
                        put("beats_per_minute", s.beatsPerMinute)
                    })
                }
            })

            is RestingHeartRateRecord -> put("beats_per_minute", record.beatsPerMinute)

            is HeartRateVariabilityRmssdRecord -> put("rmssd_millis", record.heartRateVariabilityMillis)

            is OxygenSaturationRecord -> put("percentage", record.percentage.value)

            is RespiratoryRateRecord -> put("breaths_per_minute", record.rate)

            is BloodPressureRecord -> {
                put("systolic_mmhg", record.systolic.inMillimetersOfMercury)
                put("diastolic_mmhg", record.diastolic.inMillimetersOfMercury)
                put("body_position", record.bodyPosition)
                put("measurement_location", record.measurementLocation)
            }

            is BloodGlucoseRecord -> {
                put("level_mmol_per_l", record.level.inMillimolesPerLiter)
                put("level_mg_per_dl", record.level.inMilligramsPerDeciliter)
                put("specimen_source", record.specimenSource)
                put("meal_type", record.mealType)
                put("relation_to_meal", record.relationToMeal)
            }

            is BodyTemperatureRecord -> {
                put("temperature_celsius", record.temperature.inCelsius)
                put("measurement_location", record.measurementLocation)
            }

            is BasalBodyTemperatureRecord -> {
                put("temperature_celsius", record.temperature.inCelsius)
                put("measurement_location", record.measurementLocation)
            }

            is SkinTemperatureRecord -> {
                record.baseline?.let { put("baseline_celsius", it.inCelsius) }
                put("measurement_location", record.measurementLocation)
                put("deltas", buildJsonArray {
                    record.deltas.forEach { d ->
                        add(buildJsonObject {
                            put("time", d.time.toString())
                            put("delta_celsius", d.delta.inCelsius)
                        })
                    }
                })
            }

            is WeightRecord -> put("weight_kg", record.weight.inKilograms)

            is HeightRecord -> put("height_meters", record.height.inMeters)

            is BodyFatRecord -> put("percentage", record.percentage.value)

            is BoneMassRecord -> put("mass_kg", record.mass.inKilograms)

            is LeanBodyMassRecord -> put("mass_kg", record.mass.inKilograms)

            is BodyWaterMassRecord -> put("mass_kg", record.mass.inKilograms)

            is BasalMetabolicRateRecord -> put("kcal_per_day", record.basalMetabolicRate.inKilocaloriesPerDay)

            is HydrationRecord -> put("volume_liters", record.volume.inLiters)

            is NutritionRecord -> serializeNutrition(record)

            is MenstruationFlowRecord -> put("flow", record.flow)

            is MenstruationPeriodRecord -> put("event", "menstruation_period")

            is IntermenstrualBleedingRecord -> put("event", "intermenstrual_bleeding")

            is CervicalMucusRecord -> {
                put("appearance", record.appearance)
                put("sensation", record.sensation)
            }

            is OvulationTestRecord -> put("result", record.result)

            is SexualActivityRecord -> put("protection_used", record.protectionUsed)

            is MindfulnessSessionRecord -> {
                put("mindfulness_session_type", record.mindfulnessSessionType)
                record.title?.let { put("title", it) }
                record.notes?.let { put("notes", it) }
            }

            else -> put("raw_string", record.toString())
        }
    }

    private fun JsonObjectBuilder.serializeNutrition(r: NutritionRecord) {
        r.name?.let { put("name", it) }
        put("meal_type", r.mealType)
        r.energy?.let { put("energy_kcal", it.inKilocalories) }
        r.energyFromFat?.let { put("energy_from_fat_kcal", it.inKilocalories) }
        r.protein?.let { put("protein_g", it.inGrams) }
        r.totalCarbohydrate?.let { put("total_carbohydrate_g", it.inGrams) }
        r.totalFat?.let { put("total_fat_g", it.inGrams) }
        r.saturatedFat?.let { put("saturated_fat_g", it.inGrams) }
        r.unsaturatedFat?.let { put("unsaturated_fat_g", it.inGrams) }
        r.monounsaturatedFat?.let { put("monounsaturated_fat_g", it.inGrams) }
        r.polyunsaturatedFat?.let { put("polyunsaturated_fat_g", it.inGrams) }
        r.transFat?.let { put("trans_fat_g", it.inGrams) }
        r.cholesterol?.let { put("cholesterol_mg", it.inMilligrams) }
        r.dietaryFiber?.let { put("dietary_fiber_g", it.inGrams) }
        r.sugar?.let { put("sugar_g", it.inGrams) }
        r.sodium?.let { put("sodium_mg", it.inMilligrams) }
        r.potassium?.let { put("potassium_mg", it.inMilligrams) }
        r.calcium?.let { put("calcium_mg", it.inMilligrams) }
        r.iron?.let { put("iron_mg", it.inMilligrams) }
        r.caffeine?.let { put("caffeine_mg", it.inMilligrams) }
        r.vitaminA?.let { put("vitamin_a_ug", it.inMicrograms) }
        r.vitaminB6?.let { put("vitamin_b6_mg", it.inMilligrams) }
        r.vitaminB12?.let { put("vitamin_b12_ug", it.inMicrograms) }
        r.vitaminC?.let { put("vitamin_c_mg", it.inMilligrams) }
        r.vitaminD?.let { put("vitamin_d_ug", it.inMicrograms) }
        r.vitaminE?.let { put("vitamin_e_mg", it.inMilligrams) }
        r.vitaminK?.let { put("vitamin_k_ug", it.inMicrograms) }
    }
}
