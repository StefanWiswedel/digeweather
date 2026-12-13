package com.digeweather.widget.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.digeweather.widget.CarData
import com.digeweather.widget.LOW_BATTERY
import com.digeweather.widget.PreheatNotify
import com.digeweather.widget.UiState
import java.time.Duration
import java.time.Instant
import java.util.Locale
import kotlin.math.roundToInt

fun batteryColor(level: Int?): Color = when {
    level == null -> Pal.textPrimary
    level < LOW_BATTERY -> Pal.err
    level < 50 -> Pal.warn
    else -> Pal.ok
}

/** What the car screen can ask the app to do (kept separate so it can be previewed). */
interface CarActions {
    fun setEnabled(on: Boolean)
    fun stepFrost(delta: Double)
    fun saveSettings()
    fun saveToken(token: String)
}

@Composable
fun CarScreen(state: UiState, vm: CarActions, contentPadding: PaddingValues) {
    val now = rememberNow()
    val car = state.car
    val ageMs = car?.reported?.let { Duration.between(it, Instant.ofEpochMilli(now)).toMillis() }

    LazyColumn(contentPadding = contentPadding, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        item {
            Header("Renault ZOE", "Car") {
                StatusPip(ageMs != null && ageMs < 6 * 3_600_000, if (car == null) "No data" else "Reported ${agoText(ageMs ?: 0)}")
            }
        }
        item { CarHero(car) }
        item { CarMetrics(car) }
        car?.tyresBar?.let { t -> item { Tyres(t) } }
        item { Spacer(Modifier.height(16.dp)); SectionLabel("Morning pre-heat") }
        item { PreheatCard(state, vm) }
        item {
            Footer(
                "Car data from MyRenault, refreshed every 30 min.",
                "The car only reports while it's awake, so values can be hours old.",
            )
        }
    }
}

@Composable
private fun CarHero(car: CarData?) {
    val level = car?.level
    Column(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row {
            if (car?.charging == true) {
                Text("⚡", fontSize = 34.sp, modifier = Modifier.padding(top = 14.dp, end = 4.dp))
            }
            Text(level?.toString() ?: "--", style = display(80.sp, FontWeight.Bold, batteryColor(level)).copy(letterSpacing = (-2).sp, lineHeight = 80.sp))
            Text("%", style = display(30.sp, FontWeight.Light, Pal.textTertiary), modifier = Modifier.padding(start = 3.dp, top = 6.dp))
        }
        Text(car?.rangeKm?.let { "$it km range" } ?: "Range unknown", style = body(15.sp, Pal.textSecondary, italic = true))
        Spacer(Modifier.height(14.dp))
        BarMeter((level ?: 0) / 100f, batteryColor(level).copy(alpha = 0.85f), Modifier.padding(horizontal = 40.dp))
        if (level != null && level < LOW_BATTERY && car.charging != true) {
            Spacer(Modifier.height(8.dp))
            Text("Battery low: remember to charge", style = body(12.sp, Pal.err))
        }
    }
}

