package com.example.ui

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.HistoryLoadResult
import com.example.data.MK6Memory
import com.example.data.MSMemory
import com.example.data.ModePreferencesManager
import com.example.data.SFMemory
import com.example.data.SelectorPreferences
import com.example.domain.*
import com.example.ui.components.ActiveField
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ScreenMode {
    INPUT,
    RESULTS,
    HISTORY
}

enum class HapticEvent {
    CALCULATION_SUCCESS,
    HISTORY_SELECTED
}

@Immutable
sealed class HistoryListState {
    data object Loading : HistoryListState()
    data object Empty : HistoryListState()
    data class Ready(val entries: List<FiringHistoryEntry>) : HistoryListState()
    data class Error(val message: String) : HistoryListState()
}

@Immutable
data class FireControlUiState(
    val screenMode: ScreenMode = ScreenMode.INPUT,
    val activeField: ActiveField? = null,
    val isPasscodeDrawerOpen: Boolean = false,
    val cannonVariant: CannonOriginVariant = CannonOriginVariant.OSC_MK6,
    val fireMode: FireMode = FireMode.NUKE,
    val targetName: String = "Target 1",
    val originXStr: String = "0",
    val originYStr: String = "64",
    val originZStr: String = "0",
    val targetXStr: String = "1024",
    val targetYStr: String = "68",
    val targetZStr: String = "-2048",
    val passcodeStr: String = "940",
    val nukeSizeStr: String = "10",
    val stabDepthStr: String = "10",
    val magazineSlotStr: String = "0",
    val calculationResult: CalculationResult? = null,
    val validationResult: ValidationResult = ValidationResult(true, emptyList()),
    val errorMessage: String? = null,
    val history: List<FiringHistoryEntry> = emptyList(),
    val historyState: HistoryListState = HistoryListState.Empty
) {
    val origin: Coordinates
        get() = Coordinates(
            x = originXStr.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0,
            y = originYStr.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 64.0,
            z = originZStr.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0
        )

    val target: Coordinates
        get() = Coordinates(
            x = targetXStr.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0,
            y = targetYStr.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 68.0,
            z = targetZStr.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0
        )

    val passcode: Int
        get() = passcodeStr.toIntOrNull() ?: 940

    val nukeSize: Int
        get() = nukeSizeStr.toIntOrNull() ?: 10

    val stabDepth: Int
        get() = stabDepthStr.toIntOrNull() ?: 10

    val magazineSlot: Int
        get() = magazineSlotStr.toIntOrNull() ?: 0

    val effectiveMagazineSlot: Int
        get() = if (cannonVariant == CannonOriginVariant.OSC_MK6) magazineSlot else 0

    fun getFieldValue(field: ActiveField): String {
        return when (field) {
            ActiveField.ORIGIN_X -> originXStr
            ActiveField.ORIGIN_Y -> originYStr
            ActiveField.ORIGIN_Z -> originZStr
            ActiveField.TARGET_X -> targetXStr
            ActiveField.TARGET_Y -> targetYStr
            ActiveField.TARGET_Z -> targetZStr
            ActiveField.PASSCODE -> passcodeStr
            ActiveField.NUKE_SIZE -> nukeSizeStr
            ActiveField.STAB_DEPTH -> stabDepthStr
            ActiveField.MAGAZINE_SLOT -> magazineSlotStr
        }
    }
}

class FireControlViewModel(application: Application) : AndroidViewModel(application) {
    private val mk6Memory = MK6Memory(application)
    private val msMemory = MSMemory(application)
    private val sfMemory = SFMemory(application)
    private val selectorPrefs = SelectorPreferences(application)

    private fun getMemoryForVariant(variant: CannonOriginVariant): ModePreferencesManager {
        return when (variant) {
            CannonOriginVariant.OSC_MK6 -> mk6Memory
            CannonOriginVariant.OSC_MS -> msMemory
            CannonOriginVariant.OSC_SFC -> sfMemory
        }
    }

