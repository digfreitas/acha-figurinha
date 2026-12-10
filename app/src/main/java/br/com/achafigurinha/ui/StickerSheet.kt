package br.com.achafigurinha.ui

import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.achafigurinha.AppViewModel
import br.com.achafigurinha.R
import br.com.achafigurinha.data.Categories
import br.com.achafigurinha.data.Sticker
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.ImageDecoderDecoder

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StickerSheet(s: Sticker, vm: AppViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // Aqui a figurinha animada mexe; na grade ela fica parada para não pesar.
    val animatedLoader = remember {
        ImageLoader.Builder(context)
            .components { if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory()) }
            .build()
    }
    var categoryMenu by remember { mutableStateOf(false) }
    var addingTag by remember { mutableStateOf(false) }
    var newTheme by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Color.White) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp)
        ) {
            AsyncImage(
                model = Uri.parse(s.uri),
                imageLoader = animatedLoader,
                contentDescription = s.text.ifBlank { s.category },
                modifier = Modifier.align(Alignment.CenterHorizontally).size(170.dp),
            )

            Row(
                Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    AssistChip(
                        onClick = { categoryMenu = true },
                        label = { Text(s.category, fontWeight = FontWeight.Bold) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_folder), null, Modifier.size(16.dp)) },
                        trailingIcon = { Icon(Icons.Filled.ArrowDropDown, "Mudar tema", Modifier.size(18.dp)) },
                    )
                    DropdownMenu(expanded = categoryMenu, onDismissRequest = { categoryMenu = false }) {
                        vm.themes.forEach { c ->
                            DropdownMenuItem(
                                text = { Text(c, fontWeight = if (c == s.category) FontWeight.Bold else FontWeight.Normal) },
                                onClick = {
                                    vm.setCategory(s.id, c)
                                    categoryMenu = false
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("+ Novo tema", fontWeight = FontWeight.Bold, color = C.Accent) },
                            onClick = {
                                categoryMenu = false
                                newTheme = true
                            },
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    if (s.useCount == 1) "Usada 1 vez" else "Usada ${s.useCount} vezes",
                    fontSize = 14.sp, color = C.Muted,
                )
            }

            Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Tags", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink)
                Spacer(Modifier.weight(1f))
                Text(
                    if (s.processed) "Toque numa tag para remover" else "A IA ainda não leu esta",
                    fontSize = 12.sp, color = C.Muted,
                )
            }
            FlowRow(
                Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                s.tags.forEach { tag ->
                    InputChip(
                        selected = false,
                        onClick = { vm.removeTag(s.id, tag) },
                        label = { Text(tag) },
                        trailingIcon = { Icon(Icons.Filled.Close, "Remover $tag", Modifier.size(16.dp)) },
                    )
                }
                AssistChip(
                    onClick = { addingTag = true },
                    label = { Text("Tag", fontWeight = FontWeight.Bold, color = C.Accent) },
                    leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(16.dp), tint = C.Accent) },
                )
            }
            if (s.text.isNotBlank()) {
                Text(
                    "Texto que a IA leu: \"${s.text}\"",
                    fontSize = 13.sp, color = C.Muted, modifier = Modifier.padding(top = 8.dp),
                )
            }

            Button(
                onClick = {
                    onDismiss()
                    vm.sendAsSticker(s)
                },
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp).height(56.dp),
                shape = RoundedCornerShape(18.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, null, Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text("Enviar como figurinha", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = { vm.toggleFavorite(s.id) },
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(
                        if (s.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, null,
                        Modifier.size(18.dp), tint = Color(0xFFE11D48),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(if (s.favorite) "Favorita" else "Favoritar", fontWeight = FontWeight.Bold, color = C.Ink)
                }
                OutlinedButton(
                    onClick = {
                        vm.hide(s.id)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                ) { Text("Ocultar", fontWeight = FontWeight.Bold, color = C.Ink) }
            }
            Row(
                Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { vm.sendAsPhoto(context, s, asSticker = true) }) {
                    Text("Enviar direto (teste)", fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = { vm.sendAsPhoto(context, s) }) {
                    Text("Enviar como foto", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (newTheme) {
        NameDialog("Novo tema", "", "Criar e usar", onDismiss = { newTheme = false }) { typed ->
            newTheme = false
            vm.createTheme(typed)?.let { vm.setCategory(s.id, it) }
        }
    }

    if (addingTag) {
        var value by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addingTag = false },
            title = { Text("Nova tag") },
            text = {
                OutlinedTextField(value = value, onValueChange = { value = it }, singleLine = true,
                    placeholder = { Text("ex.: sextou, chefe, mãe") })
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.addTag(s.id, value)
                    addingTag = false
                }) { Text("Adicionar") }
            },
            dismissButton = { TextButton(onClick = { addingTag = false }) { Text("Cancelar") } },
        )
    }
}
