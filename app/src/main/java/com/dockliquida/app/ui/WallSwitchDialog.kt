package com.dockliquida.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dockliquida.app.data.SavedDock
import com.dockliquida.app.data.Store
import com.dockliquida.app.data.Wall
import com.dockliquida.app.data.filterWalls

/*
 * WallSwitchDialog.kt
 * --------------------------------------------------------------------------
 * "Trocar de wallpaper" dentro do editor: lista as fotos que já estão no app (da mesma galeria da que está aberta),
 * com busca e filtro de favoritas. Tocar numa foto abre ELA no editor; o que foi editado na foto anterior já foi salvo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WallSwitchDialog(
    walls: List<Wall>, currentId: String?, store: Store, sharedDock: SavedDock?,
    onPick: (String) -> Unit, onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    var onlyFav by remember { mutableStateOf(false) }
    val shown = remember(walls, query, onlyFav) { filterWalls(walls.sortedByDescending { it.addedAt }, query, onlyFav) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(16.dp), shape = RoundedCornerShape(28.dp), color = cs.surfaceContainerHigh) {
            Column {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Trocar de wallpaper", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = onDismiss) { Text("Fechar") }
                }
                Text(
                    "Toque numa foto para editá-la. O que você alterou nesta foto já fica salvo.",
                    Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant
                )
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it.take(40) },
                        placeholder = { Text("Buscar pelo nome da foto") }, singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Clear, "Limpar busca") } },
                        modifier = Modifier.fillMaxWidth()
                    )
                    FilterChip(
                        selected = onlyFav, onClick = { onlyFav = !onlyFav }, label = { Text("Favoritas") },
                        leadingIcon = { Icon(if (onlyFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null, Modifier.size(18.dp)) }
                    )
                }
                if (shown.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("Nenhuma foto encontrada.", color = cs.onSurfaceVariant)
                } else LazyVerticalGrid(
                    GridCells.Adaptive(96.dp), Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(shown, key = { it.id }) { w ->
                        val isCurrent = w.id == currentId
                        val shape = RoundedCornerShape(16.dp)
                        Box(
                            Modifier.pressScale(0.96f).aspectRatio(0.62f).clip(shape)
                                .border(if (isCurrent) 3.dp else 1.dp, if (isCurrent) cs.primary else cs.outlineVariant, shape)
                                .clickable { if (isCurrent) onDismiss() else onPick(w.id) }
                        ) {
                            WallpaperThumbnail(w, store, sharedDock, Modifier.fillMaxSize())
                            if (w.favorite) Icon(
                                Icons.Rounded.Favorite, "Favorita", Modifier.align(Alignment.TopStart).padding(6.dp).size(18.dp), tint = Color(0xFFFF5A7A)
                            )
                            if (isCurrent) Box(
                                Modifier.align(Alignment.BottomCenter).padding(6.dp).clip(CircleShape).background(cs.primary).padding(horizontal = 8.dp, vertical = 3.dp)
                            ) { Text("Editando", style = MaterialTheme.typography.labelSmall, color = cs.onPrimary) }
                        }
                    }
                }
            }
        }
    }
}
