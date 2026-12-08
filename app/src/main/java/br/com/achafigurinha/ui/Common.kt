package br.com.achafigurinha.ui

import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import br.com.achafigurinha.data.Sticker
import coil.compose.AsyncImage

/** Figurinha desenhada (só para a tela de boas-vindas). */
@Composable
fun FakeSticker(
    text: String,
    bg: Color,
    fg: Color,
    rotation: Float,
    size: Dp,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .rotate(rotation)
            .size(size)
            .shadow(10.dp, RoundedCornerShape(26.dp))
            .clip(RoundedCornerShape(26.dp))
            .background(Color.White)
            .padding(4.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = fg, fontSize = fontSize, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
    }
}

/** Uma figurinha real na grade. Toque = ação principal, segurar = detalhes. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StickerTile(s: Sticker, onClick: () -> Unit, onLongClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(Color.White)
            .border(1.dp, C.Border, shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(6.dp),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = Uri.parse(s.uri),
            contentDescription = s.text.ifBlank { s.category },
            modifier = Modifier.fillMaxSize(),
        )
        if (s.favorite) {
            Icon(
                Icons.Filled.Favorite,
                contentDescription = "Favorita",
                tint = Color(0xFFE11D48),
                modifier = Modifier.align(Alignment.TopEnd).size(14.dp),
            )
        }
    }
}
