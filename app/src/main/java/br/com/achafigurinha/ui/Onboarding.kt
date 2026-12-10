package br.com.achafigurinha.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.achafigurinha.R

@Composable
fun Onboarding(onPick: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = page == 1) { page = 0 }
    if (page == 0) Welcome(onNext = { page = 1 }) else Permission(onBack = { page = 0 }, onPick = onPick)
}

@Composable
private fun Welcome(onNext: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(C.Ground)
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp)
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text("Acha Figurinha", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink)

            Box(Modifier.fillMaxWidth().height(236.dp).padding(top = 16.dp)) {
                FakeSticker("BOM\nDIA", Color(0xFFFFE08A), Color(0xFF7A4B00), -9f, 112.dp, 22.sp,
                    Modifier.offset(x = 8.dp, y = 44.dp))
                FakeSticker("KKKK", Color(0xFFD9F99D), Color(0xFF365314), 4f, 120.dp, 26.sp,
                    Modifier.offset(x = 110.dp, y = 6.dp))
                FakeSticker("AMÉM", Color(0xFFE0E7FF), Color(0xFF3730A3), 10f, 108.dp, 22.sp,
                    Modifier.offset(x = 196.dp, y = 56.dp))
                Row(
                    Modifier
                        .offset(x = 40.dp, y = 168.dp)
                        .width(236.dp)
                        .height(48.dp)
                        .shadow(8.dp, RoundedCornerShape(24.dp))
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.White)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Search, null, tint = C.Accent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("bom dia", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = C.Ink)
                }
            }

            Text(
                "Ache qualquer figurinha em 2 segundos",
                fontSize = 30.sp, lineHeight = 35.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink,
                modifier = Modifier.padding(top = 20.dp),
            )
            Text(
                "O app lê as figurinhas que você já tem no WhatsApp e separa tudo por tema, sozinho e dentro do seu celular.",
                fontSize = 16.sp, lineHeight = 24.sp, color = C.Muted,
                modifier = Modifier.padding(top = 12.dp),
            )
            Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Step(1, "Libere a pasta de figurinhas uma vez")
                Step(2, "A IA separa por tema e cria as tags")
                Step(3, "Busque e mande como figurinha no WhatsApp")
                Step(4, "Monte seus pacotes e use no WhatsApp")
            }
        }
        Button(
            onClick = onNext,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(18.dp),
        ) {
            Icon(painterResource(R.drawable.ic_folder), null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text("Importar do WhatsApp", fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Step(n: Int, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(C.AccentSoft),
            contentAlignment = Alignment.Center,
        ) { Text("$n", color = C.Accent, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold) }
        Spacer(Modifier.width(12.dp))
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = C.Ink)
    }
}

@Composable
private fun Permission(onBack: () -> Unit, onPick: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(C.Ground)
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            IconButton(onClick = onBack, modifier = Modifier.offset(x = (-12).dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = C.Ink)
            }
            Box(
                Modifier.padding(top = 8.dp).size(72.dp).clip(RoundedCornerShape(22.dp)).background(C.AccentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_folder), null, tint = C.Accent, modifier = Modifier.size(36.dp))
            }
            Text(
                "Por que pedimos acesso à pasta?",
                fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink,
                modifier = Modifier.padding(top = 20.dp),
            )
            Text(
                "É lá que o WhatsApp guarda as figurinhas que você recebe. Sem isso, você teria que escolher uma por uma.",
                fontSize = 16.sp, lineHeight = 24.sp, color = C.Muted,
                modifier = Modifier.padding(top = 10.dp),
            )
            Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Promise("Só a pasta de figurinhas.", "Nada de fotos, conversas ou contatos.")
                Promise("Tudo no seu celular.", "A IA roda aqui mesmo, sem mandar nada pra internet.")
                Promise("Só leitura.", "O app não apaga nem muda nada no seu WhatsApp.")
            }
            Box(
                Modifier
                    .padding(top = 24.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White)
                    .border(1.dp, C.Border, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text(
                    buildAnnotatedString {
                        append("Na próxima tela o Android mostra a pasta. Toque em ")
                        withStyle(SpanStyle(color = C.Accent, fontWeight = FontWeight.Bold)) { append("Usar esta pasta") }
                        append(" e depois em ")
                        withStyle(SpanStyle(color = C.Accent, fontWeight = FontWeight.Bold)) { append("Permitir") }
                        append(".")
                    },
                    fontSize = 14.sp, lineHeight = 20.sp, color = C.Ink,
                )
            }
        }
        Button(
            onClick = onPick,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(18.dp),
        ) { Text("Entendi, liberar acesso", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text("Agora não", fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Promise(title: String, body: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(C.OkSoft),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Check, null, tint = C.Ok, modifier = Modifier.size(18.dp)) }
        Spacer(Modifier.width(12.dp))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(title) }
                append(" ")
                append(body)
            },
            fontSize = 15.sp, lineHeight = 22.sp, color = C.Ink,
        )
    }
}
