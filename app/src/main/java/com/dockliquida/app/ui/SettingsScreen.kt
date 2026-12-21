package com.dockliquida.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.toArgb
import java.util.Locale
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dockliquida.app.BuildConfig
import com.dockliquida.app.data.BackupLocation
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.CancellationException
import com.dockliquida.app.data.Backup
import com.dockliquida.app.system.RotationOutcome
import com.dockliquida.app.system.RotationWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.widget.Toast
import android.content.ActivityNotFoundException
import com.dockliquida.app.system.BatteryOptimization
import android.text.format.DateUtils
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween

@Composable
private fun SwitchRow(title: String, sub: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title); Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Switch(on, onChange)
    }
}

/** Ajustes (Material 3): cartões em camadas com interruptores e seletores. */
@Composable
fun SettingsScreen(vm: AppVM, bottomPad: Dp) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val p = vm.prefs
    val theme by p.theme.collectAsState(); val quality by p.quality.collectAsState()
    val individual by p.individual.collectAsState(); val glassFull by p.glassFull.collectAsState()
    val dynamicColors by p.dynamicColors.collectAsState()
    val rotOn by p.rotOn.collectAsState(); val hours by p.rotHours.collectAsState(); val target by p.rotTarget.collectAsState()
    val order by p.rotationOrder.collectAsState()
    val walls by vm.store.walls.collectAsState()
    // A fila depende das imagens E dos álbuns marcados no slideshow: sem observar os álbuns, o número ficava desatualizado
    // ao ligar/desligar um álbum do slideshow.
    val allAlbums by vm.store.albums.collectAsState()
    val queue = remember(walls, allAlbums) { vm.store.rotationQueue().size }
    val dayNightAlbum = allAlbums.firstOrNull { it.dayNight && it.dnActive }      // álbum Dia e noite ligado (se houver)

    // ---- economia de bateria do Android ----
    var batteryFree by remember { mutableStateOf(BatteryOptimization.isIgnoring(ctx)) }
    // O diálogo/lista do sistema devolve o controle aqui ao fechar: relemos o estado real e reaplicamos o agendamento
    // (o agendamento muda de restrições conforme o app esteja livre ou não da economia de bateria).
    val batteryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        batteryFree = BatteryOptimization.isIgnoring(ctx)
        if (rotOn) RotationWorker.schedule(ctx, hours)
    }

    // ---- backup .dckl ----
    var switching by remember { mutableStateOf(false) }             // true enquanto "Trocar agora" está renderizando
    var busy by remember { mutableStateOf<String?>(null) }          // texto do "aguarde" (null = livre)
    var askRestore by remember { mutableStateOf(false) }            // confirmação antes de restaurar
    var backupFolder by remember { mutableStateOf(BackupLocation.folder(ctx)) }
    var exportAfterPick by rememberSaveable { mutableStateOf(false) }

    fun exportBackup() {
        if (busy != null) return
        busy = "Gerando backup…"
        scope.launch {
            try {
                val n = BackupLocation.export(ctx)
                Toast.makeText(ctx, "Backup salvo com $n imagem(ns).", Toast.LENGTH_LONG).show()
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                Toast.makeText(ctx, "Memória insuficiente para gerar o backup.", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(ctx, "Falha no backup: ${e.message}. Confira a pasta de backup.", Toast.LENGTH_LONG).show()
            } finally { busy = null }
        }
    }
    val backupFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val exportNow = exportAfterPick
        exportAfterPick = false
        if (uri != null) {
            try {
                BackupLocation.rememberFolder(ctx, uri)
                backupFolder = uri
                if (exportNow) exportBackup()
            } catch (e: Exception) {
                Toast.makeText(ctx, "Não foi possível usar esta pasta: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
    // Restaurar: escolhe um arquivo .dckl (o tipo MIME dele é desconhecido, então liberamos todos)
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = "Restaurando backup…"
            try {
                val n = Backup.import(ctx, uri)
                // (o agendamento da troca automática já é reaplicado dentro de Backup.import)
                Toast.makeText(ctx, "Backup restaurado: $n imagem(ns).", Toast.LENGTH_LONG).show()
            } catch (e: Throwable) { Toast.makeText(ctx, e.message ?: "Falha ao restaurar.", Toast.LENGTH_LONG).show() } finally { busy = null }
        }
    }

    Column(Modifier.statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = bottomPad + 16.dp)) {
        Text("Ajustes", Modifier.cascadeIn(0).padding(top = 24.dp, bottom = 8.dp), style = MaterialTheme.typography.headlineMedium)
        SectionCard("Aparência", Modifier.cascadeIn(1)) {
            Text("Tema da interface", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Segmented(listOf("auto" to "Auto", "claro" to "Claro", "escuro" to "Escuro"), theme, { p.setTheme(it) }, Modifier.fillMaxWidth())
            val amoled by p.amoled.collectAsState()
            SwitchRow("Modo AMOLED", "Fundo preto puro no tema escuro. Economiza bateria em telas OLED.", amoled) { p.setAmoled(it) }
            SwitchRow("Cores do sistema (Material You)", "Ligado: cores do wallpaper. Desligado: branco, preto e cinza.", dynamicColors) { p.setDynamicColors(it) }
            // A amostra acompanha o tema efetivamente aplicado: Material You ou cores neutras.
            val colors = MaterialTheme.colorScheme
            Text(
                "Paleta de cores",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    colors.primary,
                    colors.primaryContainer,
                    colors.secondaryContainer,
                    colors.surfaceVariant
                ).forEach { color ->
                    var showColorMenu by remember { mutableStateOf(false) }

                    val hex = String.format(
                        Locale.ROOT,
                        "#%06X",
                        color.toArgb() and 0xFFFFFF
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(34.dp)
                                .background(color, RoundedCornerShape(7.dp))
                                .border(
                                    1.dp,
                                    colors.outline.copy(alpha = 0.25f),
                                    RoundedCornerShape(7.dp)
                                )
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clickable(
                                    onClickLabel = "Mostrar opção de copiar a cor"
                                ) {
                                    showColorMenu = true
                                }
                        )

                        DropdownMenu(
                            expanded = showColorMenu,
                            onDismissRequest = { showColorMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Copiar $hex") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = PopupIcons.Clipboard,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = {
                                    val clipboard = ctx.getSystemService(
                                        Context.CLIPBOARD_SERVICE
                                    ) as ClipboardManager

                                    clipboard.setPrimaryClip(
                                        ClipData.newPlainText("Cor hexadecimal", hex)
                                    )

                                    showColorMenu = false

                                    if (Build.VERSION.SDK_INT < 33) {
                                        Toast.makeText(
                                            ctx,
                                            "Cor $hex copiada",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            )
                        }
                    }
                }
            }
            SwitchRow("Liquid Glass completo", "Ligado: vidro na barra e botões. Desligado: Material 3.", glassFull) { p.setGlassFull(it) }
        }
        SectionCard("Editor", Modifier.cascadeIn(2)) {
            SwitchRow("Dock individual", "Cada wallpaper guarda a própria Dock", individual) { p.setIndividual(it) }
            Text("Qualidade da prévia (rápida economiza bateria)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Segmented(listOf("0.6" to "Rápida", "1.0" to "Normal", "1.6" to "Nítida"), quality.toString(), { p.setQuality(it.toFloat()) }, Modifier.fillMaxWidth())
        }
        SectionCard("Troca automática", Modifier.cascadeIn(3)) {
            SwitchRow("Trocar sozinho", if (dayNightAlbum != null) "Álbum Dia e noite \"${dayNightAlbum.name}\" ligado · troca pelo horário ou pelo tema do celular" else if (queue == 0) "Nenhuma imagem na fila: adicione imagens à galeria automática (ou aos álbuns marcados no slideshow)" else "Funciona com o app fechado · $queue imagem(ns) na fila", rotOn) {
                p.setRotOn(it); if (it) RotationWorker.schedule(ctx, hours) else RotationWorker.cancel(ctx)
            }
            SwitchRow("Ordem personalizada", "Escolha a sequência em Galeria automática › Escolher ordem.", order.enabled) {
                p.setRotationOrder(enabled = it)
            }
            SwitchRow("Sem economia de bateria", "O Android costuma atrasar as trocas com o app fechado. Ligue para ele não limitar este app (gasta um pouco mais de bateria)", batteryFree) { want ->
                try {
                    // Ligar: diálogo "Permitir". Desligar: o Android só deixa isso na lista de apps (o app não consegue desfazer sozinho).
                    batteryLauncher.launch(if (want) BatteryOptimization.requestIntent(ctx) else BatteryOptimization.listIntent())
                    if (!want) Toast.makeText(ctx, "Na lista, procure o Dock Líquida e escolha \"Otimizar\".", Toast.LENGTH_LONG).show()
                } catch (e: ActivityNotFoundException) {
                    Toast.makeText(ctx, "Abra Ajustes do Android → Bateria e libere o Dock Líquida em segundo plano.", Toast.LENGTH_LONG).show()
                }
            }
            // Prova de que a troca funciona com o app fechado: quando foi a última troca feita sozinha.
            val lastAuto = remember(rotOn, queue, dayNightAlbum?.id) { RotationWorker.lastAutoAt(ctx) }
            Text(
                if (lastAuto > 0L) "Última troca automática: ${DateUtils.getRelativeTimeSpanString(lastAuto, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)}"
                else if (rotOn) "Nenhuma troca automática ainda: a primeira acontece depois do intervalo escolhido."
                else "Troca automática desligada.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            // Aviso de diagnóstico: o Android está limitando o app? (reconsultado quando a isenção de bateria muda)
            val limitWarning = remember(batteryFree, lastAuto) { BatteryOptimization.limitWarning(ctx, RotationWorker.lastBackgroundBucket(ctx)) }
            if (limitWarning != null) Text(limitWarning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            Text(
                if (BatteryOptimization.isSamsung())
                    "A troca só acontece quando você abre o app? O Samsung coloca apps parados em \"suspensão\" e eles deixam de trocar o wallpaper. Em Bateria › Limites de uso em segundo plano: desligue \"Colocar apps não usados em suspensão\" e adicione o Dock Líquida em \"Apps que nunca entram em suspensão\". Em Informações do app › Bateria, escolha \"Sem restrições\"."
                else
                    "A troca só acontece quando você abre o app? Alguns celulares (Xiaomi, Oppo, Vivo, Huawei…) encerram apps em segundo plano. Deixe a bateria do Dock Líquida em \"Sem restrições\" e ligue \"Inicialização automática\" (quando existir).",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
                onClick = {
                    // Tenta a tela do fabricante (Xiaomi: Inicialização automática; Samsung: Bateria); se não abrir, cai nas
                    // "Informações do app" do Android.
                    val options = listOfNotNull(
                        BatteryOptimization.autostartIntent(), BatteryOptimization.samsungBatteryIntent(), BatteryOptimization.appDetailsIntent(ctx)
                    )
                    val opened = options.any { intent -> runCatching { ctx.startActivity(intent) }.isSuccess }
                    if (!opened) Toast.makeText(ctx, "Abra Ajustes do Android → Apps → Dock Líquida → Bateria.", Toast.LENGTH_LONG).show()
                },
                modifier = Modifier.fillMaxWidth().pressScale()
            ) { Text(if (BatteryOptimization.isSamsung()) "Abrir ajustes de bateria do Samsung" else "Liberar segundo plano do aparelho") }
            Text(if (dayNightAlbum != null) "Intervalo (ignorado enquanto o Dia e noite estiver ligado)" else "Intervalo", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Segmented(listOf(6, 12, 24, 48).map { "$it" to "$it h" }, hours.toString(), { p.setRotHours(it.toInt()); if (rotOn) RotationWorker.schedule(ctx, it.toInt()) }, Modifier.fillMaxWidth())
            Text("Aplicar em", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Segmented(listOf("home" to "Início", "lock" to "Bloqueio", "both" to "Ambas"), target, { p.setRotTarget(it) }, Modifier.fillMaxWidth())
            // Desliga o botão enquanto renderiza: toques repetidos abriam várias renderizações pesadas ao mesmo tempo
            // (risco de estourar a memória) e avançavam a fila mais de uma vez.
            FilledTonalButton(
                enabled = !switching,
                onClick = {
                    switching = true
                    scope.launch {
                        try {
                            // IO (e não Default): a troca bloqueia esperando disco/trava, o que não combina com o pool de cálculo.
                            val result = withContext(Dispatchers.IO) { RotationWorker.applyNextResult(ctx) }
                            val msg = when (result) {
                                RotationOutcome.APPLIED -> "Wallpaper trocado!"
                                RotationOutcome.NO_IMAGES -> "Adicione imagens na galeria automática."
                                else -> "Não foi possível trocar o wallpaper. Tente novamente."
                            }
                            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                        } finally { switching = false }
                    }
                },
                modifier = Modifier.fillMaxWidth().pressScale()
            ) { Text("Trocar agora") }
        }
        SectionCard("Backup", Modifier.cascadeIn(4)) {
            Text(
                "Salva num único arquivo .${Backup.EXT} as suas imagens, álbuns, ajustes de cada dock e preferências.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            // O rótulo da pasta troca com um fade quando você escolhe/altera a pasta.
            Crossfade(targetState = backupFolder, animationSpec = tween(250), label = "backupFolderLabel") { folder ->
                Text(
                    folder?.let { "Pasta de backup: ${BackupLocation.label(it)}" }
                        ?: "No primeiro backup, escolha a pasta onde os arquivos serão salvos.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Button(onClick = {
                val folder = backupFolder
                if (folder == null || !BackupLocation.canWrite(ctx, folder)) {
                    exportAfterPick = true
                    backupFolderLauncher.launch(folder)
                } else exportBackup()
            }, enabled = busy == null, modifier = Modifier.fillMaxWidth().pressScale()) {
                Text("Exportar backup (.${Backup.EXT})")
            }
            OutlinedButton(onClick = {
                exportAfterPick = false
                backupFolderLauncher.launch(backupFolder)
            }, enabled = busy == null, modifier = Modifier.fillMaxWidth().pressScale()) {
                Text("Alterar pasta de backup")
            }
            OutlinedButton(onClick = { askRestore = true }, Modifier.fillMaxWidth().pressScale()) { Text("Restaurar backup") }
        }
        SectionCard("Sobre", Modifier.cascadeIn(5)) {
            Text("Dock Líquida Versão (${BuildConfig.VERSION_NAME})")
            Text("Desenvolvido por Jlian-dev", style = MaterialTheme.typography.bodyMedium)
            Text("Efeito de refração baseado no artigo “Liquid Glass in the Browser”, de kube.io.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = { p.resetAll(); RotationWorker.cancel(ctx) }, Modifier.fillMaxWidth().pressScale()) { Text("Restaurar configurações padrão") }
        }
    }

    if (askRestore) AlertDialog(
        onDismissRequest = { askRestore = false },
        title = { Text("Restaurar backup?") },
        text = { Text("Isso SUBSTITUI as imagens, álbuns e ajustes atuais pelos do arquivo. Se quiser guardar o que tem agora, exporte um backup antes.") },
        confirmButton = { TextButton(onClick = { askRestore = false; importLauncher.launch(arrayOf("*/*")) }) { Text("Escolher arquivo") } },
        dismissButton = { TextButton(onClick = { askRestore = false }) { Text("Cancelar") } }
    )
    busy?.let { txt ->
        AlertDialog(
            onDismissRequest = {}, confirmButton = {},                // sem botões: não dá para fechar enquanto trabalha
            title = { Text(txt) }, text = { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        )
    }
}
