package com.healthsync.app.health

import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.feature.ExperimentalMindfulnessSessionApi
import androidx.health.connect.client.permission.HealthPermission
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
import kotlin.reflect.KClass

enum class HealthCategory(val displayName: String, val subtitle: String) {
    CORE_ACTIVITY("活动与运动", "步数、距离、卡路里、运动记录、速度、功率、爬楼、VO2Max"),
    SLEEP("睡眠", "睡眠会话及各睡眠阶段（清醒/浅睡/深睡/REM）"),
    VITALS("核心体征", "心率、静息心率、HRV、血氧、呼吸频率、血压、血糖、体温、皮温"),
    BODY("身体测量", "体重、身高、体脂、骨量、瘦体重、体水分、基础代谢率"),
    NUTRITION("营养与饮水", "饮水量、饮食与宏量/微量营养素"),
    CYCLE_WELLNESS("周期与正念", "经期记录、经血量、排卵检测、正念冥想"),
}

data class HealthRecordSpec<T : Record>(
    val key: String,
    val displayName: String,
    val category: HealthCategory,
    val recordClass: KClass<T>,
    val featureFlag: Int? = null,
) {
    val readPermission: String
        get() = HealthPermission.getReadPermission(recordClass)
}

@OptIn(ExperimentalMindfulnessSessionApi::class)
object HealthDataCatalog {

    val allSpecs: List<HealthRecordSpec<out Record>> = listOf(
        // Activity & Fitness
        HealthRecordSpec("steps", "步数", HealthCategory.CORE_ACTIVITY, StepsRecord::class),
        HealthRecordSpec("steps_cadence", "步频", HealthCategory.CORE_ACTIVITY, StepsCadenceRecord::class),
        HealthRecordSpec("distance", "距离", HealthCategory.CORE_ACTIVITY, DistanceRecord::class),
        HealthRecordSpec("active_calories_burned", "活动卡路里", HealthCategory.CORE_ACTIVITY, ActiveCaloriesBurnedRecord::class),
        HealthRecordSpec("total_calories_burned", "总卡路里", HealthCategory.CORE_ACTIVITY, TotalCaloriesBurnedRecord::class),
        HealthRecordSpec("exercise_session", "运动会话", HealthCategory.CORE_ACTIVITY, ExerciseSessionRecord::class),
        HealthRecordSpec("speed", "速度", HealthCategory.CORE_ACTIVITY, SpeedRecord::class),
        HealthRecordSpec("power", "功率", HealthCategory.CORE_ACTIVITY, PowerRecord::class),
        HealthRecordSpec("elevation_gained", "海拔爬升", HealthCategory.CORE_ACTIVITY, ElevationGainedRecord::class),
        HealthRecordSpec("floors_climbed", "爬楼层数", HealthCategory.CORE_ACTIVITY, FloorsClimbedRecord::class),
        HealthRecordSpec("vo2_max", "最大摄氧量", HealthCategory.CORE_ACTIVITY, Vo2MaxRecord::class),
        HealthRecordSpec("cycling_pedaling_cadence", "骑行踏频", HealthCategory.CORE_ACTIVITY, CyclingPedalingCadenceRecord::class),
        HealthRecordSpec("wheelchair_pushes", "轮椅推动次数", HealthCategory.CORE_ACTIVITY, WheelchairPushesRecord::class),

        // Sleep
        HealthRecordSpec("sleep_session", "睡眠会话", HealthCategory.SLEEP, SleepSessionRecord::class),

        // Vitals
        HealthRecordSpec("heart_rate", "心率", HealthCategory.VITALS, HeartRateRecord::class),
        HealthRecordSpec("resting_heart_rate", "静息心率", HealthCategory.VITALS, RestingHeartRateRecord::class),
        HealthRecordSpec("heart_rate_variability_rmssd", "心率变异性 (HRV)", HealthCategory.VITALS, HeartRateVariabilityRmssdRecord::class),
        HealthRecordSpec("oxygen_saturation", "血氧饱和度", HealthCategory.VITALS, OxygenSaturationRecord::class),
        HealthRecordSpec("respiratory_rate", "呼吸频率", HealthCategory.VITALS, RespiratoryRateRecord::class),
        HealthRecordSpec("blood_pressure", "血压", HealthCategory.VITALS, BloodPressureRecord::class),
        HealthRecordSpec("blood_glucose", "血糖", HealthCategory.VITALS, BloodGlucoseRecord::class),
        HealthRecordSpec("body_temperature", "体温", HealthCategory.VITALS, BodyTemperatureRecord::class),
        HealthRecordSpec("basal_body_temperature", "基础体温", HealthCategory.VITALS, BasalBodyTemperatureRecord::class),
        HealthRecordSpec(
            key = "skin_temperature",
            displayName = "皮肤温度",
            category = HealthCategory.VITALS,
            recordClass = SkinTemperatureRecord::class,
            featureFlag = HealthConnectFeatures.FEATURE_SKIN_TEMPERATURE,
        ),

        // Body Measurements
        HealthRecordSpec("weight", "体重", HealthCategory.BODY, WeightRecord::class),
        HealthRecordSpec("height", "身高", HealthCategory.BODY, HeightRecord::class),
        HealthRecordSpec("body_fat", "体脂率", HealthCategory.BODY, BodyFatRecord::class),
        HealthRecordSpec("bone_mass", "骨量", HealthCategory.BODY, BoneMassRecord::class),
        HealthRecordSpec("lean_body_mass", "瘦体重", HealthCategory.BODY, LeanBodyMassRecord::class),
        HealthRecordSpec("body_water_mass", "体水分", HealthCategory.BODY, BodyWaterMassRecord::class),
        HealthRecordSpec("basal_metabolic_rate", "基础代谢率", HealthCategory.BODY, BasalMetabolicRateRecord::class),

        // Nutrition & Hydration
        HealthRecordSpec("hydration", "饮水量", HealthCategory.NUTRITION, HydrationRecord::class),
        HealthRecordSpec("nutrition", "营养摄入", HealthCategory.NUTRITION, NutritionRecord::class),

        // Cycle Tracking & Wellness
        HealthRecordSpec("menstruation_flow", "经血量", HealthCategory.CYCLE_WELLNESS, MenstruationFlowRecord::class),
        HealthRecordSpec("menstruation_period", "经期区间", HealthCategory.CYCLE_WELLNESS, MenstruationPeriodRecord::class),
        HealthRecordSpec("intermenstrual_bleeding", "经间期出血", HealthCategory.CYCLE_WELLNESS, IntermenstrualBleedingRecord::class),
        HealthRecordSpec("cervical_mucus", "宫颈粘液", HealthCategory.CYCLE_WELLNESS, CervicalMucusRecord::class),
        HealthRecordSpec("ovulation_test", "排卵测试", HealthCategory.CYCLE_WELLNESS, OvulationTestRecord::class),
        HealthRecordSpec("sexual_activity", "性生活记录", HealthCategory.CYCLE_WELLNESS, SexualActivityRecord::class),
        HealthRecordSpec(
            key = "mindfulness_session",
            displayName = "正念冥想",
            category = HealthCategory.CYCLE_WELLNESS,
            recordClass = MindfulnessSessionRecord::class,
            featureFlag = HealthConnectFeatures.FEATURE_MINDFULNESS_SESSION,
        ),
    )

