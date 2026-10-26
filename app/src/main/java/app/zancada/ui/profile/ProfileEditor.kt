package app.zancada.ui.profile

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zancada.R
import app.zancada.data.MAX_NAME_LENGTH
import app.zancada.data.Profile
import app.zancada.ui.components.ProfileDisc
import app.zancada.ui.theme.ANIMALS
import app.zancada.ui.theme.Palette
import app.zancada.ui.theme.ProfileColor
import kotlin.math.roundToInt

const val MIN_LIMIT_KMH = 6
const val MAX_LIMIT_KMH = 20
const val MIN_WEIGHT_KG = 30
const val MAX_WEIGHT_KG = 250

private val SeaWidth = 440.dp
private val SideMargin = 56.dp
private val FoamMuted = Palette.Foam.copy(alpha = 0.8f)

/** One step down: no limit becomes the highest one, and the lowest one stays put. */
fun lowerLimit(kmh: Int?): Int = if (kmh == null) MAX_LIMIT_KMH else maxOf(kmh - 1, MIN_LIMIT_KMH)

/** One step up: past the highest limit there is none. */
fun raiseLimit(kmh: Int): Int? = if (kmh >= MAX_LIMIT_KMH) null else kmh + 1

/** The weight as typed: empty for none, otherwise whole kilos within range. */
fun isValidWeight(text: String): Boolean = text.isEmpty() || text.toIntOrNull() in MIN_WEIGHT_KG..MAX_WEIGHT_KG

/** The first option nobody in the household has picked yet, or the first one when all are taken. */
fun <T> firstFree(options: List<T>, taken: Collection<T>): T = options.firstOrNull { it !in taken } ?: options.first()

/**
 * Creates a profile when [initial] is null, otherwise edits or deletes it. A new profile is only a
 * name, an animal and a colour; the speed limit, the weight and deleting come with editing. [others] are the
 * rest of the household, whose animals and colours a new profile avoids. [sessions] is null
 * while the profile's workouts are still being counted.
 */
