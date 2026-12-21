package com.dockliquida.app.ui

import android.app.TimePickerDialog
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dockliquida.app.data.Album
import com.dockliquida.app.data.DN_MODE_THEME
import com.dockliquida.app.data.DN_MODE_TIME
import com.dockliquida.app.data.SavedDock
import com.dockliquida.app.data.Wall
import com.dockliquida.app.data.formatMinutes
import com.dockliquida.app.system.RotationOutcome
import com.dockliquida.app.system.RotationWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * DayNightCard.kt
 * --------------------------------------------------------------------------
 * O painel que aparece no topo de um álbum "Dia e noite". Mostra os 2 espaços (foto do dia e foto da noite), deixa
 * trocar um pelo outro, ligar/desligar o álbum e escolher QUANDO trocar: pelo horário (você escolhe a hora em que o
 * dia e a noite começam) ou pelo tema claro/escuro do celular.
 * Quem realmente troca o wallpaper, com o app fechado, é o RotationWorker (veja applyDayNight lá).
 */
@Composable
internal fun DayNightCard(album: Album, members: List<Wall>, vm: AppVM, sharedDock: SavedDock?, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val mode by vm.prefs.dnMode.collectAsState()
    val dayStart by vm.prefs.dnDayStart.collectAsState()
    val nightStart by vm.prefs.dnNightStart.collectAsState()
    val rotOn by vm.prefs.rotOn.collectAsState()
    val dayWall = members.firstOrNull { it.id == album.dayId }
    val nightWall = members.firstOrNull { it.id == album.nightId }

    /** Confere agora qual foto deveria estar aplicada e aplica se ainda não estiver (não faz nada se o álbum estiver desligado). */
    fun syncNow(force: Boolean = false) {
        scope.launch {
            // IO (e não Main): renderizar o wallpaper é pesado e bloqueia esperando disco.
            val result = withContext(Dispatchers.IO) { RotationWorker.syncDayNight(ctx, force) }
            if (result == RotationOutcome.FAILED) Toast.makeText(ctx, "Não foi possível aplicar o wallpaper agora. Tente novamente.", Toast.LENGTH_SHORT).show()
        }
    }

    /** Abre o relógio do Android para escolher uma hora e devolve em minutos desde a meia-noite. */
    fun pickTime(currentMinutes: Int, onPicked: (Int) -> Unit) {
        TimePickerDialog(ctx, { _, hour, minute -> onPicked(hour * 60 + minute) }, currentMinutes / 60, currentMinutes % 60, true).show()
    }

    Card(modifier, shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerHigh)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Dia e noite", style = MaterialTheme.typography.titleMedium)
                    Text("A troca automática alterna só entre estas duas fotos.", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                }
                Switch(album.dnActive, { on ->
                    if (on && dayWall == null && nightWall == null) {
                        Toast.makeText(ctx, "Coloque as fotos de dia e de noite no álbum antes de ligar.", Toast.LENGTH_LONG).show()
                    } else {
                        vm.store.setDayNightActive(album.id, on)
                        if (on && !vm.prefs.rotOn.value) vm.prefs.setRotOn(true)   // sem "Trocar sozinho" ligado nada trocaria
                        RotationWorker.reschedule(ctx)                              // com o Dia e noite, o Android confere a cada ~15 min
                        if (on) syncNow(force = true)                               // já aplica a foto certa para este momento (mesmo que outra tenha sido aplicada na mão)
                    }
                })
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DayNightSlot("Dia", dayWall, vm, sharedDock, Modifier.weight(1f))
                DayNightSlot("Noite", nightWall, vm, sharedDock, Modifier.weight(1f))
            }
            if (members.size < 2) Text(
                "Coloque 2 fotos neste álbum (menu ⋮ › Adicionar): uma será a do dia e a outra a da noite.",
                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant
            )
            OutlinedButton(
                onClick = { vm.store.swapDayNight(album.id); syncNow() },
                enabled = dayWall != null || nightWall != null,
                modifier = Modifier.fillMaxWidth().pressScale()
            ) { Text("Inverter dia e noite") }

            Text("Quando trocar", style = MaterialTheme.typography.titleSmall)
            Segmented(
                listOf(DN_MODE_TIME to "Horário", DN_MODE_THEME to "Tema do celular"), mode,
                { vm.prefs.setDnMode(it); syncNow() }, Modifier.fillMaxWidth()
            )
            if (mode == DN_MODE_TIME) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickTime(dayStart) { vm.prefs.setDnDayStart(it); syncNow() } }, modifier = Modifier.weight(1f)) {
                        Text("Dia às ${formatMinutes(dayStart)}")
                    }
                    OutlinedButton(onClick = { pickTime(nightStart) { vm.prefs.setDnNightStart(it); syncNow() } }, modifier = Modifier.weight(1f)) {
                        Text("Noite às ${formatMinutes(nightStart)}")
                    }
                }
            } else {
                Text(
                    "Celular no modo escuro = foto da noite. Modo claro = foto do dia (segue a configuração do Android).",
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant
                )
            }

            if (album.dnActive && !rotOn) {
                Text("A troca automática está desligada nos Ajustes, então nada vai trocar.", style = MaterialTheme.typography.bodyMedium, color = cs.error)
                TextButton(onClick = { vm.prefs.setRotOn(true); RotationWorker.reschedule(ctx); syncNow() }) { Text("Ligar troca automática") }
            }
            Text(
                "Com o app fechado, o Android confere a cada ~15 minutos, então a troca pode demorar alguns minutos depois da hora.",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant
            )
        }
    }
}

/** Um dos dois espaços: a miniatura da foto (ou "Vazio") com o nome do período embaixo. */
@Composable
private fun DayNightSlot(label: String, wall: Wall?, vm: AppVM, sharedDock: SavedDock?, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.62f).clip(shape).background(cs.surfaceVariant).border(1.dp, cs.outlineVariant, shape),
            contentAlignment = Alignment.Center
        ) {
            if (wall != null) WallpaperThumbnail(wall, vm.store, sharedDock, Modifier.fillMaxSize())
            else Text("Vazio", color = cs.onSurfaceVariant)
        }
        Text(label, Modifier.align(Alignment.CenterHorizontally), style = MaterialTheme.typography.titleSmall)
    }
}