@Composable
private fun CarMetrics(car: CarData?) {
    val chargingText = when {
        car == null -> "--"
        car.charging -> "Yes"
        else -> "No"
    }
    val full = car?.minutesToFull?.takeIf { car.charging && it > 0 }?.let { m ->
        if (m >= 60) "full in ${m / 60} h ${m % 60} min" else "full in $m min"
    }
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricCard("Plugged in", if (car == null) "--" else if (car.plugged) "Yes" else "No", "", Pal.humidity, Modifier.weight(1f))
            MetricCard("Charging", chargingText, "", Pal.ok, Modifier.weight(1f)) {
                if (full != null) Text(full, style = body(10.sp, Pal.textGhost))
            }
            MetricCard("Climate", when (car?.climateOn) { true -> "On"; false -> "Off"; null -> "--" }, "", Pal.accent, Modifier.weight(1f))
        }
        val inside = car?.insideTemp
        val outside = car?.outsideTemp
        if (inside != null || outside != null) {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricCard("Cabin", inside?.let { "%.0f".format(Locale.US, it) } ?: "--", "°", Pal.temp, Modifier.weight(1f))
                MetricCard("Outside (car)", outside?.let { "%.0f".format(Locale.US, it) } ?: "--", "°", Pal.rain, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Tyres(t: List<Double?>) {
    fun bar(v: Double?) = v?.let { "%.1f".format(Locale.US, it) } ?: "--"
    DCard(Modifier.fillMaxWidth().padding(top = 8.dp), radius = 12.dp) {
        Column {
            Text("Tyre pressure (bar)", style = display(14.sp, FontWeight.Medium, Pal.textSecondary))
            Spacer(Modifier.height(8.dp))
            Row { Text("Front  ${bar(t[0])} · ${bar(t[1])}", style = body(14.sp, Pal.textPrimary)) }
            Row { Text("Rear   ${bar(t[2])} · ${bar(t[3])}", style = body(14.sp, Pal.textPrimary)) }
        }
    }
}

@Composable
private fun PreheatCard(state: UiState, vm: CarActions) {
    var editingKey by rememberSaveable { mutableStateOf(false) }
    var key by rememberSaveable { mutableStateOf("") }
    DCard(Modifier.fillMaxWidth(), radius = 16.dp) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Pre-heat on frosty weekdays", style = display(15.sp, FontWeight.Medium))
                    Text("Decided at 05:45 from the lowest temperature in the previous 4 hours.", style = body(12.sp, Pal.textTertiary))
                }
                Switch(
                    checked = state.editEnabled, onCheckedChange = vm::setEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Pal.bgBase, checkedTrackColor = Pal.accent,
                        uncheckedThumbColor = Pal.textTertiary, uncheckedTrackColor = Pal.bgRaised, uncheckedBorderColor = Pal.borderSubtle,
                    ),
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Frost if overnight low ≤", style = body(14.sp, Pal.textSecondary), modifier = Modifier.weight(1f))
                StepButton("−") { vm.stepFrost(-0.5) }
                Text("%.1f°".format(Locale.US, state.editFrost), style = display(18.sp, FontWeight.SemiBold, Pal.accent), modifier = Modifier.width(64.dp), textAlign = TextAlign.Center)
                StepButton("+") { vm.stepFrost(0.5) }
            }
            Spacer(Modifier.height(6.dp))
            Text("Skipped if the battery is 20% or lower. Retries every minute until 06:00 if Renault doesn't answer.", style = body(12.sp, Pal.textTertiary))

            Spacer(Modifier.height(12.dp))
            Text(
                state.preheatLast?.let { "Last: ${prettyDate(it.optString("date"))} · ${PreheatNotify.describe(it)}" } ?: "Last: none yet",
                style = body(13.sp, Pal.textSecondary),
            )

            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = vm::saveSettings,
                    enabled = state.settingsDirty && state.hasToken && !state.saving,
                    border = BorderStroke(1.dp, if (state.settingsDirty && state.hasToken) Pal.accent else Pal.borderSubtle),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Pal.accent, disabledContentColor = Pal.textGhost),
                    shape = RoundedCornerShape(10.dp),
                ) { Text("Save settings", style = body(14.sp, if (state.settingsDirty && state.hasToken) Pal.accent else Pal.textGhost)) }
                Spacer(Modifier.width(12.dp))
                Text(
                    state.saveMessage ?: when {
                        state.settingsSaved == null -> "Loading saved settings…"
                        state.settingsDirty && !state.hasToken -> "Add a GitHub key below to save."
                        state.settingsDirty -> "Not saved yet"
                        else -> "Saved: ${if (state.settingsSaved.enabled) "on" else "off"}, %.1f°".format(Locale.US, state.settingsSaved.frostTemp)
                    },
                    style = body(12.sp, Pal.textTertiary), modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(8.dp))
            TextButton(onClick = { editingKey = !editingKey }, contentPadding = PaddingValues(0.dp)) {
                Text(
                    if (state.hasToken) "GitHub key: saved on this phone · change" else "GitHub key: not set · add",
                    style = body(12.sp, Pal.textGhost),
                )
            }
            AnimatedVisibility(editingKey) {
                Column {
                    OutlinedTextField(
                        value = key, onValueChange = { key = it },
                        placeholder = { Text("github_pat_…", style = body(13.sp, Pal.textGhost)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        textStyle = body(13.sp, Pal.textPrimary),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Pal.accent, unfocusedBorderColor = Pal.borderSubtle, cursorColor = Pal.accent,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "Needs Contents: read and write on digeweather only. Stored on this phone only.",
                        style = body(11.sp, Pal.textGhost), modifier = Modifier.padding(top = 4.dp),
                    )
                    TextButton(onClick = { vm.saveToken(key.trim()); key = ""; editingKey = false }) {
                        Text("Save key", style = body(13.sp, Pal.accent))
                    }
                }
            }
        }
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    DCard(Modifier.size(40.dp), radius = 10.dp, raised = true, padding = 0.dp, onClick = onClick) {
        Text(label, style = display(18.sp, FontWeight.Medium, Pal.textSecondary), modifier = Modifier.fillMaxWidth().padding(top = 7.dp), textAlign = TextAlign.Center)
    }
}

private fun prettyDate(iso: String): String = try {
    java.time.LocalDate.parse(iso).format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH))
} catch (e: Exception) {
    iso
}
