package com.dockliquida.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dockliquida.app.data.Prefs
import com.dockliquida.app.data.SavedDock
import com.dockliquida.app.data.Store
import com.dockliquida.app.data.Wall
import com.dockliquida.app.data.showsHomeDock

/** Observada uma vez por tela, inclusive nas galerias com muitas miniaturas. */
@Composable
internal fun Prefs.currentSharedDock(): SavedDock? =
    if (individual.collectAsState().value) null else savedDock.collectAsState().value

@Composable
internal fun WallpaperThumbnail(wall: Wall, store: Store, sharedDock: SavedDock?, modifier: Modifier = Modifier) {
    val showDock = remember(wall, sharedDock) { wall.showsHomeDock(sharedDock) }
    val showLock = wall.lock?.enabled == true
    Box(modifier.semantics { contentDescription = wall.name }) {
        Thumb(store.thumb(wall.id), Modifier.matchParentSize(), revision = wall.rev)
        if (showDock || showLock) {
            Row(
                Modifier.align(Alignment.TopEnd).padding(7.dp)
                    .background(Color.Black.copy(alpha = 0.72f), CircleShape)
                    .padding(horizontal = 5.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showDock) Icon(PopupIcons.Dock, "Dock na tela inicial", Modifier.size(16.dp), tint = Color.White)
                if (showLock) Icon(PopupIcons.Lock, "Tela de bloqueio configurada", Modifier.size(16.dp), tint = Color.White)
            }
        }
    }
}
