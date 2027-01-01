package com.amusicas.vlcsync.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.amusicas.vlcsync.player.OutputTarget
import com.amusicas.vlcsync.ui.theme.A58Blue
import com.amusicas.vlcsync.ui.theme.A58Border
import com.amusicas.vlcsync.ui.theme.A58BottomNavBg
import com.amusicas.vlcsync.ui.theme.A58Orange
import com.amusicas.vlcsync.ui.theme.A58PlayerTheme
import com.amusicas.vlcsync.ui.theme.A58Success
import com.amusicas.vlcsync.ui.theme.A58TextPrimary
import com.amusicas.vlcsync.ui.theme.A58TextSecondary
import com.amusicas.vlcsync.ui.theme.A58Tokens

enum class A58Tab(val label: String, val icon: ImageVector) {
    PLAYLISTS("Playlists", Icons.Rounded.LibraryMusic),
    HOME("Início", Icons.Rounded.Home),
    SEARCH("Pesquisar", Icons.Rounded.Search),
    PC("PC", Icons.Rounded.Computer)
}

@Composable
fun A58BottomNavBar(
    selectedTab: A58Tab,
    onSelectTab: (A58Tab) -> Unit,
    outputTarget: OutputTarget,
    pcConnected: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = A58BottomNavBg
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = A58Border, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(A58Tokens.BottomNavHeight)
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                A58Tab.entries.forEach { tab ->
                    val selected = tab == selectedTab
                    val activeColor = if (tab == A58Tab.PC && outputTarget == OutputTarget.PC) {
                        A58Blue
                    } else {
                        A58Orange
                    }
                    val contentColor = if (selected) activeColor else A58TextSecondary

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectTab(tab) }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = contentColor,
                                modifier = Modifier.size(23.dp)
                            )
                            if (tab == A58Tab.PC && (pcConnected || outputTarget == OutputTarget.PC)) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 3.dp, y = (-2).dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (outputTarget == OutputTarget.PC) A58Blue else A58Success)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) A58TextPrimary else A58TextSecondary,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "Bottom Nav Bar (Home Selected)", showBackground = true, backgroundColor = 0xFF0F1117)
@Composable
private fun A58BottomNavBarPreview() {
    A58PlayerTheme {
        A58BottomNavBar(
            selectedTab = A58Tab.HOME,
            onSelectTab = {},
            outputTarget = OutputTarget.PHONE,
            pcConnected = true
        )
    }
}

@Preview(name = "Bottom Nav Bar (PC Active)", showBackground = true, backgroundColor = 0xFF0F1117)
@Composable
private fun A58BottomNavBarPcPreview() {
    A58PlayerTheme {
        A58BottomNavBar(
            selectedTab = A58Tab.PC,
            onSelectTab = {},
            outputTarget = OutputTarget.PC,
            pcConnected = true
        )
    }
}