@Composable
fun ProfileEditor(
    initial: Profile?,
    sessions: Int?,
    others: List<Profile>,
    onSave: (name: String, animal: String, color: String, maxKmh: Float?, weightKg: Int?) -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
) {
    var name by rememberSaveable(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var animal by rememberSaveable(initial) { mutableStateOf(initial?.animal ?: firstFree(ANIMALS, others.map { it.animal })) }
    var color by rememberSaveable(initial) {
        mutableStateOf(initial?.let { ProfileColor.of(it.color) } ?: firstFree(ProfileColor.entries, others.map { ProfileColor.of(it.color) }))
    }
    var limit by rememberSaveable(initial) { mutableStateOf(initial?.maxKmh?.roundToInt()?.coerceIn(MIN_LIMIT_KMH, MAX_LIMIT_KMH)) }
    var weight by rememberSaveable(initial) { mutableStateOf(initial?.weightKg?.toString().orEmpty()) }
    var confirmingDelete by remember { mutableStateOf(false) }

    Row(Modifier.fillMaxSize()) {
        Preview(
            title = stringResource(if (initial == null) R.string.profile_new else R.string.profile_edit),
            name = name,
            animal = animal,
            color = color,
            onCancel = onCancel,
            onDelete = if (initial != null) ({ confirmingDelete = true }) else null,
        )
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(Palette.Sand)
                .windowInsetsPadding(WindowInsets.systemBars)
                // Keeps Save above the keyboard while the name is being typed.
                .imePadding(),
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = SideMargin, end = SideMargin, top = 40.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                Field(R.string.field_name) { NameField(name, onChange = { name = it.takeCodePoints(MAX_NAME_LENGTH) }) }
                Field(R.string.field_animal) { AnimalGrid(animal, color, onPick = { animal = it }) }
                Field(R.string.field_color) { ColorRow(color, onPick = { color = it }) }
                if (initial != null) {
                    Field(R.string.speed_limit) { LimitStepper(limit, onChange = { limit = it }) }
                    Field(R.string.field_weight) { WeightField(weight, onChange = { weight = it.filter { c -> c in '0'..'9' }.take(3) }) }
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SideMargin, vertical = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onCancel, modifier = Modifier.height(64.dp), contentPadding = PaddingValues(horizontal = 24.dp)) {
                    Text(stringResource(R.string.action_cancel), style = MaterialTheme.typography.bodyLarge, color = Palette.Sea)
                }
                Button(
                    onClick = { onSave(name.trim(), animal, color.name, limit?.toFloat(), weight.toIntOrNull()) },
                    enabled = name.isNotBlank() && isValidWeight(weight),
                    modifier = Modifier.height(64.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Palette.Sea,
                        contentColor = Palette.Sand,
                        disabledContainerColor = Palette.Sea.copy(alpha = 0.12f),
                        disabledContentColor = Palette.Sea.copy(alpha = 0.5f),
                    ),
                    contentPadding = PaddingValues(horizontal = 40.dp),
                ) {
                    Text(stringResource(R.string.action_save), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }

    if (confirmingDelete && initial != null) {
        DeleteDialog(
            name = initial.name,
            sessions = sessions,
            onConfirm = {
                confirmingDelete = false
                onDelete()
            },
            onDismiss = { confirmingDelete = false },
        )
    }
}

/** The sea side: the disc as it will look on the picker, kept current as choices change. */
@Composable
private fun Preview(title: String, name: String, animal: String, color: ProfileColor, onCancel: () -> Unit, onDelete: (() -> Unit)?) {
    Column(
        Modifier
            .width(SeaWidth)
            .fillMaxHeight()
            .background(Palette.Sea)
            .windowInsetsPadding(WindowInsets.systemBars)
            .padding(start = SideMargin - 8.dp, end = 40.dp, top = 24.dp, bottom = 24.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier.size(64.dp),
                colors = IconButtonDefaults.iconButtonColors(containerColor = Palette.Foam.copy(alpha = 0.12f), contentColor = Palette.Foam),
            ) {
                Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back), modifier = Modifier.size(32.dp))
            }
            Text(
                title,
                style = MaterialTheme.typography.headlineLarge,
                color = Palette.Foam,
                modifier = Modifier.padding(start = 20.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        Column(Modifier.padding(start = 8.dp)) {
            ProfileDisc(animal, color.color, rank = null, size = 220.dp)
            Text(
                name.ifBlank { stringResource(R.string.field_name) },
                style = MaterialTheme.typography.displayLarge,
                color = if (name.isBlank()) Palette.Foam.copy(alpha = 0.5f) else Palette.Foam,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 20.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        if (onDelete != null) {
            TextButton(onClick = onDelete, modifier = Modifier.height(56.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
                Icon(painterResource(R.drawable.ic_delete), contentDescription = null, tint = FoamMuted, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.action_delete_profile), style = MaterialTheme.typography.bodyLarge, color = FoamMuted)
            }
        }
    }
}

@Composable
private fun Field(@StringRes label: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val locale = LocalConfiguration.current.locales[0]
        Text(stringResource(label).uppercase(locale), style = MaterialTheme.typography.labelMedium, color = Palette.Sea)
        content()
    }
}

@Composable
private fun NameField(name: String, onChange: (String) -> Unit) {
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        value = name,
        onValueChange = onChange,
        modifier = Modifier.width(440.dp).testTag("name"),
        textStyle = MaterialTheme.typography.titleLarge.copy(color = Palette.Sea),
        placeholder = { Text(stringResource(R.string.name_hint), style = MaterialTheme.typography.titleLarge) },
        trailingIcon = {
            Text(
                stringResource(R.string.name_length, name.codePointCount(0, name.length), MAX_NAME_LENGTH),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = Palette.Sea.copy(alpha = 0.7f),
                modifier = Modifier.padding(end = 16.dp),
            )
        },
        singleLine = true,
        shape = MaterialTheme.shapes.large,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Palette.Foam,
            unfocusedContainerColor = Palette.Foam,
            focusedBorderColor = Palette.Sea,
            unfocusedBorderColor = Palette.Sea.copy(alpha = 0.3f),
            cursorColor = Palette.Sea,
            focusedPlaceholderColor = Palette.Sea.copy(alpha = 0.5f),
            unfocusedPlaceholderColor = Palette.Sea.copy(alpha = 0.5f),
        ),
    )
}

/** The twelve animals in two rows; the picked one sits on the profile's colour. */
@Composable
private fun AnimalGrid(selected: String, color: ProfileColor, onPick: (String) -> Unit) {
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ANIMALS.chunked(ANIMALS.size / 2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { animal ->
                    val picked = animal == selected
                    Box(
                        Modifier
                            .size(64.dp)
                            .selectable(picked, role = Role.RadioButton, onClick = { onPick(animal) })
                            .background(if (picked) color.color else Palette.Sea.copy(alpha = 0.06f), CircleShape)
                            .then(if (picked) Modifier.border(3.dp, Palette.Sea, CircleShape) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(animal, fontSize = 32.sp)
                    }
                }
            }
        }
    }
}

/** The six disc colours; the picked one wears a sea ring with a gap, readable even on white. */
@Composable
private fun ColorRow(selected: ProfileColor, onPick: (ProfileColor) -> Unit) {
    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ProfileColor.entries.forEach { option ->
            val picked = option == selected
            val label = stringResource(option.label)
            Box(
                Modifier
                    .size(64.dp)
                    .selectable(picked, role = Role.RadioButton, onClick = { onPick(option) })
                    .semantics { contentDescription = label }
                    .then(if (picked) Modifier.border(3.dp, Palette.Sea, CircleShape) else Modifier)
                    .padding(7.dp)
                    .background(option.color, CircleShape)
                    .border(1.dp, Palette.Sea.copy(alpha = 0.2f), CircleShape),
            )
        }
    }
}