    private val _uiState = MutableStateFlow(loadStateForVariant(selectorPrefs.activeVariant))
    val uiState: StateFlow<FireControlUiState> = _uiState.asStateFlow()

    private val _hapticEvents = MutableSharedFlow<HapticEvent>(extraBufferCapacity = 4)
    val hapticEvents: SharedFlow<HapticEvent> = _hapticEvents.asSharedFlow()

    init {
        recomputeValidation()
    }

    private fun toHistoryState(loadResult: HistoryLoadResult): Pair<List<FiringHistoryEntry>, HistoryListState> {
        return when (loadResult) {
            is HistoryLoadResult.Success -> {
                if (loadResult.entries.isEmpty()) {
                    emptyList<FiringHistoryEntry>() to HistoryListState.Empty
                } else {
                    loadResult.entries to HistoryListState.Ready(loadResult.entries)
                }
            }
            is HistoryLoadResult.Error -> {
                emptyList<FiringHistoryEntry>() to HistoryListState.Error(loadResult.message)
            }
        }
    }

    private fun loadStateForVariant(variant: CannonOriginVariant): FireControlUiState {
        val mem = getMemoryForVariant(variant)
        val (loadedHistory, loadedHistoryState) = toHistoryState(mem.loadHistoryResult())
        val draft = FireControlUiState(
            cannonVariant = variant,
            fireMode = mem.fireMode,
            targetName = mem.targetName,
            originXStr = formatCoordString(mem.originX),
            originYStr = formatCoordString(mem.originY),
            originZStr = formatCoordString(mem.originZ),
            targetXStr = formatCoordString(mem.targetX),
            targetYStr = formatCoordString(mem.targetY),
            targetZStr = formatCoordString(mem.targetZ),
            passcodeStr = mem.passcode.toString(),
            nukeSizeStr = mem.nukeSize.toString(),
            stabDepthStr = mem.stabDepth.toString(),
            magazineSlotStr = mem.magazineSlot.toString(),
            screenMode = mem.screenMode,
            history = loadedHistory,
            historyState = loadedHistoryState
        )

        val validation = try {
            OscCalculatorEngine.validate(
                origin = draft.origin,
                target = draft.target,
                fireMode = draft.fireMode,
                nukeSize = draft.nukeSize,
                stabDepth = draft.stabDepth,
                magazineSlot = draft.effectiveMagazineSlot,
                passcode = draft.passcode,
                cannonOrigin = variant
            )
        } catch (_: Exception) {
            ValidationResult(false, listOf("Invalid saved configuration"))
        }

        // Prevent startup black screen: if RESULTS was saved on disk without an in-memory
        // CalculationResult, safely recompute it or fall back to INPUT screen.
        var restoredScreen = draft.screenMode
        var restoredResult: CalculationResult? = null
        if (restoredScreen == ScreenMode.RESULTS) {
            if (validation.isValid) {
                restoredResult = try {
                    OscCalculatorEngine.calculate(
                        origin = draft.origin,
                        targetCoords = draft.target,
                        fireMode = draft.fireMode,
                        nukeSize = draft.nukeSize,
                        stabDepth = draft.stabDepth,
                        magazineSlot = draft.effectiveMagazineSlot,
                        passcode = draft.passcode,
                        cannonOrigin = variant
                    )
                } catch (_: Exception) {
                    null
                }
            }
            if (restoredResult == null) {
                restoredScreen = ScreenMode.INPUT
                mem.screenMode = ScreenMode.INPUT
            }
        }

        return draft.copy(
            screenMode = restoredScreen,
            calculationResult = restoredResult,
            validationResult = validation,
            errorMessage = null,
            activeField = null,
            isPasscodeDrawerOpen = false
        )
    }

