package br.com.achafigurinha

import android.graphics.Color as AColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import android.app.Activity
import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import coil.compose.AsyncImage
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import br.com.achafigurinha.data.Importer
import br.com.achafigurinha.ui.AchaTheme
import br.com.achafigurinha.ui.C
import br.com.achafigurinha.ui.HomeScreen
import br.com.achafigurinha.ui.ImportingScreen
import br.com.achafigurinha.ui.Onboarding
import br.com.achafigurinha.ui.PacksScreen
import br.com.achafigurinha.ui.SettingsScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AColor.WHITE, AColor.WHITE),
        )
        setContent { AchaTheme { App() } }
    }
}

@Composable
fun App(vm: AppViewModel = viewModel()) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.onFolderPicked(uri)
    }
    val pick: () -> Unit = { picker.launch(Importer.initialUri()) }
    val context = LocalContext.current

    // Pedido "Adicionar pacote ao WhatsApp": precisa ser startActivityForResult.
    var addingPackId by rememberSaveable { mutableStateOf<String?>(null) }
    val addPack = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val id = addingPackId
        addingPackId = null
        if (id != null) {
            vm.onAddResult(id, r.resultCode == Activity.RESULT_OK, r.data?.getStringExtra("validation_error"))
        }
    }
    val req = vm.launchRequest
    LaunchedEffect(req) {
        if (req == null) return@LaunchedEffect
        vm.launchRequest = null
        try {
            if (req.addPackId != null) {
                addingPackId = req.addPackId
                addPack.launch(req.intent)
            } else {
                context.startActivity(req.intent)
            }
        } catch (e: ActivityNotFoundException) {
            vm.message = "Não encontrei o WhatsApp neste celular, ou ele é antigo demais para pacotes de figurinhas."
        }
    }

    when {
        !vm.loaded -> Box(Modifier.fillMaxSize().background(C.Ground))
        vm.treeUri == null -> Onboarding(onPick = pick)
        vm.showImporting -> ImportingScreen(vm, onContinue = { vm.showImporting = false }, onPick = pick)
        else -> MainTabs(vm, pick)
    }

    val msg = vm.message
    if (msg != null) {
        AlertDialog(
            onDismissRequest = { vm.message = null },
            confirmButton = { TextButton(onClick = { vm.message = null }) { Text("OK") } },
            text = { Text(msg) },
        )
    }

    if (vm.quickHint) {
        AlertDialog(
            onDismissRequest = { vm.dismissQuickHint() },
            title = { Text("Ela está no WhatsApp!") },
            text = {
                Text(
                    "A figurinha foi para o começo do pacote \"Acha Figurinha\". No WhatsApp, abra a conversa, " +
                        "toque no ícone de figurinhas ao lado de \"Mensagem\" e escolha esse pacote. Ela é a primeira."
                )
            },
            confirmButton = { TextButton(onClick = { vm.dismissQuickHint() }) { Text("Abrir o WhatsApp") } },
        )
    }

    if (vm.preparing) {
        Box(Modifier.fillMaxSize().background(Color(0x66000000)), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Color.White)
        }
    }

    // "Achei N parecidas, aplicar nelas também?"
    val b = vm.bulk
    if (b != null) {
        AlertDialog(
            onDismissRequest = { vm.bulk = null },
            title = { Text(if (b.ids.size == 1) "Achei 1 parecida" else "Achei ${b.ids.size} parecidas") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("${b.title} nelas também?")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        b.previews.take(6).forEach { uri ->
                            AsyncImage(model = Uri.parse(uri), contentDescription = null, modifier = Modifier.size(40.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { vm.applyBulk() }) { Text("Aplicar em todas") } },
            dismissButton = { TextButton(onClick = { vm.bulk = null }) { Text("Só nesta") } },
        )
    }
}

@Composable
private fun MainTabs(vm: AppViewModel, pick: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(
        containerColor = C.Ground,
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                NavigationBarItem(
                    selected = tab == 0, onClick = { tab = 0 },
                    icon = { Icon(Icons.Filled.Search, null) }, label = { Text("Buscar") },
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { tab = 1 },
                    icon = { Icon(painterResource(R.drawable.ic_layers), null, Modifier.size(24.dp)) },
                    label = { Text("Pacotes") },
                )
                NavigationBarItem(
                    selected = tab == 2, onClick = { tab = 2 },
                    icon = { Icon(Icons.Filled.Settings, null) }, label = { Text("Ajustes") },
                )
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (tab) {
                0 -> HomeScreen(vm, onShowProgress = { vm.showImporting = true })
                1 -> PacksScreen(vm)
                else -> SettingsScreen(vm, pick)
            }
        }
    }
}
