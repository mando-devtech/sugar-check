package com.sugarcheck.app.domain.model

/**
 * Six anatomical injection zones supported by Sugar Check (no glutes, per PRD).
 */
enum class InjectionSite(val dbValue: String, val displayName: String, val shortLabel: String) {
    ABDOMEN_LEFT("ABDOMEN_LEFT", "Abdomen izquierdo", "Abd. Izq"),
    ABDOMEN_RIGHT("ABDOMEN_RIGHT", "Abdomen derecho", "Abd. Der"),
    ARM_LEFT("ARM_LEFT", "Brazo izquierdo", "Brazo Izq"),
    ARM_RIGHT("ARM_RIGHT", "Brazo derecho", "Brazo Der"),
    LEG_LEFT("LEG_LEFT", "Pierna izquierda", "Pierna Izq"),
    LEG_RIGHT("LEG_RIGHT", "Pierna derecha", "Pierna Der");

    companion object {
        fun fromDb(value: String): InjectionSite =
            entries.firstOrNull { it.dbValue == value } ?: ABDOMEN_LEFT

        fun parseCsv(csv: String): List<InjectionSite> =
            csv.split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .mapNotNull { token -> entries.firstOrNull { it.dbValue == token } }
    }
}

enum class GlucoseRangeZone(val dbValue: String, val label: String) {
    LOW_RED("LOW_RED", "Bajo"),
    IN_RANGE_GREEN("IN_RANGE_GREEN", "En rango"),
    ELEVATED_ORANGE("ELEVATED_ORANGE", "Moderado"),
    HIGH_RED("HIGH_RED", "Alto");

    companion object {
        fun fromDb(value: String): GlucoseRangeZone =
            entries.firstOrNull { it.dbValue == value } ?: IN_RANGE_GREEN
    }
}

enum class InsulinType(val dbValue: String, val label: String) {
    BASAL("BASAL", "Basal"),
    RAPID("RAPID", "Rápida");

    companion object {
        fun fromDb(value: String): InsulinType =
            entries.firstOrNull { it.dbValue == value } ?: RAPID
    }
}

enum class MealRelation(val dbValue: String, val label: String) {
    BEFORE_MEAL("BEFORE_MEAL", "Antes de comer"),
    AFTER_MEAL("AFTER_MEAL", "Después de comer"),
    NONE("NONE", "Sin comida");

    companion object {
        fun fromDb(value: String): MealRelation =
            entries.firstOrNull { it.dbValue == value } ?: NONE
    }
}

enum class SleepQuality(val dbValue: String, val label: String) {
    GOOD("GOOD", "Dormí bien"),
    BAD("BAD", "Dormí mal");

    companion object {
        fun fromDb(value: String?): SleepQuality? =
            entries.firstOrNull { it.dbValue == value }
    }
}

enum class ExercisePhase(val dbValue: String, val label: String) {
    GOING("GOING", "Voy a hacer ejercicio"),
    BEFORE("BEFORE", "Antes de hacer ejercicio"),
    AFTER("AFTER", "Después de hacer ejercicio");

    companion object {
        fun fromDb(value: String?): ExercisePhase? =
            entries.firstOrNull { it.dbValue == value }
    }
}

enum class EntrySource(val dbValue: String) {
    VOICE_AI("VOICE_AI"),
    MANUAL("MANUAL"),
    BLE_ACCU_CHEK("BLE_ACCU_CHEK"),
    NOTIFICATION_ACTION("NOTIFICATION_ACTION")
}

enum class AiSyncStatus(val dbValue: String) {
    NONE("NONE"),
    PENDING_PARSE("PENDING_PARSE"),
    NEEDS_CONFIRMATION("NEEDS_CONFIRMATION"),
    CONFIRMED("CONFIRMED")
}

enum class PenStatus(val dbValue: String) {
    ACTIVE("ACTIVE"),
    EXPIRED("EXPIRED"),
    DISCARDED("DISCARDED")
}
