package br.com.achafigurinha.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import br.com.achafigurinha.data.Themes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.ui.text.input.PasswordVisualTransformation
import br.com.achafigurinha.data.Sticker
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.achafigurinha.AppViewModel
import br.com.achafigurinha.R

@Composable
fun SettingsScreen(vm: AppViewModel, onPick: () -> Unit) {
    val all by vm.stickers.collectAsStateWithLifecycle()
    val hidden = all.count { it.hidden }
    var confirmRedo by remember { mutableStateOf(false) }
    val folder = vm.treeUri?.lastPathSegment?.substringAfterLast('/') ?: "—"

    Column(
        Modifier.fillMaxSize().background(C.Ground).verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Ajustes", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink)

        Card("Pasta das figurinhas", folder) {
            OutlinedButton(onClick = { vm.rescan() }) { Text("Procurar figurinhas novas") }
            OutlinedButton(onClick = onPick) { Text("Trocar pasta") }
        }
        val dups = all.count { it.dup && !it.hidden }
        Card(
            "Ocultas e repetidas",
            (if (hidden == 1) "1 figurinha oculta por você" else "${hidden.br()} figurinhas ocultas por você") +
                ". ${dups.br()} repetidas escondidas automaticamente (aparece só uma de cada).",
        ) {
            OutlinedButton(onClick = { vm.unhideAll() }, enabled = hidden > 0) { Text("Mostrar todas de novo") }
        }
        Card("Classificação", "A IA roda no seu celular, sem mandar suas figurinhas para a internet. Refazer apaga temas e tags, inclusive as suas correções.") {
            OutlinedButton(onClick = { confirmRedo = true }) { Text("Refazer a classificação") }
        }
        ThemesCard(vm, all)
        GeminiCard(vm, all)
        Text("Acha Figurinha · versão de teste 0.8", fontSize = 13.sp, color = C.Muted)
    }

    if (confirmRedo) {
        AlertDialog(
            onDismissRequest = { confirmRedo = false },
            title = { Text("Refazer tudo?") },
            text = { Text("Os temas e tags que você corrigiu à mão serão perdidos.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.reprocessAll()
                    confirmRedo = false
                }) { Text("Refazer") }
            },
            dismissButton = { TextButton(onClick = { confirmRedo = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun GeminiCard(vm: AppViewModel, all: List<Sticker>) {
    var key by remember { mutableStateOf(vm.geminiKey) }
    var model by remember { mutableStateOf(vm.geminiModel) }
    val eligible = all.count { it.processed && it.shown && !it.userEdited }
    val done = all.count { it.cloud && it.shown && !it.userEdited }

    Card(
        "IA do Google (opcional)",
        "Com uma chave grátis do Google AI Studio, o Gemini olha cada figurinha e entende meme, deboche e emoção. " +
            "As figurinhas são enviadas ao Google. Sem chave, tudo continua só no celular.",
    ) {
        OutlinedTextField(
            value = key,
            onValueChange = { key = it },
            label = { Text("Chave da API") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = model,
            onValueChange = { model = it },
            label = { Text("Modelo") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(onClick = { vm.saveGemini(key, model) }) { Text("Salvar") }

        if (vm.geminiKey.isNotBlank()) {
            val running by vm.geminiRunning.collectAsStateWithLifecycle()
            Text(
                "${done.br()} de ${eligible.br()} já melhoradas pelo Gemini",
                fontSize = 14.sp, fontWeight = FontWeight.Bold, color = C.Ink,
            )
            if (running) {
                OutlinedButton(onClick = { vm.stopGemini() }) { Text("Pausar") }
            } else {
                Button(onClick = { vm.startGemini() }) { Text("Melhorar com o Gemini") }
            }
            SwitchRow(
                "Continuar em segundo plano",
                "Segue trabalhando com o app fechado e o celular guardado.",
                vm.geminiBackground,
            ) { vm.changeGeminiBackground(it) }
            if (vm.geminiBackground) {
                SwitchRow(
                    "Rodar a qualquer hora",
                    "Desligado: só quando estiver carregando e no Wi‑Fi (recomendado). Ligado: também na bateria e nos dados móveis.",
                    vm.geminiAnyConditions,
                ) { vm.changeGeminiAnyConditions(it) }
            }
            Text(
                if (vm.geminiBackground) {
                    "No plano grátis o Google limita quantas dá pra fazer por dia; o app continua sozinho no dia seguinte. " +
                        "Se parar de vez, tire o Acha Figurinha da otimização de bateria do Android."
                } else {
                    "No plano grátis o Google limita quantas dá pra fazer por dia. Sem o segundo plano, deixe o app aberto enquanto roda."
                },
                fontSize = 12.sp, lineHeight = 17.sp, color = C.Muted,
            )
        }
        val status by vm.geminiStatus.collectAsStateWithLifecycle()
        status?.let { Text(it, fontSize = 13.sp, color = C.AccentDark) }
    }
}

@Composable
private fun SwitchRow(title: String, body: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = C.Ink)
            Text(body, fontSize = 12.sp, lineHeight = 17.sp, color = C.Muted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = C.Accent,
                checkedBorderColor = C.Accent,
                uncheckedThumbColor = C.Muted,
                uncheckedTrackColor = C.Ground,
                uncheckedBorderColor = C.Muted,
            ),
        )
    }
}

/** Temas criados por você e pelos grupos automáticos: renomear, apagar, criar, reagrupar. */
@Composable
private fun ThemesCard(vm: AppViewModel, all: List<Sticker>) {
    val counts = remember(all) { all.filter { it.shown }.groupingBy { it.category }.eachCount() }
    val extra = vm.themes.filter { !Themes.isFixed(it) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }

    Card(
        "Temas",
        "Além dos 13 temas fixos, o app cria grupos sozinho com as figurinhas que caíram em Outras, " +
            "Pessoas e memes e Frases, pelas palavras que se repetem e pelas imagens parecidas. Sem Gemini.",
    ) {
        if (extra.isEmpty()) {
            Text("Nenhum tema extra ainda.", fontSize = 14.sp, color = C.Muted)
        }
        extra.forEach { t ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = C.Ink)
                    Text(
                        "${(counts[t] ?: 0).br()} figurinhas" + if (t in vm.autoThemes) " · automático" else "",
                        fontSize = 12.sp, color = C.Muted,
                    )
                }
                IconButton(onClick = { renaming = t }) { Icon(Icons.Filled.Edit, "Renomear $t", tint = C.Accent) }
                IconButton(onClick = { deleting = t }) { Icon(Icons.Filled.Delete, "Apagar $t", tint = C.Muted) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { creating = true }) { Text("+ Novo tema") }
            OutlinedButton(onClick = { vm.regroup() }, enabled = !vm.grouping) {
                Text(if (vm.grouping) "Agrupando…" else "Agrupar de novo")
            }
        }
    }

    renaming?.let { old ->
        NameDialog("Renomear tema", old, "Salvar", onDismiss = { renaming = null }) {
            vm.renameTheme(old, it)
            renaming = null
        }
    }
    if (creating) {
        NameDialog("Novo tema", "", "Criar", onDismiss = { creating = false }) {
            vm.createTheme(it)
            creating = false
        }
    }
    deleting?.let { t ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Apagar \"$t\"?") },
            text = { Text("As figurinhas desse tema voltam para \"Outras\". Nada é apagado do celular.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteTheme(t)
                    deleting = null
                }) { Text("Apagar") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancelar") } },
        )
    }
}

@Composable
fun NameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = value, onValueChange = { value = it }, singleLine = true, label = { Text("Nome") }) },
        confirmButton = { TextButton(onClick = { onConfirm(value) }, enabled = value.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun Card(title: String, body: String, actions: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White)
            .border(1.dp, C.Border, RoundedCornerShape(20.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink)
        Text(body, fontSize = 14.sp, lineHeight = 20.sp, color = C.Muted)
        actions()
    }
}
