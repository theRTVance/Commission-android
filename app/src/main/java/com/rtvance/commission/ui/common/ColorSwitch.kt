package com.rtvance.commission.ui.common

import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.rtvance.commission.ui.theme.CommissionColors

/** On is green, off is amber: a grey off state reads as "disabled / required", which confused the paid toggle. */
@Composable
fun ColorSwitch(checked: Boolean, onChange: (Boolean) -> Unit) = Switch(
    checked, onChange,
    colors = SwitchDefaults.colors(
        checkedTrackColor = CommissionColors.Money, checkedThumbColor = Color.White, checkedBorderColor = CommissionColors.Money,
        uncheckedTrackColor = CommissionColors.Pending, uncheckedThumbColor = Color.White, uncheckedBorderColor = CommissionColors.Pending,
    ),
)
