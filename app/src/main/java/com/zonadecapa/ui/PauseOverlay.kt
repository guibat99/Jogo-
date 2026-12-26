package com.zonadecapa.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.zonadecapa.R
import com.zonadecapa.ui.theme.ObsidianBg
import com.zonadecapa.ui.theme.ObsidianSurface
import com.zonadecapa.ui.theme.SlateBorder
import com.zonadecapa.ui.theme.TacticalAmber

@Composable
fun PauseOverlay(
    onResume: () -> Unit,
    onSettings: () -> Unit,
    onLobby: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg.copy(alpha = 0.68f)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = ObsidianSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, SlateBorder),
            modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.pause_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                Button(
                    onClick = onResume,
                    colors = ButtonDefaults.buttonColors(containerColor = TacticalAmber, contentColor = Color(0xFF140A00)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("resume_button")
                ) {
                    Text(stringResource(R.string.resume), style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onSettings,
                    border = BorderStroke(1.dp, SlateBorder),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pause_settings_button")
                ) {
                    Text(stringResource(R.string.settings), style = MaterialTheme.typography.labelLarge, color = Color.White)
                }
                OutlinedButton(
                    onClick = onLobby,
                    border = BorderStroke(1.dp, SlateBorder),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pause_lobby_button")
                ) {
                    Text(stringResource(R.string.back_to_lobby), style = MaterialTheme.typography.labelLarge, color = Color.White)
                }
            }
        }
    }
}
