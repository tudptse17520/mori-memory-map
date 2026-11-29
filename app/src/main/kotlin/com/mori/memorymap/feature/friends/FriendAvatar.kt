package com.mori.memorymap.feature.friends

import android.graphics.BitmapFactory
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Two colours for a friend without a photo, always the same for the same name. Pure. */
fun avatarHues(name: String): Pair<Color, Color> {
    val palette = listOf(
        Color(0xFF7C8CFF) to Color(0xFF4F5BD5), Color(0xFFFF9A7A) to Color(0xFFE5577A), Color(0xFF5ED3B3) to Color(0xFF2E9C8F),
        Color(0xFFFFC75A) to Color(0xFFF08A3C), Color(0xFFB98CFF) to Color(0xFF7A55D8), Color(0xFF6CC8FF) to Color(0xFF3A86E0),
    )
    return palette[Math.floorMod(name.trim().lowercase().hashCode(), palette.size)]
}

/**
 * A friend's photo (owner 2026-11-16: friends see each other's photo, and a new one shows at once): decoded off the main
 * thread, cross-faded when it changes ([version] = when it changed); without a photo, their initial on their colours.
 * [ring] draws the warm ring of a live streak; [birthday] puts a small cake on the corner on their birthday.
 */
@Composable
internal fun FriendAvatar(name: String, photo: ByteArray?, version: Long, size: Dp, modifier: Modifier = Modifier,
    ring: Boolean = false, birthday: Boolean = false) {
    val bitmap by produceState<ImageBitmap?>(null, version, photo) {
        value = if (photo == null) null else withContext(Dispatchers.Default) {
            runCatching { BitmapFactory.decodeByteArray(photo, 0, photo.size)?.asImageBitmap() }.getOrNull()
        }
    }
    Box(modifier.size(size).clearAndSetSemantics { }) {
        val inner = if (ring) Modifier.padding(3.dp) else Modifier
        val ringed = if (ring) Modifier.border(2.dp, Brush.sweepGradient(listOf(MoriColorPrimitives.gold, MoriColorPrimitives.orange,
            MoriColorPrimitives.pink, MoriColorPrimitives.gold)), CircleShape) else Modifier
        Box(Modifier.fillMaxSize().then(ringed)) {
            Crossfade(bitmap, Modifier.fillMaxSize().then(inner).clip(CircleShape), animationSpec = MoriMotion.smartAnimate(),
                label = "avatar") { image ->
                if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else {
                    val (a, b) = avatarHues(name)
                    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(a, b))), contentAlignment = Alignment.Center) {
                        Text(name.trim().take(1).uppercase().ifEmpty { "?" }, color = Color.White,
                            style = TextStyle(fontSize = (size.value * 0.4f).sp, fontWeight = FontWeight.SemiBold))
                    }
                }
            }
        }
        if (birthday) Box(Modifier.align(Alignment.BottomEnd).offset(2.dp, 2.dp).size(size * 0.38f)
            .background(MoriColorPrimitives.surface, CircleShape), contentAlignment = Alignment.Center) {
            Text("🎂", style = TextStyle(fontSize = (size.value * 0.22f).sp))
        }
    }
}