/** No limit, or 6 to 20 km/h one at a time; no limit sits above 20. */
@Composable
private fun LimitStepper(limit: Int?, onChange: (Int?) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StepButton(
            icon = R.drawable.ic_remove,
            description = stringResource(R.string.speed_limit_lower),
            enabled = limit == null || limit > MIN_LIMIT_KMH,
            onClick = { onChange(lowerLimit(limit)) },
        )
        Text(
            if (limit == null) stringResource(R.string.speed_limit_none) else stringResource(R.string.speed_limit_kmh, limit),
            style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
            color = Palette.Sea,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(168.dp),
        )
        StepButton(
            icon = R.drawable.ic_add,
            description = stringResource(R.string.speed_limit_raise),
            enabled = limit != null,
            onClick = { limit?.let { onChange(raiseLimit(it)) } },
        )
        Text(
            stringResource(R.string.speed_limit_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.Sea.copy(alpha = 0.8f),
            modifier = Modifier.padding(start = 24.dp),
        )
    }
}

/** Whole kilos, or nothing; out of range it says what fits instead of what it is for. */
@Composable
private fun WeightField(weight: String, onChange: (String) -> Unit) {
    val focusManager = LocalFocusManager.current
    val valid = isValidWeight(weight)
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = weight,
            onValueChange = onChange,
            modifier = Modifier.width(168.dp).testTag("weight"),
            textStyle = MaterialTheme.typography.titleLarge.copy(color = Palette.Sea, fontFeatureSettings = "tnum"),
            suffix = { Text(stringResource(R.string.weight_unit), style = MaterialTheme.typography.titleLarge, color = Palette.Sea.copy(alpha = 0.7f)) },
            singleLine = true,
            isError = !valid,
            shape = MaterialTheme.shapes.large,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Palette.Foam,
                unfocusedContainerColor = Palette.Foam,
                errorContainerColor = Palette.Foam,
                focusedBorderColor = Palette.Sea,
                unfocusedBorderColor = Palette.Sea.copy(alpha = 0.3f),
                errorBorderColor = Palette.Coral,
                cursorColor = Palette.Sea,
                errorCursorColor = Palette.Sea,
                errorTextColor = Palette.Sea,
            ),
        )
        Text(
            if (valid) stringResource(R.string.weight_hint) else stringResource(R.string.weight_out_of_range, MIN_WEIGHT_KG, MAX_WEIGHT_KG),
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.Sea.copy(alpha = if (valid) 0.8f else 1f),
            modifier = Modifier.padding(start = 24.dp),
        )
    }
}

@Composable
private fun StepButton(icon: Int, description: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(56.dp)
            .border(2.dp, Palette.Sea.copy(alpha = if (enabled) 1f else 0.2f), CircleShape),
        colors = IconButtonDefaults.iconButtonColors(contentColor = Palette.Sea, disabledContentColor = Palette.Sea.copy(alpha = 0.3f)),
    ) {
        Icon(painterResource(icon), contentDescription = description, modifier = Modifier.size(28.dp))
    }
}

/** Cuts to [max] characters the way saving counts them: an emoji is one, and never split in half. */
private fun String.takeCodePoints(max: Int): String =
    if (codePointCount(0, length) <= max) this else substring(0, offsetByCodePoints(0, max))

@Composable
private fun DeleteDialog(name: String, sessions: Int?, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.Sand,
        title = { Text(stringResource(R.string.delete_profile_title, name), style = MaterialTheme.typography.headlineMedium, color = Palette.Sea) },
        text = {
            val consequence = when (sessions) {
                null -> stringResource(R.string.delete_profile_undone)
                0 -> stringResource(R.string.delete_profile_no_sessions)
                else -> pluralStringResource(R.plurals.delete_profile_sessions, sessions, sessions)
            }
            Text(consequence, style = MaterialTheme.typography.bodyLarge, color = Palette.Sea)
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.height(56.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = Palette.Coral, contentColor = Palette.Foam),
                contentPadding = PaddingValues(horizontal = 28.dp),
            ) {
                // Bold at 20 sp counts as large text, which foam on coral is legible enough for.
                Text(stringResource(R.string.action_delete), style = MaterialTheme.typography.bodyLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(56.dp), contentPadding = PaddingValues(horizontal = 24.dp)) {
                Text(stringResource(R.string.action_cancel), style = MaterialTheme.typography.bodyLarge, color = Palette.Sea)
            }
        },
    )
}

@get:StringRes
private val ProfileColor.label: Int
    get() = when (this) {
        ProfileColor.SUN -> R.string.color_sun
        ProfileColor.CORAL -> R.string.color_coral
        ProfileColor.SEAWEED -> R.string.color_seaweed
        ProfileColor.FOAM -> R.string.color_foam
        ProfileColor.SHALLOWS -> R.string.color_shallows
        ProfileColor.BOUGAINVILLEA -> R.string.color_bougainvillea
    }
