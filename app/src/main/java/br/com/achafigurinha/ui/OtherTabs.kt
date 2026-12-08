package br.com.achafigurinha.ui

import androidx.compose.foundation.background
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
fun PacksScreen() {
    Column(
        Modifier.fillMaxSize().background(C.Ground).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(72.dp).clip(RoundedCornerShape(22.dp)).background(C.AccentSoft),
            contentAlignment = Alignment.Center,
        ) { Icon(painterResource(R.drawable.ic_layers), null, tint = C.Accent, modifier = Modifier.size(36.dp)) }
        Text(
            "Pacotes chegam na próxima versão",
            fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 20.dp),
        )
        Text(
            "Cada tema vai virar um pacote para adicionar no WhatsApp, com até 30 figurinhas.",
            fontSize = 15.sp, lineHeight = 22.sp, color = C.Muted, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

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
        Card("Ocultas", if (hidden == 1) "1 figurinha oculta" else "${hidden.br()} figurinhas ocultas") {
            OutlinedButton(onClick = { vm.unhideAll() }, enabled = hidden > 0) { Text("Mostrar todas de novo") }
        }
        Card("Classificação", "A IA roda no seu celular, sem internet. Refazer apaga temas e tags, inclusive as suas correções.") {
            OutlinedButton(onClick = { confirmRedo = true }) { Text("Refazer a classificação") }
        }
        GeminiCard(vm, all)
        Text("Acha Figurinha · versão de teste 0.2", fontSize = 13.sp, color = C.Muted)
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
    val eligible = all.count { it.processed && !it.hidden && !it.userEdited }
    val done = all.count { it.cloud && !it.hidden && !it.userEdited }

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
            Text(
                "${done.br()} de ${eligible.br()} já melhoradas pelo Gemini",
                fontSize = 14.sp, fontWeight = FontWeight.Bold, color = C.Ink,
            )
            if (vm.geminiRunning) {
                OutlinedButton(onClick = { vm.stopGemini() }) { Text("Pausar") }
            } else {
                Button(onClick = { vm.startGemini() }) { Text("Melhorar com o Gemini") }
            }
            Text(
                "No plano grátis o Google limita quantas dá pra fazer por dia. Com muitas figurinhas, pode levar alguns dias; o app continua de onde parou. Deixe o app aberto enquanto roda.",
                fontSize = 12.sp, lineHeight = 17.sp, color = C.Muted,
            )
        }
        vm.geminiStatus?.let { Text(it, fontSize = 13.sp, color = C.AccentDark) }
    }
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