    private fun saveCurrentStateToMemory() {
        val state = _uiState.value
        val mem = getMemoryForVariant(state.cannonVariant)
        mem.fireMode = state.fireMode
        mem.targetName = state.targetName
        mem.originX = state.origin.x
        mem.originY = state.origin.y
        mem.originZ = state.origin.z
        mem.targetX = state.target.x
        mem.targetY = state.target.y
        mem.targetZ = state.target.z
        mem.passcode = state.passcode
        mem.nukeSize = state.nukeSize
        mem.stabDepth = state.stabDepth
        mem.magazineSlot = state.magazineSlot
        mem.screenMode = state.screenMode
    }

    /**
     * Opens or switches input field keypad, guaranteeing mutual exclusion with Passcode Drawer.
     */
    fun selectField(field: ActiveField?) {
        _uiState.update {
            it.copy(
                activeField = field,
                isPasscodeDrawerOpen = if (field != null) false else it.isPasscodeDrawerOpen
            )
        }
    }

    fun dismissKeypad() {
        _uiState.update { it.copy(activeField = null) }
    }

    /**
     * Opens Passcode Drawer, guaranteeing mutual exclusion with keypad and text focus.
     */
    fun openPasscodeDrawer() {
        _uiState.update {
            it.copy(
                activeField = null,
                isPasscodeDrawerOpen = true
            )
        }
    }

    fun dismissPasscodeDrawer() {
        _uiState.update { it.copy(isPasscodeDrawerOpen = false) }
    }

    private fun visibleFields(state: FireControlUiState): List<ActiveField> {
        return when (state.cannonVariant) {
            CannonOriginVariant.OSC_SFC -> listOf(
                ActiveField.ORIGIN_X, ActiveField.ORIGIN_Y, ActiveField.ORIGIN_Z,
                ActiveField.TARGET_X, ActiveField.TARGET_Y, ActiveField.TARGET_Z,
                ActiveField.NUKE_SIZE
            )
            CannonOriginVariant.OSC_MS -> listOf(
                ActiveField.ORIGIN_X, ActiveField.ORIGIN_Y, ActiveField.ORIGIN_Z,
                ActiveField.PASSCODE,
                ActiveField.TARGET_X, ActiveField.TARGET_Y, ActiveField.TARGET_Z,
                if (state.fireMode == FireMode.NUKE) ActiveField.NUKE_SIZE else ActiveField.STAB_DEPTH
            )
            CannonOriginVariant.OSC_MK6 -> listOf(
                ActiveField.ORIGIN_X, ActiveField.ORIGIN_Y, ActiveField.ORIGIN_Z,
                ActiveField.PASSCODE,
                ActiveField.TARGET_X, ActiveField.TARGET_Y, ActiveField.TARGET_Z,
                if (state.fireMode == FireMode.NUKE) ActiveField.NUKE_SIZE else ActiveField.STAB_DEPTH,
                ActiveField.MAGAZINE_SLOT
            )
        }
    }

    fun nextField() {
        val state = _uiState.value
        val current = state.activeField ?: return
        val fields = visibleFields(state)
        val idx = fields.indexOf(current)
        val nextIndex = if (idx == -1) 0 else (idx + 1) % fields.size
        _uiState.update { it.copy(activeField = fields[nextIndex], isPasscodeDrawerOpen = false) }
    }

    fun previousField() {
        val state = _uiState.value
        val current = state.activeField ?: return
        val fields = visibleFields(state)
        val idx = fields.indexOf(current)
        val prevIndex = if (idx <= 0) fields.size - 1 else idx - 1
        _uiState.update { it.copy(activeField = fields[prevIndex], isPasscodeDrawerOpen = false) }
    }

    fun onDigitPress(digit: String) {
        val currentField = _uiState.value.activeField ?: return
        val currentVal = _uiState.value.getFieldValue(currentField)
        val maxDigits = when (currentField) {
            ActiveField.PASSCODE,
            ActiveField.NUKE_SIZE,
            ActiveField.STAB_DEPTH,
            ActiveField.MAGAZINE_SLOT -> 4
            else -> 8
        }

        val newVal = if (currentVal == "0" && digit != ".") {
            digit
        } else if (currentVal == "-0" && digit != ".") {
            "-$digit"
        } else if (digit == "." && (currentVal.contains(".") || !currentField.allowsDecimal)) {
            currentVal
        } else {
            val digitCount = currentVal.count { it.isDigit() }
            if (digitCount >= maxDigits) currentVal else currentVal + digit
        }

        updateFieldValue(currentField, newVal)
    }

