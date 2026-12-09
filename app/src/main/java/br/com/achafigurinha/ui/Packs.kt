package br.com.achafigurinha.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.achafigurinha.AppViewModel
import br.com.achafigurinha.CHIP_ALL
import br.com.achafigurinha.CHIP_FAV
import br.com.achafigurinha.data.Pack
import br.com.achafigurinha.data.Sticker
import br.com.achafigurinha.data.WaPacks
import coil.compose.AsyncImage

@Composable
fun PacksScreen(vm: AppViewModel) {
    LaunchedEffect(Unit) { vm.refreshPacks() }
    // Saiu da aba no meio da montagem/edição: descarta, para a lista voltar ao normal.
    DisposableEffect(Unit) { onDispose { vm.cancelBuilding() } }
    if (vm.building) {
        PackBuilder(vm)
        return
    }
    var toDelete by remember { mutableStateOf<Pack?>(null) }
    val quick = vm.packList.filter { WaPacks.isQuick(it.id) }
    val mine = vm.packList.filter { !WaPacks.isQuick(it.id) }

    LazyColumn(
        Modifier.fillMaxSize().background(C.Ground),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Pacotes", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink)
            Text(
                "Pacotes vão para a bandeja de figurinhas do WhatsApp e chegam como figurinha de verdade. " +
                    "O WhatsApp aceita até 10 pacotes por app, com 3 a 30 figurinhas cada.",
                fontSize = 15.sp, lineHeight = 22.sp, color = C.Muted, modifier = Modifier.padding(top = 4.dp),
            )
        }
        item {
            Button(
                onClick = { vm.startBuilding() },
                enabled = vm.packList.size < WaPacks.MAX_PACKS,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Icon(Icons.Filled.Add, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (vm.packList.size < WaPacks.MAX_PACKS) "Montar um pacote" else "Limite de 10 pacotes",
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        if (quick.isNotEmpty()) {
            item { Label("Pacote rápido · muda a cada envio") }
            items(quick, key = { it.id }) { PackCard(it, vm, onDelete = { toDelete = it }) }
        }
        if (mine.isNotEmpty()) {
            item { Label("Meus pacotes") }
            items(mine, key = { it.id }) { PackCard(it, vm, onDelete = { toDelete = it }) }
        }
        if (vm.packList.isEmpty()) {
            item {
                Text(
                    "Nenhum pacote ainda. Toque numa figurinha na busca para criar o pacote rápido, ou monte o seu aqui.",
                    fontSize = 15.sp, lineHeight = 22.sp, color = C.Muted,
                )
            }
        }
    }

    val d = toDelete
    if (d != null) {
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Apagar \"${d.name}\"?") },
            text = { Text("O pacote some do app e da bandeja de figurinhas do WhatsApp. As figurinhas continuam no app.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deletePack(d.id)
                    toDelete = null
                }) { Text("Apagar") }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun Label(text: String) {
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = C.Muted, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun PackCard(p: Pack, vm: AppViewModel, onDelete: () -> Unit) {
    val added = p.id in vm.packsAdded
    val editable = !WaPacks.isQuick(p.id)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White)
            .border(1.dp, C.Border, RoundedCornerShape(20.dp))
            .clickable(enabled = editable) { vm.startEditing(p) }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.size(64.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            p.stickers.take(4).chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { s ->
                        AsyncImage(model = vm.packFileUri(s.file), contentDescription = null, modifier = Modifier.size(30.dp))
                    }
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(p.name, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${p.stickers.size} figurinhas · ${if (p.animated) "animadas" else "paradas"}",
                fontSize = 13.sp, color = C.Muted,
            )
        }
        if (added) {
            Row(
                Modifier.clip(RoundedCornerShape(12.dp)).background(C.OkSoft).padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Check, null, tint = C.Ok, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("No WhatsApp", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = C.Ok)
            }
        } else {
            Button(onClick = { vm.addPack(p) }, shape = RoundedCornerShape(12.dp)) { Text("Adicionar", fontWeight = FontWeight.Bold) }
        }
        if (editable) {
            IconButton(onClick = { vm.startEditing(p) }) { Icon(Icons.Filled.Edit, "Editar pacote", tint = C.Accent) }
        }
        IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Apagar pacote", tint = C.Muted) }
    }
}

@Composable
private fun PackBuilder(vm: AppViewModel) {
    val all by vm.stickers.collectAsStateWithLifecycle()
    val visible = remember(all) { all.filter { !it.hidden } }
    val counts = remember(visible) { visible.filter { it.processed }.groupingBy { it.category }.eachCount() }
    val chips = remember(counts) {
        listOf(CHIP_ALL, CHIP_FAV) + counts.entries.sortedByDescending { it.value }.map { it.key }
    }
    val filtered = remember(visible, vm.query, vm.chip) { vm.filter(visible) }
    // Editando: as que já estão no pacote aparecem primeiro.
    val results = remember(filtered, vm.editingPack) {
        val inPack = vm.editingPack?.stickers?.map { it.stickerId }?.toHashSet()
        if (inPack == null) filtered else filtered.sortedByDescending { it.id in inPack }
    }
    var naming by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var typed by remember { mutableStateOf(false) }
    BackHandler { vm.cancelBuilding() }

    Column(Modifier.fillMaxSize().background(C.Ground).padding(horizontal = 20.dp)) {
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.cancelBuilding() }) { Icon(Icons.Filled.Close, "Cancelar", tint = C.Ink) }
            Text(if (vm.editingPack != null) "Editar pacote" else "Novo pacote", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink, modifier = Modifier.weight(1f))
            Text("${vm.selection.size}/${WaPacks.MAX_STICKERS}", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = C.Accent)
        }
        OutlinedTextField(
            value = vm.query,
            onValueChange = { vm.query = it },
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            placeholder = { Text("Buscar para escolher…") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = {
                if (vm.query.isNotEmpty()) IconButton(onClick = { vm.query = "" }) { Icon(Icons.Filled.Close, "Limpar busca") }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
                unfocusedBorderColor = C.Border, focusedBorderColor = C.Accent,
            ),
        )
        LazyRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(chips, key = { it }) { c ->
                FilterChip(
                    selected = vm.chip == c,
                    onClick = { vm.chip = c },
                    label = { Text(c, fontWeight = FontWeight.Bold) },
                    shape = RoundedCornerShape(20.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Color.White, labelColor = C.Ink,
                        selectedContainerColor = C.Ink, selectedLabelColor = Color.White,
                    ),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when {
                    vm.selectionAnimated == null -> "Toque para escolher. Paradas e animadas não se misturam."
                    vm.editingPack != null -> "Toque para tirar ou pôr. " +
                        if (vm.selectionAnimated == true) "Pacote de animadas." else "Pacote de paradas."
                    vm.selectionAnimated == true -> "Pacote de figurinhas animadas"
                    else -> "Pacote de figurinhas paradas"
                },
                fontSize = 13.sp, lineHeight = 18.sp, color = C.Muted, modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { vm.selectFirst(results) }) { Text("Pegar as primeiras", fontWeight = FontWeight.Bold) }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(top = 8.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(results, key = { it.id }) { s ->
                SelectTile(s, vm.selection.indexOf(s.id)) { vm.toggleSelect(s) }
            }
        }
        Button(
            onClick = {
                typed = false
                vm.suggestPackName { if (!typed) name = it }
                naming = true
            },
            enabled = vm.selection.size >= WaPacks.MIN_STICKERS,
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).height(56.dp),
            shape = RoundedCornerShape(18.dp),
        ) {
            Text(
                when {
                    vm.selection.size < WaPacks.MIN_STICKERS -> "Escolha pelo menos 3"
                    vm.editingPack != null -> "Salvar com ${vm.selection.size}"
                    else -> "Continuar com ${vm.selection.size}"
                },
                fontSize = 17.sp, fontWeight = FontWeight.Bold,
            )
        }
    }

    if (naming) {
        AlertDialog(
            onDismissRequest = { naming = false },
            title = { Text("Nome do pacote") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            typed = true
                        },
                        singleLine = true,
                        label = { Text("Nome") },
                    )
                    if (vm.namingWithAi) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("O Gemini está pensando num nome…", fontSize = 13.sp, color = C.Muted)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    naming = false
                    vm.createPack(name)
                }) { Text(if (vm.editingPack != null) "Salvar" else "Criar e adicionar") }
            },
            dismissButton = { TextButton(onClick = { naming = false }) { Text("Voltar") } },
        )
    }
}

@Composable
private fun SelectTile(s: Sticker, index: Int, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val selected = index >= 0
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(if (selected) C.AccentSoft else Color.White)
            .border(if (selected) 3.dp else 1.dp, if (selected) C.Accent else C.Border, shape)
            .clickable(onClick = onClick)
            .padding(6.dp),
    ) {
        AsyncImage(model = Uri.parse(s.uri), contentDescription = s.text.ifBlank { s.category }, modifier = Modifier.fillMaxSize())
        if (selected) {
            Box(
                Modifier.align(Alignment.TopEnd).size(22.dp).clip(CircleShape).background(C.Accent),
                contentAlignment = Alignment.Center,
            ) { Text("${index + 1}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold) }
        }
    }
}
