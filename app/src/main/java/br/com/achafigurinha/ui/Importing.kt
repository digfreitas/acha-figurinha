package br.com.achafigurinha.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.achafigurinha.AppViewModel
import coil.compose.AsyncImage

@Composable
fun ImportingScreen(vm: AppViewModel, onContinue: () -> Unit, onPick: () -> Unit) {
    val all by vm.stickers.collectAsStateWithLifecycle()
    val total = all.size
    val done = remember(all) { all.count { it.processed } }
    val themes = remember(all) {
        all.filter { it.processed }
            .groupBy { it.category }
            .entries.sortedByDescending { it.value.size }
            .take(8)
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(C.Ground)
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp)
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(
                if (total > 0 && done == total) "Tudo organizado!" else "Organizando suas figurinhas",
                fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink,
            )

            Column(
                Modifier
                    .padding(top = 20.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.White)
                    .border(1.dp, C.Border, RoundedCornerShape(20.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (vm.scanning && total == 0) {
                    Text("Procurando figurinhas…", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = C.Ink)
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(done.br(), fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink)
                        Spacer(Modifier.width(8.dp))
                        Text("de ${total.br()}", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = C.Muted,
                            modifier = Modifier.padding(bottom = 6.dp))
                    }
                    LinearProgressIndicator(
                        progress = { if (total == 0) 0f else done.toFloat() / total },
                        modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
                        trackColor = C.AccentSoft,
                    )
                    val rate = vm.ratePerMinute
                    Text(
                        if (vm.preparingAi) {
                            "Preparando a IA: o Google está baixando o modelo (só na primeira vez, precisa de internet)"
                        } else if (rate > 0 && done < total) {
                            val left = ((total - done) + rate - 1) / rate
                            "Cerca de ${rate.br()} por minuto · faltam uns ${left.br()} min"
                        } else {
                            "Lendo e classificando no seu celular"
                        },
                        fontSize = 14.sp, color = C.Muted,
                    )
                }
            }

            if (!vm.scanning && total == 0) {
                Text(
                    "Não achei figurinhas nessa pasta. Escolha a pasta \"WhatsApp Stickers\", dentro de Android › media › com.whatsapp › WhatsApp › Media.",
                    fontSize = 15.sp, lineHeight = 22.sp, color = C.Ink, modifier = Modifier.padding(top = 20.dp),
                )
                OutlinedButton(onClick = onPick, modifier = Modifier.padding(top = 12.dp)) { Text("Escolher outra pasta") }
            }

            if (themes.isNotEmpty()) {
                Text(
                    "TEMAS ENCONTRADOS ATÉ AGORA",
                    fontSize = 12.sp, fontWeight = FontWeight.Bold, color = C.Muted, letterSpacing = 1.sp,
                    modifier = Modifier.padding(top = 24.dp, bottom = 4.dp),
                )
                themes.forEach { (name, list) ->
                    Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Color.White)
                                .border(1.dp, C.Border, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            AsyncImage(model = Uri.parse(list.first().uri), contentDescription = null,
                                modifier = Modifier.size(30.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = C.Ink,
                            modifier = Modifier.weight(1f))
                        Text(list.size.br(), fontSize = 15.sp, color = C.Muted)
                    }
                    HorizontalDivider(color = C.Border)
                }
            }
        }

        if (total > 0) {
            Text(
                "Não precisa esperar: as prontas já aparecem na busca. O resto continua enquanto você usa.",
                fontSize = 14.sp, lineHeight = 20.sp, color = C.Muted, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            )
            Button(
                onClick = onContinue,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(18.dp),
            ) { Text("Começar a usar agora", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
        }
    }
}
