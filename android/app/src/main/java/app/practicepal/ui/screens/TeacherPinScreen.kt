package app.practicepal.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.practicepal.R
import app.practicepal.content.Lang
import app.practicepal.security.TeacherPin
import app.practicepal.ui.BigButton
import app.practicepal.ui.Screen
import app.practicepal.ui.SecondaryButton

/** Teacher mode entry. On first use the teacher sets a PIN; afterwards it is checked. */
@Composable
fun TeacherPinScreen(
    lang: Lang,
    onLang: (Lang) -> Unit,
    pinIsSet: Boolean,
    error: String?,
    onSetPin: (String) -> Unit,
    onCheckPin: (String) -> Unit,
    onCancel: () -> Unit,
) {
    var pin by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf("") }
    var mismatch by rememberSaveable { mutableStateOf(false) }
    val digitsOnly = { s: String -> s.filter { it.isDigit() }.take(6) }

    Screen(stringResource(R.string.teacher_mode), lang, onLang) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(if (pinIsSet) R.string.pin_enter else R.string.pin_set_first),
                style = MaterialTheme.typography.titleMedium,
            )
            PinField(pin, { pin = digitsOnly(it) }, stringResource(R.string.pin_label))
            if (!pinIsSet) PinField(confirm, { confirm = digitsOnly(it) }, stringResource(R.string.pin_confirm))
            val message = when {
                mismatch -> stringResource(R.string.pin_mismatch)
                else -> error
            }
            if (message != null) Text(message, color = MaterialTheme.colorScheme.error)
            BigButton(
                stringResource(R.string.continue_label),
                enabled = TeacherPin.isValid(pin) && (pinIsSet || confirm.length == pin.length),
                onClick = {
                    if (pinIsSet) {
                        onCheckPin(pin)
                        pin = ""
                    } else if (pin != confirm) {
                        mismatch = true
                    } else {
                        onSetPin(pin)
                    }
                },
            )
            SecondaryButton(stringResource(R.string.cancel), onCancel)
        }
    }
}

@Composable
private fun PinField(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
    )
}