    fun onToggleSign() {
        val currentField = _uiState.value.activeField ?: return
        if (!currentField.allowsNegative) return

        val currentVal = _uiState.value.getFieldValue(currentField)
        val newVal = if (currentVal.startsWith("-")) {
            currentVal.removePrefix("-")
        } else {
            "-$currentVal"
        }

        updateFieldValue(currentField, newVal)
    }

    fun onBackspace() {
        val currentField = _uiState.value.activeField ?: return
        val currentVal = _uiState.value.getFieldValue(currentField)

        val newVal = if (currentVal.length <= 1 || (currentVal.length == 2 && currentVal.startsWith("-"))) {
            "0"
        } else {
            currentVal.dropLast(1)
        }

        updateFieldValue(currentField, newVal)
    }

    fun onClear() {
        val currentField = _uiState.value.activeField ?: return
        updateFieldValue(currentField, "0")
    }

    private fun updateFieldValue(field: ActiveField, value: String) {
        _uiState.update { state ->
            when (field) {
                ActiveField.ORIGIN_X -> state.copy(originXStr = value, errorMessage = null)
                ActiveField.ORIGIN_Y -> state.copy(originYStr = value, errorMessage = null)
                ActiveField.ORIGIN_Z -> state.copy(originZStr = value, errorMessage = null)
                ActiveField.TARGET_X -> state.copy(targetXStr = value, errorMessage = null)
                ActiveField.TARGET_Y -> state.copy(targetYStr = value, errorMessage = null)
                ActiveField.TARGET_Z -> state.copy(targetZStr = value, errorMessage = null)
                ActiveField.PASSCODE -> state.copy(passcodeStr = value, errorMessage = null)
                ActiveField.NUKE_SIZE -> state.copy(nukeSizeStr = value, errorMessage = null)
                ActiveField.STAB_DEPTH -> state.copy(stabDepthStr = value, errorMessage = null)
                ActiveField.MAGAZINE_SLOT -> state.copy(magazineSlotStr = value, errorMessage = null)
            }
        }
        saveCurrentStateToMemory()
        recomputeValidation()
    }

    fun setCannonVariant(variant: CannonOriginVariant) {
        if (variant == _uiState.value.cannonVariant) {
            _uiState.update { it.copy(activeField = null, isPasscodeDrawerOpen = false) }
            return
        }
        saveCurrentStateToMemory()
        selectorPrefs.activeVariant = variant
        val loadedState = loadStateForVariant(variant)
        _uiState.update { loadedState }
        recomputeValidation()
    }

    fun resetModeMemory(variant: CannonOriginVariant) {
        getMemoryForVariant(variant).resetToDefaults()
        if (_uiState.value.cannonVariant == variant) {
            _uiState.update { loadStateForVariant(variant) }
            recomputeValidation()
        }
    }

    fun setFireMode(mode: FireMode) {
        _uiState.update { it.copy(fireMode = mode, errorMessage = null) }
        saveCurrentStateToMemory()
        recomputeValidation()
    }

    fun setPasscode(code: Int) {
        _uiState.update {
            it.copy(
                passcodeStr = code.toString(),
                activeField = null,
                isPasscodeDrawerOpen = false,
                errorMessage = null
            )
        }
        saveCurrentStateToMemory()
        recomputeValidation()
    }

    fun setNukeSize(size: Int) {
        _uiState.update {
            it.copy(
                nukeSizeStr = size.toString(),
                activeField = null,
                isPasscodeDrawerOpen = false,
                errorMessage = null
            )
        }
        saveCurrentStateToMemory()
        recomputeValidation()
    }

