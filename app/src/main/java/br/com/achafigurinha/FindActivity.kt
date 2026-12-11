package br.com.achafigurinha

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import br.com.achafigurinha.data.PackManager
import br.com.achafigurinha.data.Share
import br.com.achafigurinha.data.Sticker
import br.com.achafigurinha.data.StickerStore
import br.com.achafigurinha.data.fold
import br.com.achafigurinha.ui.AchaTheme
import br.com.achafigurinha.ui.C
import br.com.achafigurinha.ui.StickerTile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * "Achar figurinha": aparece no menu de copiar e colar do Android quando você seleciona um texto
 * (em qualquer app, inclusive no WhatsApp). Abre uma janela por cima da conversa com as figurinhas
 * daquela palavra. Toque (desde a 0.10): a figurinha é copiada como figurinha do WhatsApp, a palavra
 * buscada sai do campo de mensagem e você só cola. Segurar: vai para a frente do pacote "Acha Figurinha".
 */
class FindActivity : ComponentActivity() {
    private val store by lazy { StickerStore.get(applicationContext) }
    private val packs by lazy { PackManager(applicationContext) }
    private var busy by mutableStateOf(false)

    private val addPack = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        done("Pronta na frente do pacote Acha Figurinha.")
    }

    /** O app de onde veio deixa trocar o texto selecionado? (no WhatsApp, o campo de mensagem deixa) */
    private val canReplace by lazy {
        !intent.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val selected = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim().orEmpty()
        lifecycleScope.launch { store.load() }
        setContent {
            AchaTheme {
                FindPanel(
                    initial = selected,
                    busy = busy,
                    onClose = { finish() },
                    onPick = { copy(it, selected) },
                    onDirect = { pick(it, selected) },
                )
            }
        }
    }

    @Composable
    private fun FindPanel(
        initial: String,
        busy: Boolean,
        onClose: () -> Unit,
        onPick: (Sticker) -> Unit,
        onDirect: (Sticker) -> Unit,
    ) {
        val all by store.stickers.collectAsState()
        var query by remember { mutableStateOf(initial) }
        val results = remember(all, query) { search(all, query) }

        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0x66000000))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.72f)
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(C.Ground)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 18.dp),
            ) {
                Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Achar figurinha", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink,
                        modifier = Modifier.weight(1f))
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Fechar") }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    placeholder = { Text("bom dia, kkk, parabéns…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White,
                        unfocusedBorderColor = C.Border,
                        focusedBorderColor = C.Accent,
                    ),
                )
                Text(
                    "Toque: copia para você colar · segure: põe no pacote Acha Figurinha",
                    fontSize = 12.sp, color = C.Muted, modifier = Modifier.padding(top = 6.dp),
                )
                Box(Modifier.fillMaxSize()) {
                    if (results.isEmpty()) {
                        Text(
                            if (all.isEmpty()) "Abra o Acha Figurinha uma vez para ele organizar suas figurinhas."
                            else "Nada encontrado para \"$query\".",
                            fontSize = 15.sp, color = C.Muted, textAlign = TextAlign.Center,
                            modifier = Modifier.align(Alignment.TopCenter).padding(top = 32.dp),
                        )
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            contentPadding = PaddingValues(top = 10.dp, bottom = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(results, key = { it.id }) { s ->
                                StickerTile(s, onClick = { onPick(s) }, onLongClick = { onDirect(s) })
                            }
                        }
                    }
                    if (busy) {
                        Row(
                            Modifier.align(Alignment.Center).clip(RoundedCornerShape(16.dp)).background(Color.White)
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 3.dp)
                            Spacer(Modifier.width(12.dp))
                            Text("Preparando…", fontWeight = FontWeight.SemiBold, color = C.Ink)
                        }
                    }
                }
            }
        }
    }

    /** Mesma ideia da busca do app: quanto mais palavras batem, mais para cima; depois as mais usadas. */
    private fun search(all: List<Sticker>, q: String): List<Sticker> {
        val shown = all.filter { it.shown }
        val words = fold(q).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() }
        val recent = compareByDescending<Sticker> { it.lastUsed }.thenByDescending { it.favorite }.thenByDescending { it.modified }
        if (words.isEmpty()) return shown.sortedWith(recent).take(200)
        return shown.mapNotNull { s ->
            val n = words.count { s.searchBlob.contains(it) }
            if (n == 0) null else s to n
        }.sortedWith(compareByDescending<Pair<Sticker, Int>> { it.second }.thenBy(recent) { it.first })
            .map { it.first }
            .take(200)
    }

    private fun learn(s: Sticker, query: String) {
        val words = fold(query).split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 3 && !s.searchBlob.contains(it) }
        store.updateOne(s.id) {
            it.copy(useCount = it.useCount + 1, lastUsed = System.currentTimeMillis(), tags = (it.tags + words).distinct())
        }
        lifecycleScope.launch { store.save() }
    }

    private fun pick(s: Sticker, query: String) {
        if (busy) return
        busy = true
        lifecycleScope.launch {
            val fillers = store.stickers.value.filter { it.shown && it.id != s.id }
                .sortedWith(compareByDescending<Sticker> { it.lastUsed }.thenByDescending { it.useCount }.thenByDescending { it.modified })
            val outcome = withContext(Dispatchers.IO) { packs.pushToQuick(s, fillers) }
            if (outcome is PackManager.Outcome.Fail) {
                busy = false
                Toast.makeText(this@FindActivity, outcome.message, Toast.LENGTH_LONG).show()
                return@launch
            }
            val pack = (outcome as PackManager.Outcome.Ok).pack
            learn(s, query)
            val added = withContext(Dispatchers.IO) { packs.isAdded(pack.id) }
            if (!added) {
                try {
                    addPack.launch(packs.addIntent(pack))
                } catch (e: Exception) {
                    done("Não encontrei o WhatsApp neste celular.")
                }
                return@launch
            }
            done("Pronta na frente do pacote Acha Figurinha.")
        }
    }

    /** Copia a figurinha e tira a palavra buscada do campo de mensagem: aí é só colar. */
    private fun copy(s: Sticker, query: String) {
        if (busy) return
        busy = true
        lifecycleScope.launch {
            val clip = withContext(Dispatchers.IO) { Share.clipFor(applicationContext, s) }
            if (clip == null) {
                busy = false
                Toast.makeText(this@FindActivity, "Não consegui preparar essa figurinha.", Toast.LENGTH_LONG).show()
                return@launch
            }
            Share.toClipboard(applicationContext, clip)
            learn(s, query)
            if (canReplace) setResult(RESULT_OK, Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, ""))
            done("Copiada! Segure no campo e toque em Colar.")
        }
    }

    private fun done(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
        finish()
    }
}
