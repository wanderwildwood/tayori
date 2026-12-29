package net.thunderbird.core.ui.setting.dialog.ui.components.list.value

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import net.thunderbird.components.ui.bolt.atom.Switch
import net.thunderbird.components.ui.bolt.atom.text.TextBodyMedium
import net.thunderbird.components.ui.bolt.atom.text.TextTitleMedium
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.core.ui.setting.SettingValue

@Composable
internal fun SwitchItem(
    setting: SettingValue.Switch,
    onSettingValueChange: (SettingValue<*>) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .toggleable(
                value = setting.value,
                role = Role.Switch,
                onValueChange = { onSettingValueChange(setting.copy(value = it)) },
            )
            .padding(BoltTheme.spacings.double)
            .heightIn(min = 48.dp),
    ) {
        Column(
            Modifier.weight(1f),
        ) {
            TextTitleMedium(text = setting.title())
            setting.description()?.let {
                TextBodyMedium(text = it)
            }
        }
        Spacer(modifier = Modifier.width(BoltTheme.spacings.default))
        Switch(
            checked = setting.value,
            onCheckedChange = null,
        )
    }
}
