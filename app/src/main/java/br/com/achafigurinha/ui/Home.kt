package br.com.achafigurinha.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.achafigurinha.AppViewModel
import br.com.achafigurinha.CHIP_ALL
import br.com.achafigurinha.CHIP_FAV
import br.com.achafigurinha.R

@Composable
fun HomeScreen(vm: AppViewModel, onShowProgress: () -> Unit) {
    val all by vm.stickers.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    var openId by rememberSaveable { mutableStateOf<String?>(null) }

    val visible = remember(all) { all.filter { !it.hidden } }
    val done = remember(all) { all.count { it.processed } }
    val counts = remember(visible) {
        visible.filter { it.processed }.groupingBy { it.category }.eachCount()
    }
    val chips = remember(counts) {
        listOf(CHIP_ALL, CHIP_FAV) + counts.entries.sortedByDescending { it.value }.map { it.key }
    }
    val results = remember(visible, vm.query, vm.chip) { vm.filter(visible) }

    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val heard = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!heard.isNullOrBlank()) vm.query = heard
    }
    fun startVoice() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Fale o que você procura")
        try {
            voice.launch(intent)
        } catch (e: ActivityNotFoundException) {
            vm.message = "A busca por voz não está disponível neste celular."
        }
    }

    Column(Modifier.fillMaxSize().background(C.Ground).padding(horizontal = 20.dp)) {
        Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.Bottom) {
            Text("Acha Figurinha", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink)
            Spacer(Modifier.weight(1f))
            Text("${visible.size.br()} figurinhas", fontSize = 13.sp, color = C.Muted,
                modifier = Modifier.padding(bottom = 4.dp))
        }

        OutlinedTextField(
            value = vm.query,
            onValueChange = { vm.query = it },
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            placeholder = { Text("bom dia, kkk, parabéns…") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (vm.query.isNotEmpty()) {
                    IconButton(onClick = { vm.query = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = "Limpar busca")
                    }
                } else {
                    IconButton(onClick = { startVoice() }) {
                        Icon(painterResource(R.drawable.ic_mic), contentDescription = "Buscar por voz", tint = C.Accent)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White,
                unfocusedBorderColor = C.Border,
                focusedBorderColor = C.Accent,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        )

        if (all.isNotEmpty() && done < all.size) {
            Row(
                Modifier
                    .padding(top = 12.dp)
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(C.AccentSoft)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LinearProgressIndicator(
                    progress = { done.toFloat() / all.size },
                    modifier = Modifier.width(64.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
                    trackColor = Color.White,
                )
                Spacer(Modifier.width(10.dp))
                val rate = vm.ratePerMinute
                Text(
                    "Organizando ${done.br()} de ${all.size.br()}" + if (rate > 0) " · ${rate.br()}/min" else "…",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold, color = C.AccentDark, modifier = Modifier.weight(1f))
                Text("Ver", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = C.Accent,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onShowProgress() }.padding(8.dp))
            }
        }

        LazyRow(
            modifier = Modifier.padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(chips, key = { it }) { c ->
                val n = counts[c]
                FilterChip(
                    selected = vm.chip == c,
                    onClick = { vm.chip = c },
                    label = { Text(if (n != null) "$c · $n" else c, fontWeight = FontWeight.Bold) },
                    shape = RoundedCornerShape(20.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Color.White,
                        labelColor = C.Ink,
                        selectedContainerColor = C.Ink,
                        selectedLabelColor = Color.White,
                    ),
                )
            }
        }

        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${results.size.br()} figurinhas", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink)
                Text(
                    if (vm.editMode) "Toque numa figurinha para editar" else "Toque para mandar como figurinha",
                    fontSize = 13.sp, color = C.Muted,
                )
            }
            OutlinedButton(onClick = { vm.editMode = !vm.editMode }, shape = RoundedCornerShape(14.dp)) {
                Icon(if (vm.editMode) Icons.Filled.Check else Icons.Filled.Edit, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (vm.editMode) "Pronto" else "Editar tags", fontWeight = FontWeight.Bold)
            }
        }

        if (results.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(top = 40.dp), contentAlignment = Alignment.TopCenter) {
                Text(
                    when {
                        all.isEmpty() && vm.scanning -> "Procurando figurinhas…"
                        vm.query.isNotBlank() && done < all.size ->
                            "Nada encontrado ainda. A IA continua organizando, tente de novo daqui a pouco."
                        vm.query.isNotBlank() -> "Nada encontrado para \"${vm.query}\"."
                        vm.chip == CHIP_FAV -> "Nenhuma favorita ainda. Segure uma figurinha e toque no coração."
                        else -> "Nenhuma figurinha aqui."
                    },
                    fontSize = 15.sp, lineHeight = 22.sp, color = C.Muted, textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(results, key = { it.id }) { s ->
                    StickerTile(
                        s,
                        onClick = { if (vm.editMode) openId = s.id else vm.sendAsSticker(s) },
                        onLongClick = { openId = s.id },
                    )
                }
            }
        }
    }

    val open = openId?.let { id -> all.firstOrNull { it.id == id } }
    if (open != null) StickerSheet(open, vm, onDismiss = { openId = null })
}