    fun setTargetName(name: String) {
        _uiState.update { it.copy(targetName = name) }
        saveCurrentStateToMemory()
    }

    fun setOriginPreset(origin: Coordinates) {
        _uiState.update {
            it.copy(
                originXStr = formatCoordString(origin.x),
                originYStr = formatCoordString(origin.y),
                originZStr = formatCoordString(origin.z),
                errorMessage = null
            )
        }
        saveCurrentStateToMemory()
        recomputeValidation()
    }

    private fun recomputeValidation() {
        val state = _uiState.value
        val validation = try {
            OscCalculatorEngine.validate(
                origin = state.origin,
                target = state.target,
                fireMode = state.fireMode,
                nukeSize = state.nukeSize,
                stabDepth = state.stabDepth,
                magazineSlot = state.effectiveMagazineSlot,
                passcode = state.passcode,
                cannonOrigin = state.cannonVariant
            )
        } catch (e: Exception) {
            ValidationResult(false, listOf(e.message ?: "Invalid parameters"))
        }
        _uiState.update { it.copy(validationResult = validation) }
    }

    fun calculateSolution() {
        _uiState.update { it.copy(activeField = null, isPasscodeDrawerOpen = false) }
        val state = _uiState.value
        val usedMagazineSlot = state.effectiveMagazineSlot
        val validation = OscCalculatorEngine.validate(
            origin = state.origin,
            target = state.target,
            fireMode = state.fireMode,
            nukeSize = state.nukeSize,
            stabDepth = state.stabDepth,
            magazineSlot = usedMagazineSlot,
            passcode = state.passcode,
            cannonOrigin = state.cannonVariant
        )

        if (!validation.isValid) {
            _uiState.update {
                it.copy(
                    validationResult = validation,
                    errorMessage = validation.errors.firstOrNull()
                )
            }
            return
        }

        try {
            val result = OscCalculatorEngine.calculate(
                origin = state.origin,
                targetCoords = state.target,
                fireMode = state.fireMode,
                nukeSize = state.nukeSize,
                stabDepth = state.stabDepth,
                magazineSlot = usedMagazineSlot,
                passcode = state.passcode,
                cannonOrigin = state.cannonVariant
            )

            saveCurrentStateToMemory()
            val mem = getMemoryForVariant(state.cannonVariant)

            val nowMs = System.currentTimeMillis()
            val maxExistingId = _uiState.value.history.maxOfOrNull { it.id } ?: 0L
            val uniqueEntryId = if (nowMs > maxExistingId) nowMs else maxExistingId + 1L

            val historyEntry = FiringHistoryEntry(
                id = uniqueEntryId,
                cannonVariant = state.cannonVariant,
                fireMode = state.fireMode,
                originX = state.origin.x,
                originY = state.origin.y,
                originZ = state.origin.z,
                targetX = state.target.x,
                targetY = state.target.y,
                targetZ = state.target.z,
                passcode = state.passcode,
                nukeSize = state.nukeSize,
                stabDepth = state.stabDepth,
                magazineSlot = usedMagazineSlot,
                distance = result.distance,
                azimuthDegrees = result.azimuthDegrees,
                totalTnt = result.tntRequirements.totalTnt,
                timeEstimate = result.timeEstimate
            )
            val updatedHistory = mem.addHistoryEntry(historyEntry)

            _hapticEvents.tryEmit(HapticEvent.CALCULATION_SUCCESS)

            _uiState.update {
                it.copy(
                    calculationResult = result,
                    validationResult = validation,
                    errorMessage = null,
                    history = updatedHistory,
                    historyState = if (updatedHistory.isEmpty()) HistoryListState.Empty else HistoryListState.Ready(updatedHistory),
                    screenMode = ScreenMode.RESULTS
                )
            }
            mem.screenMode = ScreenMode.RESULTS
        } catch (e: Exception) {
            _uiState.update {
                it.copy(errorMessage = "Calculation failed: ${e.message}")
            }
        }
    }

