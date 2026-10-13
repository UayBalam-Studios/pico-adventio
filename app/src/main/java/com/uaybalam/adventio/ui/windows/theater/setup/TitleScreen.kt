package com.uaybalam.adventio.ui.windows.theater.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.uaybalam.adventio.R
import com.uaybalam.adventio.config.UiConfig
import com.uaybalam.adventio.ui.theme.AdventioArt
import com.uaybalam.adventio.ui.theme.AdventioType

/** UI-01 on the screen region: logo, wordmark and tagline. Play and Settings live in the console. */
@Composable
fun TitleScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Logo()
        Spacer(Modifier.height(UiConfig.TITLE_GAP_DP.dp))
        Text(
            text = stringResource(R.string.app_name),
            color = PicoTheme.colorScheme.labelPrimary,
            style = AdventioType.wordmark(PicoTheme.typography.displayLarge),
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.tagline),
            color = PicoTheme.colorScheme.labelPrimary,
            style = PicoTheme.typography.displaySmall,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Logo() {
    Box(modifier = Modifier.size(UiConfig.LOGO_DP.dp), contentAlignment = Alignment.Center) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(UiConfig.LOGO_DIAMOND_INSET_DP.dp)
                    .rotate(45f)
                    .clip(RoundedCornerShape(UiConfig.LOGO_CORNER_DP.dp))
                    .background(Brush.linearGradient(AdventioArt.LogoStops)),
        )
        Text(
            text = stringResource(R.string.logo_letter),
            color = AdventioArt.LogoInk,
            style = PicoTheme.typography.displayLarge,
        )
    }
}