    private val byClass: Map<KClass<out Record>, HealthRecordSpec<out Record>> =
        allSpecs.associateBy { it.recordClass }

    fun specFor(record: Record): HealthRecordSpec<out Record>? = byClass[record::class]

    fun specsForCategories(
        enabledCategoryNames: Set<String>,
        client: HealthConnectClient?,
    ): List<HealthRecordSpec<out Record>> {
        return allSpecs.filter { spec ->
            if (spec.category.name !in enabledCategoryNames) return@filter false
            val flag = spec.featureFlag
            if (flag != null && client != null) {
                runCatching {
                    client.features.getFeatureStatus(flag) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
                }.getOrDefault(false)
            } else {
                true
            }
        }
    }

    fun buildRequestPermissions(
        enabledCategoryNames: Set<String>,
        client: HealthConnectClient,
        includeBackgroundAndHistory: Boolean = true,
        includeWriteHydration: Boolean = true,
    ): Set<String> {
        val perms = specsForCategories(enabledCategoryNames, client)
            .map { it.readPermission }
            .toMutableSet()

        if (includeWriteHydration) {
            perms.add(HydrationManager.WRITE_HYDRATION_PERMISSION)
        }

        if (includeBackgroundAndHistory) {
            if (isFeatureAvailable(client, HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND)) {
                perms.add(HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND)
            }
            if (isFeatureAvailable(client, HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY)) {
                perms.add(HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY)
            }
        }
        return perms
    }

    fun isFeatureAvailable(client: HealthConnectClient, feature: Int): Boolean {
        return runCatching {
            client.features.getFeatureStatus(feature) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
        }.getOrDefault(false)
    }
}
