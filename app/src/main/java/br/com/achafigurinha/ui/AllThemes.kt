package br.com.achafigurinha.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.achafigurinha.AppViewModel
import br.com.achafigurinha.CHIP_FAV
import br.com.achafigurinha.data.Sticker
import br.com.achafigurinha.data.Themes
import br.com.achafigurinha.data.fold
import coil.compose.AsyncImage

private enum class ThemeOrder(val label: String) { RECENT("Recentes"), SIZE("Mais figurinhas"), AZ("A–Z") }

private class ThemeInfo(val name: String, val count: Int, val cover: Sticker?, val lastTouch: Long)

/**
 * Tela "Todos os temas" (proposta D): grade com miniatura, nome e quantidade de cada tema,
 * busca de tema e três ordens. Toque abre o tema na busca; segurar renomeia (temas seus e automáticos).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AllThemesScreen(vm: AppViewModel, visible: List<Sticker>, onPick: (String) -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    var find by rememberSaveable { mutableStateOf("") }
    var order by rememberSaveable { mutableStateOf(ThemeOrder.RECENT) }
    var renaming by remember { mutableStateOf<String?>(null) }

    val infos = remember(visible) {
        visible.filter { it.processed }.groupBy { it.category }.map { (name, list) ->
            val cover = list.maxWithOrNull(compareBy<Sticker> { it.lastUsed }.thenBy { it.favorite }.thenBy { it.modified })
            ThemeInfo(name, list.size, cover, list.maxOf { maxOf(it.lastUsed, it.modified) })
        }
    }
    val favs = remember(visible) { visible.filter { it.favorite } }
    val autos = vm.autoThemes.toSet()
    val shown = remember(infos, find, order) {
        val f = fold(find).trim()
        infos.filter { f.isEmpty() || fold(it.name).contains(f) }.sortedWith(
            when (order) {
                ThemeOrder.RECENT -> compareByDescending { it.lastTouch }
                ThemeOrder.SIZE -> compareByDescending<ThemeInfo> { it.count }
                ThemeOrder.AZ -> compareBy { fold(it.name) }
            }
        )
    }

    Column(Modifier.fillMaxSize().background(C.Ground).padding(horizontal = 20.dp)) {
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar") }
            Column {
                Text("Temas", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink)
                Text("${infos.size.br()} temas · ${visible.size.br()} figurinhas", fontSize = 13.sp, color = C.Muted)
            }
        }

        OutlinedTextField(
            value = find,
            onValueChange = { find = it },
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            placeholder = { Text("Buscar tema") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (find.isNotEmpty()) IconButton(onClick = { find = "" }) {
                    Icon(Icons.Filled.Close, contentDescription = "Limpar")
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
        )

        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeOrder.entries.forEach { o ->
                FilterChip(
                    selected = order == o,
                    onClick = { order = o },
                    label = { Text(o.label, fontWeight = FontWeight.Bold) },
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

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (find.isBlank() && favs.isNotEmpty()) {
                item(key = "__fav") {
                    ThemeCard("Favoritas", "${favs.size.br()}", favs.maxByOrNull { it.lastUsed }, heart = true,
                        onClick = { onPick(CHIP_FAV) }, onLongClick = null)
                }
            }
            items(shown, key = { it.name }) { t ->
                val editable = !Themes.isFixed(t.name)
                ThemeCard(
                    t.name,
                    t.count.br() + if (t.name in autos) " · automático" else "",
                    t.cover,
                    heart = false,
                    onClick = { onPick(t.name) },
                    onLongClick = if (editable) ({ renaming = t.name }) else null,
                )
            }
            if (shown.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text("Nenhum tema com \"$find\".", color = C.Muted, fontSize = 15.sp,
                        modifier = Modifier.padding(top = 24.dp))
                }
            } else {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text("Toque para ver as figurinhas · segure para renomear os seus",
                        color = C.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }

    renaming?.let { old ->
        NameDialog("Renomear tema", old, "Salvar", onDismiss = { renaming = null }) { typed ->
            renaming = null
            vm.renameTheme(old, typed)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ThemeCard(
    name: String,
    info: String,
    cover: Sticker?,
    heart: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier
            .clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .background(Color.White)
                .border(1.dp, C.Border, shape)
                .padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (cover != null) {
                AsyncImage(model = Uri.parse(cover.uri), contentDescription = null, modifier = Modifier.fillMaxSize())
            }
            if (heart) {
                Icon(Icons.Filled.Favorite, contentDescription = null, tint = Color(0xFFE11D48),
                    modifier = Modifier.align(Alignment.TopEnd).size(16.dp))
            }
        }
        Spacer(Modifier.width(4.dp))
        Text(name, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink, maxLines = 2,
            overflow = TextOverflow.Ellipsis, lineHeight = 17.sp, modifier = Modifier.padding(top = 6.dp, start = 2.dp))
        Text(info, fontSize = 12.sp, color = C.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 2.dp))
    }
}
