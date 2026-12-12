package io.github.bonfiglioalessio.openlauncher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.github.bonfiglioalessio.openlauncher.R
import io.github.bonfiglioalessio.openlauncher.data.model.AppInfo
import io.github.bonfiglioalessio.openlauncher.data.model.MAX_CUSTOM_APP_LABEL_LENGTH
import io.github.bonfiglioalessio.openlauncher.ui.theme.SheetInk

/**
 * Lets the user give [app] a different name. Saving an empty field, or tapping
 * "Use original name", brings back the label the app ships with.
 */
@Composable
fun RenameAppSheet(
    app: AppInfo,
    onSave: (label: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var field by remember(app.appKey) {
        // Whole name selected, so typing replaces it straight away.
        mutableStateOf(TextFieldValue(app.appLabel, selection = TextRange(0, app.appLabel.length)))
    }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(app.appKey) { focusRequester.requestFocus() }

    val save = {
        onSave(field.text)
        onDismiss()
    }

    NiagaraBottomSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 22.dp, vertical = 6.dp),
        ) {
            Text(
                text = stringResource(R.string.rename_app_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = SheetInk,
            )
            if (app.hasCustomLabel) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.rename_app_original, app.systemLabel),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SheetInk.copy(alpha = 0.6f),
                )
            }
            Spacer(modifier = Modifier.height(14.dp))

            val inputShape = RoundedCornerShape(14.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(inputShape)
                    .background(SheetInk.copy(alpha = 0.08f))
                    .border(1.dp, SheetInk.copy(alpha = 0.14f), inputShape)
                    .padding(horizontal = 14.dp, vertical = 11.dp),
            ) {
                if (field.text.isEmpty()) {
                    Text(
                        text = app.systemLabel,
                        style = MaterialTheme.typography.bodyLarge,
                        color = SheetInk.copy(alpha = 0.45f),
                    )
                }
                BasicTextField(
                    value = field,
                    onValueChange = { updated ->
                        field = if (updated.text.length <= MAX_CUSTOM_APP_LABEL_LENGTH) {
                            updated
                        } else {
                            updated.copy(text = updated.text.take(MAX_CUSTOM_APP_LABEL_LENGTH))
                        }
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = SheetInk),
                    cursorBrush = SolidColor(SheetInk),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                if (app.hasCustomLabel) {
                    TextButton(
                        onClick = {
                            onSave("")
                            onDismiss()
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.rename_app_reset),
                            color = SheetInk.copy(alpha = 0.72f),
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                }
                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = SheetInk.copy(alpha = 0.72f),
                    )
                }
                TextButton(onClick = save) {
                    Text(
                        text = stringResource(R.string.action_save),
                        color = SheetInk,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