    fun applyHistoryEntry(entry: FiringHistoryEntry) {
        val mem = getMemoryForVariant(entry.cannonVariant)
        mem.fireMode = entry.fireMode
        mem.originX = entry.originX
        mem.originY = entry.originY
        mem.originZ = entry.originZ
        mem.targetX = entry.targetX
        mem.targetY = entry.targetY
        mem.targetZ = entry.targetZ
        mem.passcode = entry.passcode
        mem.nukeSize = entry.nukeSize
        mem.stabDepth = entry.stabDepth
        mem.magazineSlot = entry.magazineSlot
        mem.screenMode = ScreenMode.INPUT

        if (entry.cannonVariant != _uiState.value.cannonVariant) {
            setCannonVariant(entry.cannonVariant)
        }

        _uiState.update {
            it.copy(
                activeField = null,
                isPasscodeDrawerOpen = false,
                fireMode = entry.fireMode,
                originXStr = formatCoordString(entry.originX),
                originYStr = formatCoordString(entry.originY),
                originZStr = formatCoordString(entry.originZ),
                targetXStr = formatCoordString(entry.targetX),
                targetYStr = formatCoordString(entry.targetY),
                targetZStr = formatCoordString(entry.targetZ),
                passcodeStr = entry.passcode.toString(),
                nukeSizeStr = entry.nukeSize.toString(),
                stabDepthStr = entry.stabDepth.toString(),
                magazineSlotStr = entry.magazineSlot.toString(),
                calculationResult = null,
                errorMessage = null,
                screenMode = ScreenMode.INPUT
            )
        }
        saveCurrentStateToMemory()
        recomputeValidation()
        _hapticEvents.tryEmit(HapticEvent.HISTORY_SELECTED)
    }

    fun clearHistory() {
        val state = _uiState.value
        val mem = getMemoryForVariant(state.cannonVariant)
        val updated = mem.clearHistory()
        _uiState.update {
            it.copy(
                history = updated,
                historyState = HistoryListState.Empty
            )
        }
    }

    fun retryLoadHistory() {
        val variant = _uiState.value.cannonVariant
        _uiState.update { it.copy(historyState = HistoryListState.Loading) }
        viewModelScope.launch {
            try {
                val mem = getMemoryForVariant(variant)
                val (entries, resolvedState) = toHistoryState(mem.loadHistoryResult())
                _uiState.update { current ->
                    if (current.cannonVariant == variant) {
                        current.copy(history = entries, historyState = resolvedState)
                    } else {
                        current
                    }
                }
            } catch (e: Exception) {
                _uiState.update { current ->
                    if (current.cannonVariant == variant) {
                        current.copy(
                            history = emptyList(),
                            historyState = HistoryListState.Error(e.message ?: "Failed to reload firing history.")
                        )
                    } else {
                        current
                    }
                }
            }
        }
    }

    private fun formatCoordString(value: Double): String {
        if (!value.isFinite()) return "0"
        val normalized = if (value == -0.0) 0.0 else value
        return if (normalized % 1.0 == 0.0 && normalized in -99999999.0..99999999.0) {
            normalized.toLong().toString()
        } else {
            normalized.toString()
        }
    }

    fun openHistory() {
        val currentState = _uiState.value
        val mem = getMemoryForVariant(currentState.cannonVariant)
        val refreshed = if (currentState.historyState is HistoryListState.Error || currentState.historyState is HistoryListState.Loading) {
            toHistoryState(mem.loadHistoryResult())
        } else {
            currentState.history to currentState.historyState
        }
        _uiState.update {
            it.copy(
                activeField = null,
                isPasscodeDrawerOpen = false,
                history = refreshed.first,
                historyState = refreshed.second,
                screenMode = ScreenMode.HISTORY
            )
        }
        saveCurrentStateToMemory()
    }

    fun returnToInputs() {
        _uiState.update {
            it.copy(
                activeField = null,
                isPasscodeDrawerOpen = false,
                screenMode = ScreenMode.INPUT
            )
        }
        saveCurrentStateToMemory()
    }
}
